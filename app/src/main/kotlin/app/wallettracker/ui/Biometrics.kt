package app.wallettracker.ui

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import app.wallettracker.R

/**
 * Fingerprint / face unlock through Android's own BiometricPrompt (no extra library).
 * Only "strong" biometrics are accepted.
 */
object Biometrics {

    fun available(context: Context): Boolean {
        val bm = context.getSystemService(BiometricManager::class.java) ?: return false
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            bm.canAuthenticate()
        }
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun prompt(activity: Activity, onSuccess: () -> Unit) {
        val executor = activity.mainExecutor
        val builder = BiometricPrompt.Builder(activity)
            .setTitle(activity.getString(R.string.app_name))
            .setSubtitle(activity.getString(R.string.unlock_subtitle))
            .setNegativeButton(activity.getString(R.string.use_pin), executor) { _, _ -> }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        }
        runCatching {
            builder.build().authenticate(CancellationSignal(), executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onSuccess()
            })
        }
    }
}
