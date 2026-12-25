package com.example.data.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.DeviceIdentity
import com.example.data.model.DeviceStatus
import com.example.data.model.SecurityKeyRecord
import com.example.data.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.settingsDataStore by preferencesDataStore(name = "ronova_security_settings")

interface SecureStorage {
  fun observeSettings(): Flow<AppSettings>
  suspend fun updateSettings(transform: (AppSettings) -> AppSettings)
  suspend fun getSettings(): AppSettings
  fun saveDeviceIdentity(identity: DeviceIdentity)
  fun loadDeviceIdentity(): DeviceIdentity?
  fun saveSessionToken(token: String?)
  fun loadSessionToken(): String?
  fun saveCurrentKey(record: SecurityKeyRecord?)
  fun loadCurrentKey(): SecurityKeyRecord?
  fun markKeyHashUsed(hashSha256: String)
  fun isKeyHashUsed(hashSha256: String): Boolean
  fun getUsedKeyCount(): Int
  fun markChallengeNonceUsed(nonceKey: String)
  fun isChallengeNonceUsed(nonceKey: String): Boolean
  fun clearDeviceVault()
}

class AndroidSecureStorage(
  private val context: Context,
  private val keystoreManager: KeystoreManager,
) : SecureStorage {

  companion object {
    private const val PREFS_NAME = "ronova_encrypted_vault_v1"
    private const val KEY_DEVICE_IDENTITY = "enc_device_identity"
    private const val KEY_SESSION_TOKEN = "enc_session_token"
    private const val KEY_CURRENT_SECURITY_KEY = "enc_current_security_key"
    private const val KEY_USED_HASHES = "enc_used_key_hashes"
    private const val KEY_USED_CHALLENGE_NONCES = "enc_used_challenge_nonces"
    private const val MAX_TRACKED_HASHES = 250

    private val PREF_THEME = stringPreferencesKey("theme_preference")
    private val PREF_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
    private val PREF_REQUIRE_BIOMETRIC_REVEAL = booleanPreferencesKey("require_biometric_reveal")
    private val PREF_SCREEN_CAPTURE_PROTECTION = booleanPreferencesKey("screen_capture_protection")
    private val PREF_AUTO_CLEAR_CLIPBOARD = booleanPreferencesKey("auto_clear_clipboard")
    private val PREF_ROOT_DETECTION = booleanPreferencesKey("root_detection_enabled")
    private val PREF_API_BASE_URL = stringPreferencesKey("api_base_url")
  }

  private val prefs by lazy {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  }

  override fun observeSettings(): Flow<AppSettings> = context.settingsDataStore.data.map { p ->
    AppSettings(
      themePreference = p[PREF_THEME]?.let { name ->
        runCatching { ThemePreference.valueOf(name) }.getOrNull()
      } ?: ThemePreference.LIGHT,
      biometricEnabled = p[PREF_BIOMETRIC_ENABLED] ?: false,
      requireBiometricToReveal = p[PREF_REQUIRE_BIOMETRIC_REVEAL] ?: true,
      screenCaptureProtection = p[PREF_SCREEN_CAPTURE_PROTECTION] ?: false,
      autoClearClipboard = p[PREF_AUTO_CLEAR_CLIPBOARD] ?: true,
      rootDetectionEnabled = p[PREF_ROOT_DETECTION] ?: true,
      apiBaseUrl = p[PREF_API_BASE_URL] ?: AppSettings.DEFAULT_API_BASE_URL,
    )
  }

  override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
    val updated = transform(getSettings())
    context.settingsDataStore.edit { p ->
      p[PREF_THEME] = updated.themePreference.name
      p[PREF_BIOMETRIC_ENABLED] = updated.biometricEnabled
      p[PREF_REQUIRE_BIOMETRIC_REVEAL] = updated.requireBiometricToReveal
      p[PREF_SCREEN_CAPTURE_PROTECTION] = updated.screenCaptureProtection
      p[PREF_AUTO_CLEAR_CLIPBOARD] = updated.autoClearClipboard
      p[PREF_ROOT_DETECTION] = updated.rootDetectionEnabled
      p[PREF_API_BASE_URL] = updated.apiBaseUrl
    }
  }

  override suspend fun getSettings(): AppSettings = observeSettings().first()

  override fun saveDeviceIdentity(identity: DeviceIdentity) {
    val json = JSONObject().apply {
      put("deviceId", identity.deviceId)
      put("deviceName", identity.deviceName)
      put("publicKeyBase64", identity.publicKeyBase64)
      put("publicKeyFingerprint", identity.publicKeyFingerprint)
      put("algorithm", identity.algorithm)
      put("keystoreBacking", identity.keystoreBacking)
      put("registeredAtEpochMs", identity.registeredAtEpochMs)
      put("androidVersion", identity.androidVersion)
      put("apiLevel", identity.apiLevel)
      put("status", identity.status.name)
      put("sessionExpiresAtEpochMs", identity.sessionExpiresAtEpochMs ?: JSONObject.NULL)
      put("lastVerifiedAtEpochMs", identity.lastVerifiedAtEpochMs ?: JSONObject.NULL)
      put("lastSyncAtEpochMs", identity.lastSyncAtEpochMs ?: JSONObject.NULL)
      put("adminRootCheckRequired", identity.adminRootCheckRequired)
      put("activationHandshakeCompleted", identity.activationHandshakeCompleted)
      put("pendingActivationChallengeId", identity.pendingActivationChallengeId ?: JSONObject.NULL)
      put("pendingActivationChallenge", identity.pendingActivationChallenge ?: JSONObject.NULL)
      put("pendingActivationChallengeExpiresAtEpochMs", identity.pendingActivationChallengeExpiresAtEpochMs ?: JSONObject.NULL)
    }
    writeEncrypted(KEY_DEVICE_IDENTITY, json.toString())
  }

  override fun loadDeviceIdentity(): DeviceIdentity? {
    val raw = readEncrypted(KEY_DEVICE_IDENTITY) ?: return null
    return runCatching {
      val json = JSONObject(raw)
      val status = runCatching { DeviceStatus.valueOf(json.getString("status")) }
        .getOrDefault(DeviceStatus.PENDING_APPROVAL)
      DeviceIdentity(
        deviceId = json.getString("deviceId"),
        deviceName = json.getString("deviceName"),
        publicKeyBase64 = json.getString("publicKeyBase64"),
        publicKeyFingerprint = json.getString("publicKeyFingerprint"),
        algorithm = json.getString("algorithm"),
        keystoreBacking = json.getString("keystoreBacking"),
        registeredAtEpochMs = json.getLong("registeredAtEpochMs"),
        androidVersion = json.getString("androidVersion"),
        apiLevel = json.getInt("apiLevel"),
        status = status,
        sessionExpiresAtEpochMs = json.optLong("sessionExpiresAtEpochMs").takeIf { !json.isNull("sessionExpiresAtEpochMs") && it > 0L },
        lastVerifiedAtEpochMs = json.optLong("lastVerifiedAtEpochMs").takeIf { !json.isNull("lastVerifiedAtEpochMs") && it > 0L },
        lastSyncAtEpochMs = json.optLong("lastSyncAtEpochMs").takeIf { !json.isNull("lastSyncAtEpochMs") && it > 0L },
        adminRootCheckRequired = json.optBoolean("adminRootCheckRequired", false),
        activationHandshakeCompleted = json.optBoolean(
          "activationHandshakeCompleted",
          status == DeviceStatus.ACTIVE,
        ),
        pendingActivationChallengeId = json.optString("pendingActivationChallengeId")
          .takeIf { !json.isNull("pendingActivationChallengeId") && it.isNotBlank() },
        pendingActivationChallenge = json.optString("pendingActivationChallenge")
          .takeIf { !json.isNull("pendingActivationChallenge") && it.isNotBlank() },
        pendingActivationChallengeExpiresAtEpochMs = json.optLong("pendingActivationChallengeExpiresAtEpochMs")
          .takeIf { !json.isNull("pendingActivationChallengeExpiresAtEpochMs") && it > 0L },
      )
    }.getOrNull()
  }

  override fun saveSessionToken(token: String?) {
    if (token.isNullOrBlank()) {
      prefs.edit().remove(KEY_SESSION_TOKEN).apply()
    } else {
      writeEncrypted(KEY_SESSION_TOKEN, token)
    }
  }

  override fun loadSessionToken(): String? = readEncrypted(KEY_SESSION_TOKEN)

  override fun saveCurrentKey(record: SecurityKeyRecord?) {
    if (record == null) {
      prefs.edit().remove(KEY_CURRENT_SECURITY_KEY).apply()
      return
    }
    val json = JSONObject().apply {
      put("keyId", record.keyId)
      put("keyValue", record.keyValue)
      put("keyHashSha256", record.keyHashSha256)
      put("issuedAtEpochMs", record.issuedAtEpochMs)
      put("expiresAtEpochMs", record.expiresAtEpochMs)
      put("ttlSeconds", record.ttlSeconds)
      put("consumed", record.consumed)
    }
    writeEncrypted(KEY_CURRENT_SECURITY_KEY, json.toString())
  }

  override fun loadCurrentKey(): SecurityKeyRecord? {
    val raw = readEncrypted(KEY_CURRENT_SECURITY_KEY) ?: return null
    return runCatching {
      val json = JSONObject(raw)
      SecurityKeyRecord(
        keyId = json.getString("keyId"),
        keyValue = json.getString("keyValue"),
        keyHashSha256 = json.getString("keyHashSha256"),
        issuedAtEpochMs = json.getLong("issuedAtEpochMs"),
        expiresAtEpochMs = json.getLong("expiresAtEpochMs"),
        ttlSeconds = json.optLong("ttlSeconds", AppSettings.KEY_VALIDITY_SECONDS),
        consumed = json.optBoolean("consumed", false),
      )
    }.getOrNull()
  }

  override fun markKeyHashUsed(hashSha256: String) {
    val existing = loadUsedHashes().toMutableList()
    if (!existing.contains(hashSha256)) {
      existing.add(hashSha256)
      val trimmed = existing.takeLast(MAX_TRACKED_HASHES)
      val array = JSONArray()
      trimmed.forEach { array.put(it) }
      writeEncrypted(KEY_USED_HASHES, array.toString())
    }
  }

  override fun isKeyHashUsed(hashSha256: String): Boolean = loadUsedHashes().contains(hashSha256)

  override fun getUsedKeyCount(): Int = loadUsedHashes().size

  override fun markChallengeNonceUsed(nonceKey: String) {
    val existing = loadStringList(KEY_USED_CHALLENGE_NONCES).toMutableList()
    if (!existing.contains(nonceKey)) {
      existing.add(nonceKey)
      val trimmed = existing.takeLast(MAX_TRACKED_HASHES)
      val array = JSONArray()
      trimmed.forEach { array.put(it) }
      writeEncrypted(KEY_USED_CHALLENGE_NONCES, array.toString())
    }
  }

  override fun isChallengeNonceUsed(nonceKey: String): Boolean =
    loadStringList(KEY_USED_CHALLENGE_NONCES).contains(nonceKey)

  override fun clearDeviceVault() {
    prefs.edit().clear().apply()
  }

  private fun loadUsedHashes(): List<String> = loadStringList(KEY_USED_HASHES)

  private fun loadStringList(storageKey: String): List<String> {
    val raw = readEncrypted(storageKey) ?: return emptyList()
    return runCatching {
      val array = JSONArray(raw)
      List(array.length()) { i -> array.getString(i) }
    }.getOrDefault(emptyList())
  }

  private fun writeEncrypted(key: String, plaintext: String) {
    val ciphertext = keystoreManager.encryptString(plaintext)
    prefs.edit().putString(key, ciphertext).apply()
  }

  private fun readEncrypted(key: String): String? {
    val encoded = prefs.getString(key, null) ?: return null
    return keystoreManager.decryptString(encoded)
  }
}
