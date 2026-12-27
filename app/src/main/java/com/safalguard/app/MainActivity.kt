package com.safalguard.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import com.safalguard.app.antitheft.IntruderCameraCapture
import com.safalguard.app.antitheft.OfflineLocationProvider
import com.safalguard.app.antitheft.SmsResponder
import com.safalguard.app.auth.DeviceAuthManager
import com.safalguard.app.security.ProtectionConfig
import com.safalguard.app.security.SafalGuardStateProvider
import com.safalguard.app.ui.navigation.SafalGuardRoot
import com.safalguard.app.ui.theme.SafalGuardTheme
import com.safalguard.app.util.PermissionHelper
import com.safalguard.app.util.ProtectionReadiness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : FragmentActivity() {

    private var readinessState by mutableStateOf(
        ProtectionReadiness(
            accessibilityEnabled = false,
            accessibilityNeedsRestart = false,
            overlayGranted = false,
            deviceAdminActive = false,
            deviceSecure = false,
            smsGranted = false,
            locationGranted = false,
            backgroundLocationGranted = false,
            cameraGranted = false,
            dndAccessGranted = false,
            batteryUnrestricted = false
        )
    )

    private var isLoading by mutableStateOf(true)
    private var configState by mutableStateOf(ProtectionConfig())
    private var isTestingGps by mutableStateOf(false)
    private var intruderPhotos by mutableStateOf<List<File>>(emptyList())
    private var pendingCredentialAction: (() -> Unit)? = null

    private val credentialFallbackLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val action = pendingCredentialAction
        pendingCredentialAction = null
        if (result.resultCode == Activity.RESULT_OK) {
            action?.invoke()
        } else {
            Toast.makeText(this, "Device lock verification required.", Toast.LENGTH_SHORT).show()
        }
    }

    private val deviceAdminLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshStateAsync()
    }

    private val runtimePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshStateAsync()
    }

    private val backgroundLocationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshStateAsync()
    }

    private val contactPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val uri = result.data?.data ?: return@registerForActivityResult
        val pickedNumber = runCatching {
            contentResolver.query(
                uri,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()

        if (!pickedNumber.isNullOrBlank()) {
            lifecycleScope.launch(Dispatchers.IO) {
                val (added, updatedConfig) = SafalGuardStateProvider.addTrustedContact(
                    this@MainActivity,
                    pickedNumber
                )
                withContext(Dispatchers.Main) {
                    if (updatedConfig != null) configState = updatedConfig
                    Toast.makeText(
                        this@MainActivity,
                        if (added) "Contact added." else "Contact already saved or invalid.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val darkBarColor = 0xFF0B0F14.toInt()
        val darkNavColor = 0xFF0E131A.toInt()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(darkBarColor),
            navigationBarStyle = SystemBarStyle.dark(darkNavColor)
        )

        // Non-blocking background refresh so first Compose frame renders immediately
        refreshStateAsync()

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    refreshStateAsync()
                }
            }
        )

        setContent {
            val config = configState

            SafalGuardTheme {
                SafalGuardRoot(
                    isLoading = isLoading,
                    readiness = readinessState,
                    config = config,
                    isTestingGps = isTestingGps,
                    intruderPhotos = intruderPhotos,
                    onToggleArmed = {
                        when {
                            !readinessState.deviceSecure -> {
                                Toast.makeText(
                                    this,
                                    "Set a phone screen lock in Settings first.",
                                    Toast.LENGTH_SHORT
                                ).show()
                                launchSafely(PermissionHelper.securitySettingsIntent())
                            }
                            !readinessState.corePermissionsReady -> {
                                Toast.makeText(
                                    this,
                                    "Enable Accessibility & Overlay in Setup tab first.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            config.isProtectionEnabled -> {
                                requireDeviceLock("disarm SafalGuard") {
                                    updateStateAsync {
                                        SafalGuardStateProvider.setProtection(this, false)
                                    }
                                }
                            }
                            else -> {
                                updateStateAsync {
                                    SafalGuardStateProvider.setProtection(this, true)
                                }
                            }
                        }
                    },
                    onTogglePowerMenu = { enabled ->
                        if (enabled || !config.isProtectionEnabled) {
                            updateStateAsync {
                                SafalGuardStateProvider.setBlockPower(this, enabled)
                            }
                        } else {
                            requireDeviceLock("disable Power Menu blocking") {
                                updateStateAsync {
                                    SafalGuardStateProvider.setBlockPower(this, false)
                                }
                            }
                        }
                    },
                    onToggleQuickSettings = { enabled ->
                        if (enabled || !config.isProtectionEnabled) {
                            updateStateAsync {
                                SafalGuardStateProvider.setBlockQuickSettings(this, enabled)
                            }
                        } else {
                            requireDeviceLock("disable Quick Settings blocking") {
                                updateStateAsync {
                                    SafalGuardStateProvider.setBlockQuickSettings(this, false)
                                }
                            }
                        }
                    },
                    onToggleLowBatteryPing = { enabled ->
                        if (enabled || !config.isProtectionEnabled) {
                            updateStateAsync {
                                SafalGuardStateProvider.setLowBatteryPing(this, enabled)
                            }
                        } else {
                            requireDeviceLock("disable Low-Battery Last Ping") {
                                updateStateAsync {
                                    SafalGuardStateProvider.setLowBatteryPing(this, false)
                                }
                            }
                        }
                    },
                    onToggleIntruderPhoto = { enabled ->
                        if (enabled || !config.isProtectionEnabled) {
                            updateStateAsync {
                                SafalGuardStateProvider.setIntruderPhoto(this, enabled)
                            }
                        } else {
                            requireDeviceLock("disable Failed-Unlock Intruder Photo") {
                                updateStateAsync {
                                    SafalGuardStateProvider.setIntruderPhoto(this, false)
                                }
                            }
                        }
                    },
                    onToggleSaveToGallery = { enabled ->
                        if (!enabled && config.isProtectionEnabled) {
                            requireDeviceLock("disable Gallery saving") {
                                updateStateAsync {
                                    SafalGuardStateProvider.setSaveGallery(this, false)
                                }
                            }
                        } else {
                            updateStateAsync {
                                SafalGuardStateProvider.setSaveGallery(this, enabled)
                            }
                        }
                    },
                    onAddContact = { number ->
                        val cleaned = number.trim()
                        if (cleaned.filter { it.isDigit() }.length < 6) {
                            Toast.makeText(
                                this,
                                "Enter a valid phone number.",
                                Toast.LENGTH_SHORT
                            ).show()
                            false
                        } else {
                            lifecycleScope.launch(Dispatchers.IO) {
                                val (added, updated) = SafalGuardStateProvider.addTrustedContact(
                                    this@MainActivity,
                                    cleaned
                                )
                                withContext(Dispatchers.Main) {
                                    if (updated != null) configState = updated
                                    if (!added) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Contact already saved or invalid.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                            true
                        }
                    },
                    onPickFromContacts = {
                        val pickIntent = Intent(
                            Intent.ACTION_PICK,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                        )
                        runCatching {
                            contactPickerLauncher.launch(pickIntent)
                        }.onFailure {
                            Toast.makeText(this, "No Contacts app found.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRemoveContact = { number ->
                        updateStateAsync {
                            SafalGuardStateProvider.removeTrustedContact(this, number)
                        }
                    },
                    onSaveKeywords = { loc, siren ->
                        updateStateAsync {
                            SafalGuardStateProvider.setKeywords(this, loc, siren)
                        }
                        Toast.makeText(this, "Keywords saved.", Toast.LENGTH_SHORT).show()
                    },
                    onTestOfflineGps = {
                        if (!readinessState.locationGranted) {
                            runtimePermissionsLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                            return@SafalGuardRoot
                        }
                        isTestingGps = true
                        OfflineLocationProvider.fetchSingleFix(this) { fix ->
                            isTestingGps = false
                            val battery = SmsResponder.getBatteryPercent(this)
                            val formatted = SmsResponder.formatLocationSms(fix, battery)
                            updateStateAsync {
                                SafalGuardStateProvider.setLastCoords(this, formatted)
                            }
                        }
                    },
                    onOpenAccessibility = {
                        launchSafely(PermissionHelper.accessibilitySettingsIntent())
                    },
                    onOpenOverlay = {
                        launchSafely(PermissionHelper.overlaySettingsIntent(this))
                    },
                    onActivateDeviceAdmin = {
                        deviceAdminLauncher.launch(PermissionHelper.deviceAdminIntent(this))
                    },
                    onDeactivateDeviceAdmin = {
                        requireDeviceLock("deactivate Device Admin") {
                            if (PermissionHelper.removeDeviceAdmin(this)) {
                                Toast.makeText(
                                    this,
                                    "Device Admin deactivated.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            refreshStateAsync()
                        }
                    },
                    onRequestRuntimePermissions = {
                        runtimePermissionsLauncher.launch(PermissionHelper.foregroundRuntimePermissions())
                    },
                    onRequestBackgroundLocation = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            backgroundLocationLauncher.launch(
                                Manifest.permission.ACCESS_BACKGROUND_LOCATION
                            )
                        }
                    },
                    onOpenDndAccess = {
                        launchSafely(PermissionHelper.dndAccessSettingsIntent())
                    },
                    onRequestBatteryExemption = {
                        launchSafely(PermissionHelper.requestIgnoreBatteryOptimizationsIntent(this))
                    },
                    onOpenAppInfo = {
                        launchSafely(PermissionHelper.appDetailsIntent(this))
                    },
                    onAuthorizeGalleryOpen = { onAuthorized ->
                        requireDeviceLock("view Intruder Photos") {
                            refreshStateAsync()
                            onAuthorized()
                        }
                    },
                    onExportPhotoToGallery = { file ->
                        lifecycleScope.launch(Dispatchers.IO) {
                            val ok = IntruderCameraCapture.exportToGallery(this@MainActivity, file)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(
                                    this@MainActivity,
                                    if (ok) "Saved to Pictures/SafalGuard" else "Failed to save to gallery",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    onDeletePhoto = { file ->
                        lifecycleScope.launch(Dispatchers.IO) {
                            IntruderCameraCapture.deletePhoto(file)
                            refreshStateAsync()
                        }
                    },
                    onClearAllPhotos = {
                        lifecycleScope.launch(Dispatchers.IO) {
                            IntruderCameraCapture.clearAllPhotos(this@MainActivity)
                            refreshStateAsync()
                        }
                    }
                )
            }
        }
    }

    private fun updateStateAsync(block: () -> ProtectionConfig?) {
        lifecycleScope.launch(Dispatchers.IO) {
            val updated = block()
            if (updated != null) {
                withContext(Dispatchers.Main) {
                    configState = updated
                }
            }
        }
    }

    private fun refreshStateAsync() {
        lifecycleScope.launch(Dispatchers.IO) {
            val remote = SafalGuardStateProvider.fetchState(this@MainActivity)
            val readiness = PermissionHelper.getReadiness(
                context = this@MainActivity,
                remoteServiceConnected = remote?.second
            )
            val photos = IntruderCameraCapture.listPhotos(this@MainActivity)
            withContext(Dispatchers.Main) {
                if (remote != null) configState = remote.first
                readinessState = readiness
                intruderPhotos = photos
                isLoading = false
            }
        }
    }

    private fun requireDeviceLock(actionDescription: String, onAuthorized: () -> Unit) {
        if (!DeviceAuthManager.isDeviceSecure(this)) {
            onAuthorized()
            return
        }
        pendingCredentialAction = onAuthorized
        DeviceAuthManager.authenticate(
            activity = this,
            title = "Verify Device Lock",
            subtitle = "Authenticate to $actionDescription",
            credentialFallbackLauncher = credentialFallbackLauncher,
            onSuccess = {
                pendingCredentialAction = null
                onAuthorized()
            },
            onError = { message ->
                pendingCredentialAction = null
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun launchSafely(intent: Intent) {
        runCatching {
            startActivity(intent)
        }.onFailure {
            Toast.makeText(this, "Unable to open Settings.", Toast.LENGTH_SHORT).show()
        }
    }
}
