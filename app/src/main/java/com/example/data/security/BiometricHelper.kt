package com.example.data.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

data class BiometricCapability(
  val isAvailable: Boolean,
  val label: String,
)

object BiometricHelper {

  private const val ALLOWED_AUTHENTICATORS =
    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK

  fun checkCapability(context: Context): BiometricCapability {
    val manager = BiometricManager.from(context)
    return when (manager.canAuthenticate(ALLOWED_AUTHENTICATORS)) {
      BiometricManager.BIOMETRIC_SUCCESS ->
        BiometricCapability(true, "Fingerprint / Biometric Ready")
      BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
        BiometricCapability(false, "No Biometric Hardware")
      BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
        BiometricCapability(false, "Biometric Sensor Unavailable")
      BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
        BiometricCapability(false, "No Biometrics Enrolled")
      BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED ->
        BiometricCapability(false, "Security Update Required")
      else ->
        BiometricCapability(false, "Unavailable on This Device")
    }
  }

  fun authenticate(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    description: String,
    keystoreManager: KeystoreManager? = null,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    val executor = ContextCompat.getMainExecutor(activity)
    val callback = object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
        super.onAuthenticationSucceeded(result)
        onSuccess()
      }

      override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
        super.onAuthenticationError(errorCode, errString)
        onError(errString.toString())
      }

      override fun onAuthenticationFailed() {
        super.onAuthenticationFailed()
        // Keep prompt open for retry; final error is reported via onAuthenticationError.
      }
    }

    val prompt = BiometricPrompt(activity, executor, callback)
    val promptInfo = BiometricPrompt.PromptInfo.Builder()
      .setTitle(title)
      .setSubtitle(subtitle)
      .setDescription(description)
      .setNegativeButtonText("Cancel")
      .setConfirmationRequired(true)
      .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
      .build()

    val cryptoObject = try {
      keystoreManager?.let { BiometricPrompt.CryptoObject(it.createBiometricCipher()) }
    } catch (_: Exception) {
      null
    }

    if (cryptoObject != null) {
      val strongPromptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setDescription(description)
        .setNegativeButtonText("Cancel")
        .setConfirmationRequired(true)
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .build()
      try {
        prompt.authenticate(strongPromptInfo, cryptoObject)
      } catch (_: Exception) {
        prompt.authenticate(promptInfo)
      }
    } else {
      prompt.authenticate(promptInfo)
    }
  }
}
