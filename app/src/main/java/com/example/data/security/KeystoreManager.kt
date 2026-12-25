package com.example.data.security

import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface KeyIdentityProvider {
  fun ensureIdentityExists(): KeyIdentityInfo
  fun getIdentityInfo(): KeyIdentityInfo?
  fun signData(payload: ByteArray): ByteArray
  fun signCanonicalString(canonical: String): String
  fun deleteIdentity()
}

data class KeyIdentityInfo(
  val deviceId: String,
  val publicKeyBase64: String,
  val publicKeyFingerprint: String,
  val algorithm: String,
  val keystoreBacking: String,
)

class KeystoreManager(
  private val hasStrongBox: Boolean = false,
) : KeyIdentityProvider {

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val IDENTITY_KEY_ALIAS = "ronova_device_identity_v1"
    private const val STORAGE_KEY_ALIAS = "ronova_storage_master_v1"
    private const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
    private const val AES_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    fun detectStrongBox(packageManager: PackageManager): Boolean {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
      } else {
        false
      }
    }
  }

  private val keyStore: KeyStore
    get() = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

  override fun ensureIdentityExists(): KeyIdentityInfo {
    val existing = getIdentityInfo()
    if (existing != null) return existing

    val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
    val baseSpec = KeyGenParameterSpec.Builder(
      IDENTITY_KEY_ALIAS,
      KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
    )
      .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
      .setDigests(KeyProperties.DIGEST_SHA256)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasStrongBox) {
      try {
        baseSpec.setIsStrongBoxBacked(true)
        generator.initialize(baseSpec.build())
        generator.generateKeyPair()
      } catch (_: StrongBoxUnavailableException) {
        val fallbackSpec = KeyGenParameterSpec.Builder(
          IDENTITY_KEY_ALIAS,
          KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
        )
          .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
          .setDigests(KeyProperties.DIGEST_SHA256)
          .build()
        generator.initialize(fallbackSpec)
        generator.generateKeyPair()
      }
    } else {
      generator.initialize(baseSpec.build())
      generator.generateKeyPair()
    }

    return requireNotNull(getIdentityInfo()) { "Failed to read newly generated Keystore identity" }
  }

  override fun getIdentityInfo(): KeyIdentityInfo? {
    val store = keyStore
    if (!store.containsAlias(IDENTITY_KEY_ALIAS)) return null
    val cert = store.getCertificate(IDENTITY_KEY_ALIAS) ?: return null
    val publicKeyBytes = cert.publicKey.encoded
    val publicKeyBase64 = CryptoUtils.encodeBase64(publicKeyBytes)
    val fingerprint = CryptoUtils.sha256Hex(publicKeyBytes)
    val deviceId = "RNV-DEV-${fingerprint.take(12).uppercase()}"
    val backing = resolveBackingDescription(store.getKey(IDENTITY_KEY_ALIAS, null) as? PrivateKey)

    return KeyIdentityInfo(
      deviceId = deviceId,
      publicKeyBase64 = publicKeyBase64,
      publicKeyFingerprint = fingerprint,
      algorithm = "EC P-256 / SHA256withECDSA",
      keystoreBacking = backing,
    )
  }

  override fun signData(payload: ByteArray): ByteArray {
    val store = keyStore
    val privateKey = store.getKey(IDENTITY_KEY_ALIAS, null) as? PrivateKey
      ?: throw IllegalStateException("Device identity key is unavailable")
    val signature = Signature.getInstance(SIGNATURE_ALGORITHM)
    signature.initSign(privateKey)
    signature.update(payload)
    return signature.sign()
  }

  override fun signCanonicalString(canonical: String): String {
    val sigBytes = signData(canonical.toByteArray(Charsets.UTF_8))
    return CryptoUtils.encodeBase64(sigBytes)
  }

  override fun deleteIdentity() {
    val store = keyStore
    if (store.containsAlias(IDENTITY_KEY_ALIAS)) {
      store.deleteEntry(IDENTITY_KEY_ALIAS)
    }
    if (store.containsAlias(STORAGE_KEY_ALIAS)) {
      store.deleteEntry(STORAGE_KEY_ALIAS)
    }
  }

  fun createBiometricCipher(): Cipher {
    val key = getOrCreateStorageKey()
    return Cipher.getInstance(AES_TRANSFORMATION).apply {
      init(Cipher.ENCRYPT_MODE, key)
    }
  }

  fun encryptString(plaintext: String): String {
    val cipher = Cipher.getInstance(AES_TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateStorageKey())
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
    val combined = ByteArray(iv.size + ciphertext.size)
    System.arraycopy(iv, 0, combined, 0, iv.size)
    System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
    return CryptoUtils.encodeBase64(combined)
  }

  fun decryptString(encoded: String): String? {
    return try {
      val combined = CryptoUtils.decodeBase64(encoded)
      if (combined.size <= GCM_IV_BYTES) return null
      val iv = combined.copyOfRange(0, GCM_IV_BYTES)
      val ciphertext = combined.copyOfRange(GCM_IV_BYTES, combined.size)
      val cipher = Cipher.getInstance(AES_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateStorageKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
      String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    } catch (_: Exception) {
      null
    }
  }

  fun generateNonce(): String = UUID.randomUUID().toString()

  private fun getOrCreateStorageKey(): SecretKey {
    val store = keyStore
    if (store.containsAlias(STORAGE_KEY_ALIAS)) {
      return store.getKey(STORAGE_KEY_ALIAS, null) as SecretKey
    }
    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      STORAGE_KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .setRandomizedEncryptionRequired(true)
      .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun resolveBackingDescription(privateKey: PrivateKey?): String {
    if (privateKey == null) return "Unavailable"
    return try {
      val factory = KeyFactory.getInstance(privateKey.algorithm, ANDROID_KEYSTORE)
      val keyInfo = factory.getKeySpec(privateKey, KeyInfo::class.java)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        when (keyInfo.securityLevel) {
          KeyProperties.SECURITY_LEVEL_STRONGBOX -> "StrongBox Hardware"
          KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "TEE Hardware-Backed"
          KeyProperties.SECURITY_LEVEL_SOFTWARE -> "Software Keystore"
          else -> "Hardware Keystore"
        }
      } else {
        @Suppress("DEPRECATION")
        if (keyInfo.isInsideSecureHardware) "TEE Hardware-Backed" else "Software Keystore"
      }
    } catch (_: Exception) {
      "Android Keystore"
    }
  }
}
