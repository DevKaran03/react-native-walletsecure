package com.walletsecure

import android.app.Activity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

internal data class PromptCfg(
  val title: String,
  val subtitle: String?,
  val description: String?,
  val negativeButtonText: String?,
  val allowDeviceCredential: Boolean
)

internal object BiometricHelper {
  fun canAuthenticate(activity: Activity, allowDeviceCredential: Boolean): Boolean {
    val authenticators = if (allowDeviceCredential)
      BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    else BiometricManager.Authenticators.BIOMETRIC_STRONG

    val bm = BiometricManager.from(activity)
    val res = bm.canAuthenticate(authenticators)
    return res == BiometricManager.BIOMETRIC_SUCCESS
  }

  fun buildPrompt(activity: FragmentActivity, cfg: PromptCfg): BiometricPrompt {
    val executor = ContextCompat.getMainExecutor(activity)
    return BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {})
  }


  fun buildPromptInfo(cfg: PromptCfg): BiometricPrompt.PromptInfo {
    val builder = BiometricPrompt.PromptInfo.Builder()
      .setTitle(cfg.title)
      .setSubtitle(cfg.subtitle ?: "")
      .setDescription(cfg.description ?: "")

    if (cfg.allowDeviceCredential) {
      builder.setAllowedAuthenticators(
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
      )
    } else {
      builder.setNegativeButtonText(cfg.negativeButtonText ?: "Cancel")
      builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
    }
    return builder.build()
  }
}