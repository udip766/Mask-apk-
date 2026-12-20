package com.example.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricCapability(val title: String, val detail: String, val canAuthenticate: Boolean) {
    READY(
        title = "Fingerprint & Face Ready",
        detail = "Device biometric hardware is active and enrolled.",
        canAuthenticate = true
    ),
    NOT_ENROLLED(
        title = "Biometrics Not Enrolled",
        detail = "Add a fingerprint or face profile in Android Security Settings.",
        canAuthenticate = false
    ),
    NO_HARDWARE(
        title = "No Biometric Sensor",
        detail = "This device does not report fingerprint or face hardware. Master PIN remains active.",
        canAuthenticate = false
    ),
    UNAVAILABLE(
        title = "Sensor Temporarily Unavailable",
        detail = "Biometric hardware is busy or unavailable right now.",
        canAuthenticate = false
    )
}

data class BiometricHardwareSummary(
    val capability: BiometricCapability,
    val hasFingerprintFeature: Boolean,
    val hasFaceFeature: Boolean
) {
    val sensorLabel: String
        get() = when {
            hasFingerprintFeature && hasFaceFeature -> "Fingerprint & Face Unlock"
            hasFaceFeature -> "Face Unlock"
            hasFingerprintFeature -> "Fingerprint Unlock"
            else -> "Biometric Sensor"
        }
}

object BiometricAuthHelper {

    private const val COMBINED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK

    private const val STRONG_ONLY_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG

    fun getHardwareSummary(context: Context): BiometricHardwareSummary {
        val biometricManager = BiometricManager.from(context)
        val combinedStatus = safeCanAuthenticate(biometricManager, COMBINED_AUTHENTICATORS)
        val status = if (combinedStatus == BiometricManager.BIOMETRIC_SUCCESS) {
            combinedStatus
        } else {
            val strongStatus = safeCanAuthenticate(biometricManager, STRONG_ONLY_AUTHENTICATORS)
            if (strongStatus == BiometricManager.BIOMETRIC_SUCCESS) strongStatus else combinedStatus
        }

        val capability = when (status) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.READY
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability.NOT_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> BiometricCapability.NO_HARDWARE
            else -> BiometricCapability.UNAVAILABLE
        }

        val pm = context.packageManager
        val hasFingerprint = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        val hasFace = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm.hasSystemFeature(PackageManager.FEATURE_FACE)
        } else {
            false
        }

        return BiometricHardwareSummary(
            capability = capability,
            hasFingerprintFeature = hasFingerprint,
            hasFaceFeature = hasFace
        )
    }

    private fun safeCanAuthenticate(manager: BiometricManager, authenticators: Int): Int {
        return try {
            manager.canAuthenticate(authenticators)
        } catch (_: Exception) {
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onSuccess: () -> Unit,
        onFallbackToPin: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        val summary = getHardwareSummary(activity)
        if (!summary.capability.canAuthenticate) {
            onError(summary.capability.detail)
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                when (errorCode) {
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_CANCELED -> onFallbackToPin()
                    else -> onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        try {
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText(negativeButtonText)
                .setAllowedAuthenticators(COMBINED_AUTHENTICATORS)
                .build()
            prompt.authenticate(promptInfo)
        } catch (_: Exception) {
            // Fallback for OEM devices (e.g., certain ColorOS / MediaTek builds) that only allow BIOMETRIC_STRONG
            try {
                val strongInfo = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setNegativeButtonText(negativeButtonText)
                    .setAllowedAuthenticators(STRONG_ONLY_AUTHENTICATORS)
                    .build()
                prompt.authenticate(strongInfo)
            } catch (ex: Exception) {
                onError(ex.localizedMessage ?: "Biometric prompt unavailable. Please use your Master PIN.")
            }
        }
    }
}
