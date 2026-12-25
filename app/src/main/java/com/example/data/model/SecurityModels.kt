package com.example.data.model

import com.example.data.network.SecurityEndpoints

enum class ThemePreference(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark"),
}

enum class DeviceStatus(val displayLabel: String) {
  UNREGISTERED("Unregistered"),
  PENDING_APPROVAL("Pending Approval"),
  APPROVED("Approved"),
  ACTIVATION_REQUIRED("Activation Required"),
  ACTIVE("Activated"),
  REJECTED("Rejected"),
  EXPIRED("Expired"),
  REVOKED("Revoked"),
}

enum class ConnectionState(val displayLabel: String) {
  ONLINE("Online"),
  SYNCING("Syncing"),
  OFFLINE("Offline"),
}

enum class SecurityError(val userMessage: String, val code: String) {
  INVALID_ACTIVATION_KEY("Invalid Activation Key", "ERR_INVALID_ACTIVATION_KEY"),
  EXPIRED_ACTIVATION_KEY("Expired Activation Key", "ERR_EXPIRED_ACTIVATION_KEY"),
  ACTIVATION_KEY_ALREADY_USED("Activation Key Already Used", "ERR_ACTIVATION_KEY_ALREADY_USED"),
  DEVICE_REGISTRATION_FAILED("Device Registration Failed", "ERR_DEVICE_REGISTRATION_FAILED"),
  REGISTRATION_CONFLICT("Registration Conflict", "ERR_REGISTRATION_CONFLICT"),
  DEVICE_PENDING_APPROVAL("Device Pending Approval", "ERR_DEVICE_PENDING_APPROVAL"),
  DEVICE_REJECTED("Device Approval Rejected", "ERR_DEVICE_REJECTED"),
  DEVICE_ACTIVATION_FAILED("Device Activation Failed", "ERR_DEVICE_ACTIVATION_FAILED"),
  DEVICE_REVOKED("Device Revoked", "ERR_DEVICE_REVOKED"),
  ENDPOINT_NOT_FOUND("API Endpoint Not Found", "ERR_ENDPOINT_NOT_FOUND"),
  RATE_LIMITED("Too Many Requests", "ERR_RATE_LIMITED"),
  SERVER_ERROR("Backend Server Error", "ERR_SERVER_ERROR"),
  BACKEND_CONNECTION_FAILED("Backend Connection Failed", "ERR_BACKEND_CONNECTION_FAILED"),
  SECURITY_KEY_EXPIRED("Security Key Expired", "ERR_SECURITY_KEY_EXPIRED"),
  SECURITY_KEY_ALREADY_USED("Security Key Already Used", "ERR_SECURITY_KEY_ALREADY_USED"),
  BIOMETRIC_AUTH_FAILED("Biometric Authentication Failed", "ERR_BIOMETRIC_AUTH_FAILED"),
  SESSION_EXPIRED("Session Expired", "ERR_SESSION_EXPIRED"),
  INVALID_SESSION("Invalid Session", "ERR_INVALID_SESSION"),
  UNAUTHORIZED_REQUEST("Authentication Required", "ERR_UNAUTHORIZED_REQUEST"),
  INVALID_ENDPOINT_URL("Backend Connection Failed", "ERR_INVALID_HTTPS_URL"),
  INVALID_BROWSER_CHALLENGE("Invalid Authentication Request", "ERR_INVALID_CHALLENGE"),
  CHALLENGE_EXPIRED("Authentication Request Expired", "ERR_CHALLENGE_EXPIRED"),
  CHALLENGE_ALREADY_USED("Replay Attack Blocked", "ERR_CHALLENGE_REPLAYED"),
}

enum class ChallengeSource(val displayLabel: String) {
  APP_LINK("App Link"),
  QR_CODE("QR Challenge"),
  BACKEND_POLL("Admin Panel"),
  MANUAL_ENTRY("Pasted Token"),
}

data class BrowserAuthChallenge(
  val challengeId: String,
  val nonce: String,
  val origin: String,
  val browserLabel: String,
  val issuedAtEpochMs: Long,
  val expiresAtEpochMs: Long,
  val source: ChallengeSource,
) {
  fun remainingSeconds(nowEpochMs: Long): Long =
    ((expiresAtEpochMs - nowEpochMs) / 1000L).coerceAtLeast(0L)

  fun isExpired(nowEpochMs: Long): Boolean = nowEpochMs >= expiresAtEpochMs

  fun canonicalPayload(deviceId: String, signedAtEpochMs: Long): String =
    "BROWSER_AUTH|$deviceId|$challengeId|$nonce|$origin|$signedAtEpochMs"
}

data class BrowserAuthApproval(
  val challengeId: String,
  val browserLabel: String,
  val origin: String,
  val sessionId: String?,
  val approvedAtEpochMs: Long,
)

data class SecurityKeyRecord(
  val keyId: String,
  val keyValue: String,
  val keyHashSha256: String,
  val issuedAtEpochMs: Long,
  val expiresAtEpochMs: Long,
  val ttlSeconds: Long,
  val consumed: Boolean = false,
) {
  fun remainingSeconds(nowEpochMs: Long): Long =
    ((expiresAtEpochMs - nowEpochMs) / 1000L).coerceAtLeast(0L)

  fun isExpired(nowEpochMs: Long): Boolean = nowEpochMs >= expiresAtEpochMs

  fun progressFraction(nowEpochMs: Long): Float {
    val totalMs = (ttlSeconds * 1000L).coerceAtLeast(1L)
    return ((expiresAtEpochMs - nowEpochMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
  }
}

data class DeviceIdentity(
  val deviceId: String,
  val deviceName: String,
  val publicKeyBase64: String,
  val publicKeyFingerprint: String,
  val algorithm: String,
  val keystoreBacking: String,
  val registeredAtEpochMs: Long,
  val androidVersion: String,
  val apiLevel: Int,
  val status: DeviceStatus,
  val sessionExpiresAtEpochMs: Long?,
  val lastVerifiedAtEpochMs: Long?,
  val lastSyncAtEpochMs: Long?,
  val adminRootCheckRequired: Boolean = false,
  val activationHandshakeCompleted: Boolean = false,
  val pendingActivationChallengeId: String? = null,
  val pendingActivationChallenge: String? = null,
  val pendingActivationChallengeExpiresAtEpochMs: Long? = null,
)

data class RootCheckResult(
  val isRooted: Boolean,
  val indicators: List<String>,
  val checkedAtEpochMs: Long,
)

data class AppSettings(
  val themePreference: ThemePreference = ThemePreference.LIGHT,
  val biometricEnabled: Boolean = false,
  val requireBiometricToReveal: Boolean = true,
  val screenCaptureProtection: Boolean = false,
  val autoClearClipboard: Boolean = true,
  val rootDetectionEnabled: Boolean = true,
  val apiBaseUrl: String = DEFAULT_API_BASE_URL,
) {
  companion object {
    const val DEFAULT_API_BASE_URL = SecurityEndpoints.DEFAULT_API_BASE_URL
    const val ADMIN_PANEL_URL = SecurityEndpoints.ADMIN_PANEL_URL
    const val KEY_VALIDITY_SECONDS = 300L
    const val CLIPBOARD_CLEAR_DELAY_MS = 30_000L
  }
}

data class SecurityUiState(
  val isInitialized: Boolean = false,
  val isLoading: Boolean = false,
  val loadingMessage: String? = null,
  val deviceIdentity: DeviceIdentity? = null,
  val currentKey: SecurityKeyRecord? = null,
  val isKeyRevealed: Boolean = false,
  val keyRemainingSeconds: Long = 0L,
  val keyProgressFraction: Float = 0f,
  val isKeyExpired: Boolean = false,
  val connectionState: ConnectionState = ConnectionState.OFFLINE,
  val lastLatencyMs: Long? = null,
  val lastError: SecurityError? = null,
  val lastErrorDetail: String? = null,
  val statusMessage: String? = null,
  val biometricAvailable: Boolean = false,
  val biometricStatusLabel: String = "Checking...",
  val biometricVerifiedThisSession: Boolean = false,
  val rootCheckResult: RootCheckResult? = null,
  val settings: AppSettings = AppSettings(),
  val usedKeyCount: Int = 0,
  val lastCopiedAtEpochMs: Long? = null,
  val pendingBrowserChallenge: BrowserAuthChallenge? = null,
  val browserChallengeRemainingSeconds: Long = 0L,
  val lastBrowserApproval: BrowserAuthApproval? = null,
  val isApprovingBrowserAuth: Boolean = false,
  val nowEpochMs: Long = System.currentTimeMillis(),
)

sealed class SecurityResult<out T> {
  data class Success<T>(val data: T, val latencyMs: Long? = null) : SecurityResult<T>()
  data class Failure(val error: SecurityError, val detail: String? = null) : SecurityResult<Nothing>()
}
