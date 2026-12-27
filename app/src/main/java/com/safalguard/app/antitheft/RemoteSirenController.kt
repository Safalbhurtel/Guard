package com.safalguard.app.antitheft

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

/**
 * Plays a loud 30-second alarm at MAX volume overriding silent, vibrate, muted streams, and DND
 * (when ACCESS_NOTIFICATION_POLICY is granted), stopping automatically after 30s OR immediately
 * when the phone is unlocked. Restores previous volume, ringer mode, and DND filter on stop.
 */
class RemoteSirenController(
    private val context: Context,
    private val onFinished: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var toneRunnable: Runnable? = null
    private var unlockReceiver: BroadcastReceiver? = null
    private var focusRequest: AudioFocusRequest? = null
    private var previousAlarmVolume: Int? = null
    private var wasAlarmStreamMuted: Boolean = false
    private var previousRingerMode: Int? = null
    private var previousDndFilter: Int? = null
    private var isStopped = false

    fun start(
        replySender: String?,
        preferredSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    ) {
        isStopped = false
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

        val failureReasons = mutableListOf<String>()

        // 1. Override DND (including Total Silence) only if DND is currently active
        val dndGranted = notificationManager?.isNotificationPolicyAccessGranted == true
        if (notificationManager != null) {
            val currentFilter = runCatching { notificationManager.currentInterruptionFilter }
                .getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
            if (currentFilter != NotificationManager.INTERRUPTION_FILTER_ALL) {
                if (dndGranted) {
                    runCatching {
                        previousDndFilter = currentFilter
                        notificationManager.setInterruptionFilter(
                            NotificationManager.INTERRUPTION_FILTER_ALL
                        )
                    }.onFailure {
                        failureReasons.add("DND override failed")
                    }
                } else {
                    failureReasons.add("DND active without permission")
                }
            }
        }

        // 2. Override silent/vibrate ringer mode (when policy access permits), unmute STREAM_ALARM, and max volume
        if (audioManager != null) {
            if (dndGranted) {
                runCatching {
                    val currentRinger = audioManager.ringerMode
                    if (currentRinger != AudioManager.RINGER_MODE_NORMAL) {
                        previousRingerMode = currentRinger
                        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    }
                }
            }

            runCatching {
                wasAlarmStreamMuted = audioManager.isStreamMute(AudioManager.STREAM_ALARM)
                if (wasAlarmStreamMuted) {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_ALARM,
                        AudioManager.ADJUST_UNMUTE,
                        0
                    )
                }
                previousAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                audioManager.setStreamVolume(
                    AudioManager.STREAM_ALARM,
                    maxVol,
                    AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE
                )
            }.onFailure {
                failureReasons.add("volume override blocked")
            }

            val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
            focusRequest = focusReq
            runCatching { audioManager.requestAudioFocus(focusReq) }
        } else {
            failureReasons.add("AudioManager unavailable")
        }

        // 3. Play loud alarm via MediaPlayer, with ToneGenerator fallback if URI is null or fails
        val startedMediaPlayer = startMediaPlayerAlarm()
        val startedToneFallback = if (!startedMediaPlayer) startToneGeneratorAlarm() else false

        if (!startedMediaPlayer && !startedToneFallback) {
            if (!replySender.isNullOrBlank()) {
                SmsResponder.sendSms(
                    context = context,
                    destination = replySender,
                    message = "SafalGuard Siren failed: unable to start alarm audio (${failureReasons.joinToString(", ")}).",
                    preferredSubId = preferredSubId
                )
            }
            stop()
            return
        }

        if (failureReasons.isNotEmpty() && !replySender.isNullOrBlank()) {
            SmsResponder.sendSms(
                context = context,
                destination = replySender,
                message = "SafalGuard Siren playing (${failureReasons.joinToString(", ")}).",
                preferredSubId = preferredSubId
            )
        }

        // 4. Listen for real screen unlock to stop siren immediately
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_USER_PRESENT) {
                    stop()
                }
            }
        }
        unlockReceiver = receiver
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // 5. Stop automatically after 30 seconds
        mainHandler.postDelayed({ stop() }, SIREN_DURATION_MS)
    }

    private fun startMediaPlayerAlarm(): Boolean {
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return false

        return runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, alarmUri)
                isLooping = true
                prepare()
                setVolume(1.0f, 1.0f)
                start()
            }
            mediaPlayer = player
            true
        }.getOrDefault(false)
    }

    private fun startToneGeneratorAlarm(): Boolean {
        return runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            toneGenerator = tg
            val pulse = object : Runnable {
                override fun run() {
                    if (isStopped) return
                    runCatching { tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 900) }
                    mainHandler.postDelayed(this, 1000L)
                }
            }
            toneRunnable = pulse
            mainHandler.post(pulse)
            true
        }.getOrDefault(false)
    }

    fun stop() {
        if (isStopped) return
        isStopped = true
        mainHandler.removeCallbacksAndMessages(null)

        unlockReceiver?.let { rec ->
            unlockReceiver = null
            runCatching { context.unregisterReceiver(rec) }
        }

        mediaPlayer?.let { player ->
            mediaPlayer = null
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }

        toneRunnable = null
        toneGenerator?.let { tg ->
            toneGenerator = null
            runCatching {
                tg.stopTone()
                tg.release()
            }
        }

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        focusRequest?.let { req ->
            focusRequest = null
            runCatching { am?.abandonAudioFocusRequest(req) }
        }

        previousAlarmVolume?.let { prev ->
            previousAlarmVolume = null
            runCatching { am?.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0) }
        }

        if (wasAlarmStreamMuted) {
            wasAlarmStreamMuted = false
            runCatching {
                am?.adjustStreamVolume(AudioManager.STREAM_ALARM, AudioManager.ADJUST_MUTE, 0)
            }
        }

        previousRingerMode?.let { prev ->
            previousRingerMode = null
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm?.isNotificationPolicyAccessGranted == true) {
                runCatching { am?.ringerMode = prev }
            }
        }

        previousDndFilter?.let { prev ->
            previousDndFilter = null
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm?.isNotificationPolicyAccessGranted == true) {
                runCatching { nm.setInterruptionFilter(prev) }
            }
        }

        onFinished()
    }

    private companion object {
        const val SIREN_DURATION_MS = 30_000L
    }
}
