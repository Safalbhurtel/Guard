package com.safalguard.app.auth

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.result.ActivityResultLauncher
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Authenticates the user exclusively against the device's existing screen lock
 * (Biometric, PIN, Pattern, or Password) via BiometricPrompt and KeyguardManager.
 */
object DeviceAuthManager {

    fun isDeviceSecure(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceSecure
    }

    fun isDeviceLocked(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isKeyguardLocked || km.isDeviceLocked
    }

    @Suppress("DEPRECATION")
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        credentialFallbackLauncher: ActivityResultLauncher<Intent>?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isDeviceSecure) {
            onError("No screen lock is set on this device. Set a PIN, Pattern, or Password in Android Settings.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val strongOrCredential = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

            val biometricManager = BiometricManager.from(activity)
            val authenticators = when (biometricManager.canAuthenticate(strongOrCredential)) {
                BiometricManager.BIOMETRIC_SUCCESS -> strongOrCredential
                else -> {
                    val credentialOnly = BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    if (biometricManager.canAuthenticate(credentialOnly) == BiometricManager.BIOMETRIC_SUCCESS) {
                        credentialOnly
                    } else {
                        0
                    }
                }
            }

            if (authenticators != 0) {
                val promptInfo = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setAllowedAuthenticators(authenticators)
                    .build()

                showBiometricPrompt(activity, promptInfo, onSuccess, onError)
                return
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Android 9-10: BiometricPrompt supports setDeviceCredentialAllowed(true) when hardware/credential works,
            // otherwise fall back to KeyguardManager.createConfirmDeviceCredentialIntent.
            val canBiometric = BiometricManager.from(activity)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            if (canBiometric == BiometricManager.BIOMETRIC_SUCCESS) {
                val promptInfo = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setDeviceCredentialAllowed(true)
                    .build()

                showBiometricPrompt(activity, promptInfo, onSuccess, onError)
                return
            }
        }

        // Android 8.0-8.1 (API 26-27) or devices without enrolled biometrics on API 28-29:
        // Use KeyguardManager's native Confirm Device Credential intent.
        val confirmIntent = km.createConfirmDeviceCredentialIntent(title, subtitle)
        if (confirmIntent != null && credentialFallbackLauncher != null) {
            credentialFallbackLauncher.launch(confirmIntent)
        } else {
            onError("Unable to launch device screen lock verification.")
        }
    }

    private fun showBiometricPrompt(
        activity: FragmentActivity,
        promptInfo: BiometricPrompt.PromptInfo,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    val message = if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    ) {
                        "Authentication cancelled."
                    } else {
                        errString.toString()
                    }
                    onError(message)
                }
            }
        )
        prompt.authenticate(promptInfo)
    }
}
