package com.safalguard.app.antitheft

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.telephony.SubscriptionManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.safalguard.app.R
import com.safalguard.app.SafalGuardApp

/**
 * Ultra-short-lived foreground task service invoked ONLY when a trusted SMS trigger,
 * low-battery last ping, or 3x failed-unlock intruder event requires async hardware completion.
 * Acquires a brief timed WakeLock only during the active event and stops immediately on completion.
 */
class AntiTheftTaskService : Service() {

    private var activeSiren: RemoteSirenController? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        ensureChannel()

        when (action) {
            ACTION_SMS_LOCATION -> {
                acquireTimedWakeLock(22_000L)
                startTypedForeground(
                    message = getString(R.string.task_notif_location),
                    fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                    } else 0
                )
                val replyTo = intent.getStringExtra(EXTRA_SENDER)
                val subId = intent.getIntExtra(
                    EXTRA_SUB_ID,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
                )
                handleLocationPing(
                    destinations = listOfNotNull(replyTo),
                    prefix = "",
                    preferredSubId = subId,
                    startId = startId
                )
            }

            ACTION_BATTERY_LOW_PING -> {
                acquireTimedWakeLock(22_000L)
                startTypedForeground(
                    message = getString(R.string.task_notif_location),
                    fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                    } else 0
                )
                val contacts = SafalGuardApp.instance.preferences.current.trustedContacts
                handleLocationPing(
                    destinations = contacts,
                    prefix = "SafalGuard Low-Battery Alert:",
                    preferredSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                    startId = startId
                )
            }

            ACTION_REMOTE_SIREN -> {
                acquireTimedWakeLock(35_000L)
                startTypedForeground(
                    message = getString(R.string.task_notif_siren),
                    fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    } else 0
                )
                val replyTo = intent.getStringExtra(EXTRA_SENDER)
                val subId = intent.getIntExtra(
                    EXTRA_SUB_ID,
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
                )
                activeSiren?.stop()
                val controller = RemoteSirenController(this) {
                    activeSiren = null
                    finishForeground(startId)
                }
                activeSiren = controller
                controller.start(replyTo, subId)
            }

            ACTION_INTRUDER_PHOTO -> {
                acquireTimedWakeLock(12_000L)
                startTypedForeground(
                    message = getString(R.string.task_notif_camera),
                    fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                    } else 0
                )
                IntruderCameraCapture.captureSingleFrontPhoto(this) {
                    finishForeground(startId)
                }
            }

            else -> stopSelf(startId)
        }

        return START_NOT_STICKY
    }

    private fun handleLocationPing(
        destinations: List<String>,
        prefix: String,
        preferredSubId: Int,
        startId: Int
    ) {
        if (destinations.isEmpty()) {
            finishForeground(startId)
            return
        }

        OfflineLocationProvider.fetchSingleFix(this) { fix ->
            val battery = SmsResponder.getBatteryPercent(this)
            val body = SmsResponder.formatLocationSms(fix, battery, prefix)
            if (fix != null) {
                SafalGuardApp.instance.preferences.setLastCoordsText(
                    SmsResponder.formatLocationSms(fix, battery)
                )
            }
            destinations.forEach { number ->
                SmsResponder.sendSms(this, number, body, preferredSubId)
            }
            finishForeground(startId)
        }
    }

    private fun acquireTimedWakeLock(timeoutMs: Long) {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SafalGuard:TaskWakeLock")
            wl.setReferenceCounted(false)
            wl.acquire(timeoutMs)
            wakeLock = wl
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { wl ->
            wakeLock = null
            runCatching {
                if (wl.isHeld) wl.release()
            }
        }
    }

    private fun finishForeground(startId: Int) {
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    private fun startTypedForeground(message: String, fgsType: Int) {
        val notification = buildNotification(message)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && fgsType != 0) {
            runCatching {
                startForeground(NOTIFICATION_ID, notification, fgsType)
            }.onFailure {
                // Fall back to SHORT_SERVICE if OEM restricts typed background FGS
                runCatching {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
                    )
                }
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && fgsType != 0) {
            runCatching {
                startForeground(NOTIFICATION_ID, notification, fgsType)
            }.onFailure {
                runCatching { startForeground(NOTIFICATION_ID, notification) }
            }
        } else {
            runCatching { startForeground(NOTIFICATION_ID, notification) }
        }
    }

    private fun buildNotification(message: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.task_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        activeSiren?.stop()
        activeSiren = null
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "safalguard_task_channel"
        private const val NOTIFICATION_ID = 4401
        private const val EXTRA_SENDER = "extra_sender"
        private const val EXTRA_SUB_ID = "extra_sub_id"

        private const val ACTION_SMS_LOCATION = "com.safalguard.app.action.SMS_LOCATION"
        private const val ACTION_REMOTE_SIREN = "com.safalguard.app.action.REMOTE_SIREN"
        private const val ACTION_BATTERY_LOW_PING = "com.safalguard.app.action.BATTERY_LOW_PING"
        private const val ACTION_INTRUDER_PHOTO = "com.safalguard.app.action.INTRUDER_PHOTO"

        fun startSmsLocation(context: Context, sender: String, subId: Int): Boolean {
            return startSafely(
                context,
                Intent(context, AntiTheftTaskService::class.java).apply {
                    action = ACTION_SMS_LOCATION
                    putExtra(EXTRA_SENDER, sender)
                    putExtra(EXTRA_SUB_ID, subId)
                }
            )
        }

        fun startRemoteSiren(context: Context, sender: String, subId: Int): Boolean {
            return startSafely(
                context,
                Intent(context, AntiTheftTaskService::class.java).apply {
                    action = ACTION_REMOTE_SIREN
                    putExtra(EXTRA_SENDER, sender)
                    putExtra(EXTRA_SUB_ID, subId)
                }
            )
        }

        fun startBatteryLowPing(context: Context): Boolean {
            return startSafely(
                context,
                Intent(context, AntiTheftTaskService::class.java).apply {
                    action = ACTION_BATTERY_LOW_PING
                }
            )
        }

        fun startIntruderCapture(context: Context): Boolean {
            return startSafely(
                context,
                Intent(context, AntiTheftTaskService::class.java).apply {
                    action = ACTION_INTRUDER_PHOTO
                }
            )
        }

        private fun startSafely(context: Context, intent: Intent): Boolean {
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }
    }
}
