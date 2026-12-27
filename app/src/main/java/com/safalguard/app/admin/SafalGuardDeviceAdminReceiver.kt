package com.safalguard.app.admin

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import com.safalguard.app.R
import com.safalguard.app.SafalGuardApp
import com.safalguard.app.antitheft.AntiTheftTaskService
import com.safalguard.app.antitheft.IntruderCameraCapture

/**
 * Device Admin receiver that prevents easy uninstallation and monitors consecutive
 * failed unlock attempts to trigger silent front-camera intruder capture.
 */
class SafalGuardDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return context.getString(R.string.device_admin_disable_warning)
    }

    override fun onPasswordFailed(context: Context, intent: Intent, user: UserHandle) {
        super.onPasswordFailed(context, intent, user)
        val prefs = SafalGuardApp.instance.preferences
        val config = prefs.current
        if (!config.isProtectionEnabled || !config.intruderPhotoEnabled) return

        val count = prefs.incrementFailedUnlockCount()
        if (count >= MAX_FAILED_ATTEMPTS) {
            prefs.resetFailedUnlockCount()
            if (!AntiTheftTaskService.startIntruderCapture(context)) {
                val pending = goAsync()
                IntruderCameraCapture.captureSingleFrontPhoto(context) {
                    pending.finish()
                }
            }
        }
    }

    override fun onPasswordSucceeded(context: Context, intent: Intent, user: UserHandle) {
        super.onPasswordSucceeded(context, intent, user)
        SafalGuardApp.instance.preferences.resetFailedUnlockCount()
    }

    companion object {
        const val MAX_FAILED_ATTEMPTS = 3

        fun componentName(context: Context): ComponentName {
            return ComponentName(context, SafalGuardDeviceAdminReceiver::class.java)
        }
    }
}
