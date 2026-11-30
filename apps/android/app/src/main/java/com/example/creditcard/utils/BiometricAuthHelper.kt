package com.example.creditcard.utils

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.creditcard.R

object BiometricAuthHelper {
    private const val AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK

    fun canAuthenticate(context: Context): Boolean {
        return BiometricManager.from(context.applicationContext).canAuthenticate(AUTHENTICATORS) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun modalityLabel(context: Context): String {
        val packageManager = context.applicationContext.packageManager
        val hasFingerprint = packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        val hasFace = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_FACE)
        val hasIris = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_IRIS)

        val resId = when {
            hasFingerprint && !hasFace && !hasIris -> R.string.bio_modality_fingerprint
            hasFace && !hasFingerprint && !hasIris -> R.string.bio_modality_face
            hasIris && !hasFingerprint && !hasFace -> R.string.bio_modality_iris
            else -> R.string.bio_modality_generic
        }
        return context.getString(resId)
    }

    fun unlockLabel(context: Context): String = context.getString(R.string.bio_unlock_with, modalityLabel(context))

    fun availabilityMessage(context: Context): String {
        val label = modalityLabel(context)
        return when (BiometricManager.from(context.applicationContext).canAuthenticate(AUTHENTICATORS)) {
            BiometricManager.BIOMETRIC_SUCCESS -> context.getString(R.string.bio_avail_supported, label)
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> context.getString(R.string.bio_avail_no_hardware)
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> context.getString(R.string.bio_avail_unavailable)
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> context.getString(R.string.bio_avail_none_enrolled)
            else -> context.getString(R.string.bio_avail_unsupported)
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String = activity.getString(R.string.bio_use_pin),
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errString.toString())
                }

                override fun onAuthenticationFailed() {
                    // 单次识别未匹配时系统弹窗会保持打开并允许继续重试，不视为终态错误。
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(promptInfo)
    }
}

fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return current as? FragmentActivity
}
