package com.safalguard.app.antitheft

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.safalguard.app.SafalGuardApp

/**
 * Trigger-only SMS BroadcastReceiver.
 * Immediately exits for all non-trusted numbers or non-matching messages with zero overhead.
 */
class SmsCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val config = SafalGuardApp.instance.preferences.current
        if (!config.isProtectionEnabled || config.trustedContacts.isEmpty()) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender = messages.firstOrNull()?.originatingAddress ?: return
        if (!SmsCommandMatcher.isTrustedSender(sender, config.trustedContacts)) {
            return
        }

        val fullBody = buildString {
            messages.forEach { part ->
                part.messageBody?.let { append(it) }
            }
        }
        val subId = SmsResponder.extractSubscriptionId(intent)

        when (SmsCommandMatcher.matchCommand(fullBody, config.locationKeyword, config.sirenKeyword)) {
            SmsCommand.LOCATION -> {
                if (!AntiTheftTaskService.startSmsLocation(context, sender, subId)) {
                    val pending = goAsync()
                    OfflineLocationProvider.fetchSingleFix(context) { fix ->
                        val battery = SmsResponder.getBatteryPercent(context)
                        SmsResponder.sendSms(
                            context = context,
                            destination = sender,
                            message = SmsResponder.formatLocationSms(fix, battery),
                            preferredSubId = subId
                        )
                        pending.finish()
                    }
                }
            }

            SmsCommand.SIREN -> {
                if (!AntiTheftTaskService.startRemoteSiren(context, sender, subId)) {
                    val pending = goAsync()
                    val controller = RemoteSirenController(context.applicationContext) {
                        pending.finish()
                    }
                    controller.start(sender, subId)
                }
            }

            SmsCommand.NONE -> return
        }
    }
}
