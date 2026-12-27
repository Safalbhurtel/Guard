package com.safalguard.app.antitheft

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import java.util.Locale

object SmsResponder {

    private const val ACTION_SMS_SENT = "com.safalguard.app.SMS_SENT"

    fun getBatteryPercent(context: Context): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (prop in 0..100) return prop

        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100) / scale else -1
    }

    fun formatLocationSms(
        fix: OfflineLocationFix?,
        batteryPercent: Int,
        prefix: String = ""
    ): String {
        val batteryLabel = if (batteryPercent >= 0) "${batteryPercent}%" else "?"
        if (fix == null) {
            return buildString {
                if (prefix.isNotBlank()) append(prefix).append('\n')
                append("Location unavailable (GPS off or no fix). Bat: ").append(batteryLabel)
            }
        }

        val latStr = String.format(Locale.US, "%.6f", fix.latitude)
        val lngStr = String.format(Locale.US, "%.6f", fix.longitude)
        val accMeters = fix.accuracyMeters.toInt().coerceAtLeast(1)
        val modeTag = if (fix.isLastKnown) " (last known)" else ""

        return buildString {
            if (prefix.isNotBlank()) append(prefix).append('\n')
            append("https://maps.google.com/?q=").append(latStr).append(',').append(lngStr)
            if (modeTag.isNotEmpty()) append(modeTag)
            append('\n')
            append("Acc: ").append(accMeters).append("m | Bat: ").append(batteryLabel)
        }
    }

    fun extractSubscriptionId(intent: Intent?): Int {
        if (intent == null) return SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val keys = arrayOf(
            "subscription",
            "android.telephony.extra.SUBSCRIPTION_INDEX",
            "sub_id"
        )
        for (key in keys) {
            val id = intent.getIntExtra(key, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
            if (id != SubscriptionManager.INVALID_SUBSCRIPTION_ID && id >= 0) {
                return id
            }
        }
        return SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    fun sendSms(
        context: Context,
        destination: String,
        message: String,
        preferredSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    ): Boolean {
        val candidateSubs = resolveCandidateSubscriptions(context, preferredSubId)
        val primarySub = candidateSubs.firstOrNull() ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val fallbackSub = candidateSubs.drop(1).firstOrNull()

        return sendOnSubscription(context, destination, message, primarySub, fallbackSub)
    }

    private fun sendOnSubscription(
        context: Context,
        destination: String,
        message: String,
        subId: Int,
        fallbackSubId: Int?
    ): Boolean {
        return runCatching {
            val manager = getSmsManager(context, subId) ?: return false

            val appContext = context.applicationContext
            val sentAction = "$ACTION_SMS_SENT.${System.nanoTime()}"
            val sentReceiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    runCatching { appContext.unregisterReceiver(this) }
                    if (resultCode != Activity.RESULT_OK && fallbackSubId != null) {
                        sendOnSubscription(appContext, destination, message, fallbackSubId, null)
                    }
                }
            }

            ContextCompat.registerReceiver(
                appContext,
                sentReceiver,
                IntentFilter(sentAction),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )

            val sentIntent = PendingIntent.getBroadcast(
                appContext,
                (System.nanoTime() and 0x7FFFFFFF).toInt(),
                Intent(sentAction).setPackage(appContext.packageName),
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            )

            if (message.length <= 160) {
                manager.sendTextMessage(destination, null, message, sentIntent, null)
            } else {
                val parts = manager.divideMessage(message)
                val sentIntents = ArrayList<PendingIntent>(parts.size).apply {
                    add(sentIntent)
                }
                manager.sendMultipartTextMessage(destination, null, parts, sentIntents, null)
            }
            true
        }.getOrElse {
            if (fallbackSubId != null) {
                sendOnSubscription(context, destination, message, fallbackSubId, null)
            } else {
                false
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveCandidateSubscriptions(context: Context, preferredSubId: Int): List<Int> {
        val candidates = LinkedHashSet<Int>()
        if (preferredSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && preferredSubId >= 0) {
            candidates.add(preferredSubId)
        }

        val defaultSmsSub = SubscriptionManager.getDefaultSmsSubscriptionId()
        if (defaultSmsSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID && defaultSmsSub >= 0) {
            candidates.add(defaultSmsSub)
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            == PackageManager.PERMISSION_GRANTED
        ) {
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE)
                as? SubscriptionManager
            @Suppress("DEPRECATION")
            val activeList = runCatching { sm?.activeSubscriptionInfoList }.getOrNull().orEmpty()
            for (info in activeList) {
                if (info.subscriptionId >= 0) {
                    candidates.add(info.subscriptionId)
                }
            }
        }

        if (candidates.isEmpty()) {
            candidates.add(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        }
        return candidates.toList()
    }

    @Suppress("DEPRECATION")
    private fun getSmsManager(context: Context, subId: Int): SmsManager? {
        return if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && subId >= 0) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)?.createForSubscriptionId(subId)
            } else {
                SmsManager.getSmsManagerForSubscriptionId(subId)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            }
        }
    }
}
