package com.walletsecure

import android.app.Activity
import android.content.ContentValues.TAG
import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.resume

class WalletSecureModule(private val reactContext: ReactApplicationContext) :
  ReactContextBaseJavaModule(reactContext) {

  override fun getName() = "WalletSecure"

  private val prefs by lazy {
    reactContext.getSharedPreferences("wallet_secure_prefs", Context.MODE_PRIVATE)
  }

  @ReactMethod
  fun hasKey(alias: String, promise: Promise) {
    promise.resolve(prefs.contains(alias))
  }

  @ReactMethod
  fun deleteKey(alias: String, promise: Promise) {
    val ok = prefs.edit().remove(alias).commit()
    promise.resolve(ok)
  }

  @ReactMethod
  fun storeKey(alias: String, secret: String, prompt: ReadableMap, allowDeviceCredential: Boolean, promise: Promise) {
    val activity = reactApplicationContext.currentActivity as? FragmentActivity
    if (activity == null) {
      promise.reject("NO_ACTIVITY", "No current activity")
      return
    }

    val cfg = PromptCfg(
      title = prompt.getString("title") ?: "Authenticate",
      subtitle = prompt.getString("subtitle"),
      description = prompt.getString("description"),
      negativeButtonText = prompt.getString("negativeButtonText"),
      allowDeviceCredential = allowDeviceCredential
    )

    if (!BiometricHelper.canAuthenticate(activity, allowDeviceCredential)) {
      promise.reject("NO_BIOMETRIC", "Biometric or device credential not available/enrolled")
      return
    }

    CoroutineScope(Dispatchers.Main).launch {
      try {
        val key = KeyStoreManager.getOrCreateKey(alias, true)
        val result = authenticateWithCipher(activity, key, true, cfg)
        val cipher = result.cryptoObject?.cipher ?: run {
          promise.reject("NO_CRYPTO", "Missing cipher after auth")
          return@launch
        }
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        val payload = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        prefs.edit().putString(alias, payload).apply()
        promise.resolve(true)
      } catch (e: Throwable) {
        promise.reject("STORE_FAIL", e.message, e)
      }
    }
  }

  @ReactMethod
  fun retrieveKey(alias: String, prompt: ReadableMap, allowDeviceCredential: Boolean, promise: Promise) {
    val activity = reactApplicationContext.currentActivity as? FragmentActivity
    if (activity == null) {
      promise.reject("NO_ACTIVITY", "No current activity")
      return
    }

    val payload = prefs.getString(alias, null)
    if (payload == null) {
      promise.resolve(null)
      return
    }

    val cfg = PromptCfg(
      title = prompt.getString("title") ?: "Authenticate",
      subtitle = prompt.getString("subtitle"),
      description = prompt.getString("description"),
      negativeButtonText = prompt.getString("negativeButtonText"),
      allowDeviceCredential = allowDeviceCredential
    )

    CoroutineScope(Dispatchers.Main).launch {
      try {
        val key = KeyStoreManager.getOrCreateKey(alias, true)
        val parts = payload.split(":")
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)

        val result = authenticateWithCipher(activity, key, false, cfg, iv)
        val cipher = result.cryptoObject?.cipher ?: run {
          promise.reject("NO_CRYPTO", "Missing cipher after auth")
          return@launch
        }
        val plain = cipher.doFinal(cipherText)
        promise.resolve(String(plain, Charsets.UTF_8))
      } catch (e: Throwable) {
        promise.reject("RETRIEVE_FAIL", e.message, e)
      }
    }
  }

  // --- Biometric auth with Cipher binding ---
  // --- Biometric auth that binds a Cipher ---
  private suspend fun authenticateWithCipher(
    activity: FragmentActivity,
    key: SecretKey,
    forEncrypt: Boolean,
    cfg: PromptCfg,
    iv: ByteArray? = null
  ): BiometricPrompt.AuthenticationResult = suspendCancellableCoroutine { cont ->
    try {
      Log.v(TAG, "Reached here")
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      if (forEncrypt) {
        cipher.init(Cipher.ENCRYPT_MODE, key)
      } else {
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, key, spec)
      }

      val executor = ContextCompat.getMainExecutor(activity)
      val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            if (!cont.isCompleted) cont.resume(result)
          }

          override fun onAuthenticationError(code: Int, errString: CharSequence) {
            if (!cont.isCompleted) cont.resumeWith(
              Result.failure(RuntimeException("$code:$errString"))
            )
          }

          override fun onAuthenticationFailed() {
            // Will automatically retry
          }
        }
      )

      val info = BiometricHelper.buildPromptInfo(cfg)
      prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    } catch (e: Throwable) {
      Log.v(TAG, "exception reached",e)
      if (!cont.isCompleted) cont.resumeWith(Result.failure(e))
    }
  }


}
