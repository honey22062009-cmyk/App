package com.example.core.system

import android.app.Activity
import android.content.DialogInterface
import android.os.Build
import android.os.CancellationSignal

/**
 * Uses Android's system biometric prompt. No biometric template or biometric data
 * is read or stored by Strict Blocker; the app only receives the OS authentication result.
 */
object BiometricAuthenticator {
    fun isPlatformSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    fun authenticate(
        activity: Activity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isPlatformSupported()) {
            onError("Biometric unlock requires Android 9 or later. Use your app PIN.")
            return
        }

        try {
            val executor = activity.mainExecutor
            val prompt = android.hardware.biometrics.BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton(
                    "Use PIN instead",
                    executor,
                    DialogInterface.OnClickListener { _, _ -> }
                )
                .build()

            prompt.authenticate(
                CancellationSignal(),
                executor,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult
                    ) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence
                    ) {
                        // Cancellation and the negative button are normal PIN fallbacks.
                        if (errorCode == 5 || errorCode == 10 || errorCode == 13) return
                        onError(errString.toString().ifBlank { "Biometric authentication failed." })
                    }
                }
            )
        } catch (error: Exception) {
            onError(error.message ?: "Biometric authentication is unavailable. Use your app PIN.")
        }
    }
}
