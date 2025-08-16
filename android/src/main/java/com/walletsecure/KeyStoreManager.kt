package com.walletsecure

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

internal object KeyStoreManager {
  private const val ANDROID_KEYSTORE = "AndroidKeyStore"
  private const val TAG = "KeyStoreManager"

  fun getOrCreateKey(alias: String, requireAuth: Boolean = true): SecretKey {
    val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    (ks.getKey(alias, null) as? SecretKey)?.let {
      Log.d(TAG, "Reusing existing key for alias=$alias")
      return it
    }

    val baseBuilder = KeyGenParameterSpec.Builder(
      alias,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)

    if (requireAuth) {
      Log.d(TAG, "Configuring key to require authentication")

      baseBuilder.setUserAuthenticationRequired(true)

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        // API 30+
        baseBuilder.setUserAuthenticationParameters(
          0, // require auth every use
          KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
        )
      } else {
        // API 23–29 fallback
        @Suppress("DEPRECATION")
        baseBuilder.setUserAuthenticationValidityDurationSeconds(-1)
      }
    }

    val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)

    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        baseBuilder.setIsStrongBoxBacked(true)
      }
      Log.d(TAG, "Generating key with StrongBox if available (alias=$alias)")
      keyGen.init(baseBuilder.build())
      keyGen.generateKey()
    } catch (e: Exception) {
      // StrongBoxUnavailableException (API 28+) is a subclass of Exception
      Log.w(TAG, "StrongBox unavailable or other keygen error, retrying without StrongBox", e)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        baseBuilder.setIsStrongBoxBacked(false)
      }
      keyGen.init(baseBuilder.build())
      keyGen.generateKey()
    }
  }

  fun deleteKey(alias: String) {
    try {
      val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      ks.deleteEntry(alias)
      Log.d(TAG, "Deleted key for alias=$alias")
    } catch (e: Exception) {
      Log.e(TAG, "Failed to delete key for alias=$alias", e)
    }
  }
}
