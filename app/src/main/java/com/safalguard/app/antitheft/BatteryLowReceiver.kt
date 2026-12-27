package com.safalguard.app.antitheft

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.safalguard.app.SafalGuardApp

/**
 * Sends a single last-known/GPS location ping SMS when battery drops low (once per charge cycle).
 */
class BatteryLowReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val prefs = SafalGuardApp.instance.preferences

        when (action) {
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_BATTERY_OKAY -> {
                prefs.lowBatteryPingSentThisCycle = false
            }

            Intent.ACTION_BATTERY_LOW -> {
                val config = prefs.current
                if (!config.isProtectionEnabled || !config.lowBatteryPingEnabled) return
                if (config.trustedContacts.isEmpty()) return
                if (prefs.lowBatteryPingSentThisCycle) return

                prefs.lowBatteryPingSentThisCycle = true
                if (!AntiTheftTaskService.startBatteryLowPing(context)) {
                    val pending = goAsync()
                    OfflineLocationProvider.fetchSingleFix(context) { fix ->
                        val battery = SmsResponder.getBatteryPercent(context)
                        val body = SmsResponder.formatLocationSms(
                            fix = fix,
                            batteryPercent = battery,
                            prefix = "SafalGuard Low-Battery Alert:"
                        )
                        config.trustedContacts.forEach { number ->
                            SmsResponder.sendSms(context, number, body)
                        }
                        pending.finish()
                    }
                }
            }
        }
    }
}
