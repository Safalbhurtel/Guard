package com.safalguard.app.auth

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import com.safalguard.app.SafalGuardApp
import com.safalguard.app.service.ShieldOverlayManager

/**
 * Translucent FragmentActivity launched from the lock-screen shield overlay
 * to verify the phone's existing lock screen credential via KeyguardManager / BiometricPrompt.
 */
class AuthPromptActivity : FragmentActivity() {

    private val credentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onVerified()
        } else {
            finishQuietly()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenWindow()

        val reason = intent.getStringExtra(EXTRA_REASON) ?: "protected controls"
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager

        if (km == null || !km.isDeviceSecure) {
            Toast.makeText(
                this,
                "Please set a phone screen lock in Settings to use SafalGuard.",
                Toast.LENGTH_LONG
            ).show()
            finishQuietly()
            return
        }

        // If the system keyguard is currently locked, requestDismissKeyguard uses the
        // phone's native lock screen UI without conflicting with lock-screen biometric sensors.
        if (km.isKeyguardLocked && km.isDeviceLocked) {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        onVerified()
                    }

                    override fun onDismissCancelled() {
                        finishQuietly()
                    }

                    override fun onDismissError() {
                        runBiometricOrCredentialFallback(reason)
                    }
                }
            )
        } else {
            runBiometricOrCredentialFallback(reason)
        }
    }

    private fun runBiometricOrCredentialFallback(reason: String) {
        DeviceAuthManager.authenticate(
            activity = this,
            title = "Verify Device Lock",
            subtitle = "Authenticate to allow $reason",
            credentialFallbackLauncher = credentialLauncher,
            onSuccess = { onVerified() },
            onError = { finishQuietly() }
        )
    }

    private fun onVerified() {
        val app = SafalGuardApp.instance
        val graceSeconds = app.preferences.current.gracePeriodSeconds
        app.sessionManager.grantTemporaryAccess(graceSeconds)
        ShieldOverlayManager.hideActiveOverlay()
        Toast.makeText(
            this,
            "Verified for ${graceSeconds}s. Protection re-arms automatically.",
            Toast.LENGTH_SHORT
        ).show()
        finishQuietly()
    }

    private fun finishQuietly() {
        SafalGuardApp.instance.sessionManager.endAuthFlow()
        if (!isFinishing) {
            finish()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    override fun onDestroy() {
        SafalGuardApp.instance.sessionManager.endAuthFlow()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    companion object {
        private const val EXTRA_REASON = "extra_reason"

        fun createIntent(context: Context, reason: String): Intent {
            return Intent(context, AuthPromptActivity::class.java).apply {
                putExtra(EXTRA_REASON, reason)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            }
        }
    }
}
