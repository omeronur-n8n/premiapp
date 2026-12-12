package com.omer.premiapp

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Uygulama kilidi: parmak izi / yüz tanıma, olmazsa telefonun PIN/desen kilidi.
 * Uygulama 30 saniyeden uzun arka planda kalınca yeniden kilitlenir.
 */
object AppLock {
    private const val AUTH = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    const val RELOCK_AFTER_MS = 30_000L

    private fun sp(ctx: Context) = ctx.getSharedPreferences("premi_session", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = sp(ctx).getBoolean("app_lock", false)
    fun setEnabled(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("app_lock", v).apply()

    /** Telefonda parmak izi/yüz ya da ekran kilidi tanımlı mı. */
    fun available(ctx: Context): Boolean =
        BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    fun prompt(activity: FragmentActivity, onSuccess: () -> Unit, onFail: (String) -> Unit = {}) {
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(code: Int, msg: CharSequence) = onFail(msg.toString())
        })
        p.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("PremiApp kilidi")
                .setSubtitle("Parmak izi, yüz ya da ekran kilidinle aç")
                .setAllowedAuthenticators(AUTH)
                .build()
        )
    }
}
