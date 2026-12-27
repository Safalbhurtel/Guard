package com.safalguard.app.util

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.safalguard.app.R
import com.safalguard.app.admin.SafalGuardDeviceAdminReceiver
import com.safalguard.app.auth.DeviceAuthManager
import com.safalguard.app.service.SafalGuardAccessibilityService

data class ProtectionReadiness(
    val accessibilityEnabled: Boolean,
    val accessibilityNeedsRestart: Boolean,
    val overlayGranted: Boolean,
    val deviceAdminActive: Boolean,
    val deviceSecure: Boolean,
    val smsGranted: Boolean,
    val locationGranted: Boolean,
    val backgroundLocationGranted: Boolean,
    val cameraGranted: Boolean,
    val dndAccessGranted: Boolean,
    val batteryUnrestricted: Boolean
) {
    val corePermissionsReady: Boolean
        get() = accessibilityEnabled && overlayGranted

    val smsTrackerReady: Boolean
        get() = smsGranted && locationGranted

    val intruderCamReady: Boolean
        get() = deviceAdminActive && cameraGranted

    val allRuntimeExtrasGranted: Boolean
        get() = smsGranted && locationGranted && backgroundLocationGranted && cameraGranted && dndAccessGranted
}

object PermissionHelper {

    fun getReadiness(
        context: Context,
        remoteServiceConnected: Boolean? = null
    ): ProtectionReadiness {
        val smsGranted = hasPermission(context, Manifest.permission.RECEIVE_SMS) &&
            hasPermission(context, Manifest.permission.SEND_SMS)
        val fineLoc = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val bgLoc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            hasPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            fineLoc
        }

        val inSettings = isAccessibilityListedInSettings(context)
        val bound = isAccessibilityBound(context, remoteServiceConnected)

        return ProtectionReadiness(
            accessibilityEnabled = bound,
            accessibilityNeedsRestart = inSettings && !bound,
            overlayGranted = canDrawOverlays(context),
            deviceAdminActive = isDeviceAdminActive(context),
            deviceSecure = DeviceAuthManager.isDeviceSecure(context),
            smsGranted = smsGranted,
            locationGranted = fineLoc,
            backgroundLocationGranted = bgLoc,
            cameraGranted = hasPermission(context, Manifest.permission.CAMERA),
            dndAccessGranted = isDndAccessGranted(context),
            batteryUnrestricted = isIgnoringBatteryOptimizations(context)
        )
    }

    fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun isDndAccessGranted(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    private fun isAccessibilityListedInSettings(context: Context): Boolean {
        val expectedComponent = ComponentName(context, SafalGuardAccessibilityService::class.java)
        val expectedFlattened = expectedComponent.flattenToString()
        val expectedShort = expectedComponent.flattenToShortString()

        val enabled = Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        ) == 1
        if (!enabled) return false

        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = splitter.next()
            if (component.equals(expectedFlattened, ignoreCase = true) ||
                component.equals(expectedShort, ignoreCase = true)
            ) {
                return true
            }
        }
        return false
    }

    private fun isAccessibilityBound(
        context: Context,
        remoteServiceConnected: Boolean? = null
    ): Boolean {
        if (remoteServiceConnected == true || SafalGuardAccessibilityService.isServiceConnected) {
            return true
        }
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val inActiveList = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
                serviceInfo.packageName == context.packageName &&
                    serviceInfo.name == SafalGuardAccessibilityService::class.java.name
            }
        return inActiveList && isAccessibilityListedInSettings(context)
    }

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return dpm.isAdminActive(SafalGuardDeviceAdminReceiver.componentName(context))
    }

    fun removeDeviceAdmin(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        val admin = SafalGuardDeviceAdminReceiver.componentName(context)
        if (dpm.isAdminActive(admin)) {
            dpm.removeActiveAdmin(admin)
            return true
        }
        return false
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun accessibilitySettingsIntent(): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun overlaySettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun deviceAdminIntent(context: Context): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                SafalGuardDeviceAdminReceiver.componentName(context)
            )
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                context.getString(R.string.device_admin_explanation)
            )
        }
    }

    fun securitySettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        } else {
            Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun dndAccessSettingsIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun appDetailsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizationsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun foregroundRuntimePermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list.toTypedArray()
    }
}
