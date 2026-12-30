package com.qutbi.app.security

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/** Fingerprint check through the system prompt. The password always stays as the fallback. */
object Biometric {
    @Suppress("DEPRECATION")
    fun available(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= 29 ->
            context.getSystemService(BiometricManager::class.java)
                ?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        Build.VERSION.SDK_INT >= 28 ->
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        else -> false
    }

    fun ask(context: Context, title: String, cancel: String, onSuccess: () -> Unit) {
        if (Build.VERSION.SDK_INT < 28) return
        BiometricPrompt.Builder(context)
            .setTitle(title)
            .setNegativeButton(cancel, context.mainExecutor) { _, _ -> }
            .build()
            .authenticate(
                CancellationSignal(),
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onSuccess()
                    }
                }
            )
    }
}
