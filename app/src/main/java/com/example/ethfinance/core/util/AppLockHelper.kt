package com.example.ethfinance.core.util

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Coordinates system Biometric (fingerprint/face) and Device Credential (PIN/pattern/password)
 * verification across API 24-35, including Keyguard fallback on older/OEM devices.
 */
object AppLockHelper {

    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    private const val STALE_PROMPT_TIMEOUT_MS = 30_000L

    @Volatile
    private var promptStartedAtMs: Long = 0L

    @Volatile
    private var pendingFallbackOnSuccess: (() -> Unit)? = null

    @Volatile
    private var pendingFallbackOnError: ((String?) -> Unit)? = null

    val isPromptInProgress: Boolean
        get() = promptStartedAtMs > 0L &&
            (System.currentTimeMillis() - promptStartedAtMs) < STALE_PROMPT_TIMEOUT_MS

    fun canAuthenticate(context: Context): Boolean {
        val biometricStatus = BiometricManager.from(context).canAuthenticate(ALLOWED_AUTHENTICATORS)
        if (biometricStatus == BiometricManager.BIOMETRIC_SUCCESS) {
            return true
        }
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return keyguardManager?.isDeviceSecure == true
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        launchDeviceCredentialFallback: ((Intent) -> Unit)? = null,
        onSuccess: () -> Unit,
        onError: (message: String?) -> Unit
    ) {
        if (isPromptInProgress) return
        if (!canAuthenticate(activity)) {
            onError("No fingerprint, face unlock, or screen lock PIN is set on this phone.")
            return
        }

        // On Android 7-10 (API < 30), if only PIN/pattern/password is set without fingerprint,
        // use KeyguardManager's confirm device credential intent directly for reliability.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && launchDeviceCredentialFallback != null) {
            val weakBiometricStatus = BiometricManager.from(activity)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            if (weakBiometricStatus != BiometricManager.BIOMETRIC_SUCCESS) {
                if (tryLaunchKeyguardCredential(activity, title, subtitle, launchDeviceCredentialFallback, onSuccess, onError)) {
                    return
                }
            }
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                clearPromptState()
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                clearPromptState()
                val shouldTryFallback = errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS ||
                    errorCode == BiometricPrompt.ERROR_HW_NOT_PRESENT ||
                    errorCode == BiometricPrompt.ERROR_HW_UNAVAILABLE
                if (shouldTryFallback &&
                    launchDeviceCredentialFallback != null &&
                    tryLaunchKeyguardCredential(activity, title, subtitle, launchDeviceCredentialFallback, onSuccess, onError)
                ) {
                    return
                }
                val userDismissed = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                onError(if (userDismissed) null else errString.toString())
            }
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()

        try {
            promptStartedAtMs = System.currentTimeMillis()
            BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
        } catch (t: Throwable) {
            clearPromptState()
            if (launchDeviceCredentialFallback != null &&
                tryLaunchKeyguardCredential(activity, title, subtitle, launchDeviceCredentialFallback, onSuccess, onError)
            ) {
                return
            }
            onError(t.localizedMessage ?: "Unable to start authentication.")
        }
    }

    fun onDeviceCredentialResult(resultCode: Int) {
        val onSuccess = pendingFallbackOnSuccess
        val onError = pendingFallbackOnError
        clearPromptState()
        if (resultCode == Activity.RESULT_OK) {
            onSuccess?.invoke()
        } else {
            onError?.invoke(null)
        }
    }

    @Suppress("DEPRECATION")
    private fun tryLaunchKeyguardCredential(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        launcher: (Intent) -> Unit,
        onSuccess: () -> Unit,
        onError: (String?) -> Unit
    ): Boolean {
        val keyguardManager = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            ?: return false
        if (!keyguardManager.isDeviceSecure) return false
        val intent = keyguardManager.createConfirmDeviceCredentialIntent(title, subtitle) ?: return false
        return try {
            pendingFallbackOnSuccess = onSuccess
            pendingFallbackOnError = onError
            promptStartedAtMs = System.currentTimeMillis()
            launcher(intent)
            true
        } catch (_: Throwable) {
            clearPromptState()
            false
        }
    }

    private fun clearPromptState() {
        promptStartedAtMs = 0L
        pendingFallbackOnSuccess = null
        pendingFallbackOnError = null
    }

    fun openDeviceSecuritySettings(context: Context) {
        val intent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }
}

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
