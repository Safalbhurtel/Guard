package com.safalguard.app.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.safalguard.app.MainActivity
import com.safalguard.app.R
import com.safalguard.app.SafalGuardApp

/**
 * Lightweight, battery-efficient AccessibilityService that inspects system UI windows
 * ONLY when protection is enabled AND the device is genuinely locked.
 */
class SafalGuardAccessibilityService : AccessibilityService() {

    private lateinit var keyguardManager: KeyguardManager
    private lateinit var powerManager: PowerManager
    private lateinit var overlayManager: ShieldOverlayManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scratchRect = Rect()
    private var lastInspectElapsedMs = 0L
    private var lastUnlockElapsedMs = 0L
    @Volatile
    private var isForegroundActive = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    SafalGuardApp.instance.sessionManager.revokeImmediately()
                    overlayManager.hide()
                }

                Intent.ACTION_SCREEN_ON -> {
                    if (!isDeviceLocked()) {
                        lastUnlockElapsedMs = SystemClock.elapsedRealtime()
                        overlayManager.hide()
                    }
                }

                Intent.ACTION_USER_PRESENT -> {
                    lastUnlockElapsedMs = SystemClock.elapsedRealtime()
                    overlayManager.hide()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isServiceConnected = true
        activeInstance = this
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        overlayManager = ShieldOverlayManager(this) { dismissedSurface ->
            collapseBlockedSurface(dismissedSurface)
        }
        promoteForegroundShield()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val app = SafalGuardApp.instance
        val config = app.preferences.current

        // O(1) fast path: when paused, unlocked, or screen-off, exit immediately with zero IPC calls.
        if (!config.isProtectionEnabled) {
            if (overlayManager.isShowing) overlayManager.hide()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastUnlockElapsedMs < UNLOCK_TRANSITION_GRACE_MS || !isDeviceLocked()) {
            if (overlayManager.isShowing) overlayManager.hide()
            return
        }

        if (app.sessionManager.isTemporarilyAuthorized() || app.sessionManager.isAuthFlowActive()) {
            if (overlayManager.isShowing) overlayManager.hide()
            return
        }

        val pkg = event.packageName?.toString()
        if (pkg != null && !UiNodeInspector.isRelevantPackage(pkg)) return

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            now - lastInspectElapsedMs < INSPECT_THROTTLE_MS
        ) {
            return
        }
        lastInspectElapsedMs = now

        val threat = detectAcrossWindows(
            eventPackage = pkg,
            eventClass = event.className?.toString(),
            eventSource = event.source,
            blockPowerMenu = config.blockPowerMenu,
            blockQuickSettings = config.blockQuickSettings
        )

        // Re-check lock state after IPC traversal so unlock transitions never flash a split-second popup.
        if (threat != BlockedSurface.NONE && isDeviceLocked() &&
            SystemClock.elapsedRealtime() - lastUnlockElapsedMs >= UNLOCK_TRANSITION_GRACE_MS
        ) {
            collapseBlockedSurface(threat)
            overlayManager.show(threat)
        }
    }

    private fun detectAcrossWindows(
        eventPackage: String?,
        eventClass: String?,
        eventSource: AccessibilityNodeInfo?,
        blockPowerMenu: Boolean,
        blockQuickSettings: Boolean
    ): BlockedSurface {
        // 1. Scan all interactive system/overlay windows first (Power Menu & QS often sit in TYPE_SYSTEM)
        val interactiveWindows = windows
        if (!interactiveWindows.isNullOrEmpty()) {
            for (window in interactiveWindows) {
                if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM &&
                    window.type != AccessibilityWindowInfo.TYPE_APPLICATION &&
                    window.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
                ) {
                    continue
                }
                val winRoot = window.root ?: continue
                try {
                    val winPkg = winRoot.packageName?.toString()
                    if (!UiNodeInspector.isRelevantPackage(winPkg)) continue
                    val match = UiNodeInspector.inspectLive(
                        windowPackage = winPkg,
                        windowClass = eventClass,
                        root = winRoot,
                        scratchRect = scratchRect,
                        blockPowerMenu = blockPowerMenu,
                        blockQuickSettings = blockQuickSettings
                    )
                    if (match != BlockedSurface.NONE) return match
                } finally {
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        winRoot.recycle()
                    }
                }
            }
        }

        // 2. Active window root fallback
        val activeRoot = rootInActiveWindow
        if (activeRoot != null) {
            try {
                val match = UiNodeInspector.inspectLive(
                    windowPackage = eventPackage ?: activeRoot.packageName?.toString(),
                    windowClass = eventClass,
                    root = activeRoot,
                    scratchRect = scratchRect,
                    blockPowerMenu = blockPowerMenu,
                    blockQuickSettings = blockQuickSettings
                )
                if (match != BlockedSurface.NONE) return match
            } finally {
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    activeRoot.recycle()
                }
            }
        }

        // 3. Event source fallback
        if (eventSource != null) {
            try {
                val match = UiNodeInspector.inspectLive(
                    windowPackage = eventPackage ?: eventSource.packageName?.toString(),
                    windowClass = eventClass,
                    root = eventSource,
                    scratchRect = scratchRect,
                    blockPowerMenu = blockPowerMenu,
                    blockQuickSettings = blockQuickSettings
                )
                if (match != BlockedSurface.NONE) return match
            } finally {
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    eventSource.recycle()
                }
            }
        }

        return BlockedSurface.NONE
    }

    override fun onInterrupt() {
        overlayManager.hide()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isServiceConnected = false
        if (activeInstance === this) activeInstance = null
        isForegroundActive = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isServiceConnected = false
        if (activeInstance === this) activeInstance = null
        isForegroundActive = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenStateReceiver) }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        if (::overlayManager.isInitialized) {
            overlayManager.hide()
        }
        super.onDestroy()
    }

    private fun promoteForegroundShield() {
        if (isForegroundActive) return
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm != null) {
                val existing = nm.getNotificationChannel(SHIELD_CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        SHIELD_CHANNEL_ID,
                        getString(R.string.shield_channel_name),
                        NotificationManager.IMPORTANCE_MIN
                    ).apply {
                        setShowBadge(false)
                        enableLights(false)
                        enableVibration(false)
                        setSound(null, null)
                    }
                    nm.createNotificationChannel(channel)
                }
            }

            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification: Notification = NotificationCompat.Builder(this, SHIELD_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(getString(R.string.shield_notif_title))
                .setContentText(getString(R.string.shield_notif_text))
                .setOngoing(true)
                .setSilent(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(contentPendingIntent)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    SHIELD_NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(SHIELD_NOTIF_ID, notification)
            }
            isForegroundActive = true
        }.onFailure {
            isForegroundActive = false
        }
    }

    private fun isDeviceLocked(): Boolean {
        if (!powerManager.isInteractive) return false
        return if (keyguardManager.isDeviceSecure) {
            keyguardManager.isKeyguardLocked && keyguardManager.isDeviceLocked
        } else {
            keyguardManager.isKeyguardLocked
        }
    }

    private fun collapseBlockedSurface(surface: BlockedSurface) {
        when (surface) {
            BlockedSurface.QUICK_SETTINGS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                }
                performGlobalAction(GLOBAL_ACTION_BACK)
                mainHandler.postDelayed({
                    if (isDeviceLocked() &&
                        !SafalGuardApp.instance.sessionManager.isTemporarilyAuthorized()
                    ) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                        }
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }
                }, 90L)
            }

            BlockedSurface.POWER_MENU -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
                mainHandler.postDelayed({
                    if (isDeviceLocked() &&
                        !SafalGuardApp.instance.sessionManager.isTemporarilyAuthorized()
                    ) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }
                }, 90L)
                mainHandler.postDelayed({
                    if (isDeviceLocked() &&
                        !SafalGuardApp.instance.sessionManager.isTemporarilyAuthorized()
                    ) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }
                }, 200L)
            }

            BlockedSurface.NONE -> Unit
        }
    }

    companion object {
        @Volatile
        var isServiceConnected: Boolean = false
            private set

        @Volatile
        private var activeInstance: SafalGuardAccessibilityService? = null

        fun ensureForegroundShield() {
            activeInstance?.promoteForegroundShield()
        }

        private const val INSPECT_THROTTLE_MS = 65L
        private const val UNLOCK_TRANSITION_GRACE_MS = 500L
        private const val SHIELD_CHANNEL_ID = "safalguard_shield_status"
        private const val SHIELD_NOTIF_ID = 4102
    }
}
