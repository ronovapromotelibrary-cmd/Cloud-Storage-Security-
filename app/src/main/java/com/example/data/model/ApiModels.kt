package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DeviceRegisterRequest(
  @Json(name = "activation_key") val activationKey: String,
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "device_name") val deviceName: String,
  @Json(name = "public_key") val publicKeyBase64: String,
  @Json(name = "public_key_fingerprint") val publicKeyFingerprint: String,
  @Json(name = "key_algorithm") val keyAlgorithm: String,
  @Json(name = "keystore_backing") val keystoreBacking: String,
  @Json(name = "os_version") val osVersion: String,
  @Json(name = "api_level") val apiLevel: Int,
  @Json(name = "app_version") val appVersion: String,
  @Json(name = "root_detected") val rootDetected: Boolean,
)

@JsonClass(generateAdapter = true)
data class DeviceRegisterResponse(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "status") val status: String,
  @Json(name = "session_token") val sessionToken: String? = null,
  @Json(name = "session_expires_at") val sessionExpiresAtEpochMs: Long? = null,
  @Json(name = "challenge") val challenge: String? = null,
  @Json(name = "challenge_id") val challengeId: String? = null,
  @Json(name = "challenge_expires_at") val challengeExpiresAtEpochMs: Long? = null,
  @Json(name = "message") val message: String? = null,
  @Json(name = "require_root_check") val requireRootCheck: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class DeviceStatusRequest(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "deviceId") val deviceIdCamel: String = deviceId,
)

@JsonClass(generateAdapter = true)
data class ActivationChallengeRequest(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "deviceId") val deviceIdCamel: String = deviceId,
  @Json(name = "public_key_fingerprint") val publicKeyFingerprint: String? = null,
  @Json(name = "keyFingerprint") val keyFingerprint: String? = publicKeyFingerprint,
)

@JsonClass(generateAdapter = true)
data class ActivationChallengeResponse(
  @Json(name = "challenge_id") val challengeId: String? = null,
  @Json(name = "challenge") val challenge: String? = null,
  @Json(name = "device_id") val deviceId: String? = null,
  @Json(name = "issued_at") val issuedAtEpochMs: Long? = null,
  @Json(name = "expires_at") val expiresAtEpochMs: Long? = null,
  @Json(name = "canonical_payload") val canonicalPayload: String? = null,
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class DeviceActivateRequest(
  @Json(name = "deviceId") val deviceId: String,
  @Json(name = "device_id") val deviceIdSnake: String = deviceId,
  @Json(name = "challengeId") val challengeId: String,
  @Json(name = "challenge_id") val challengeIdSnake: String = challengeId,
  @Json(name = "challenge") val challenge: String,
  @Json(name = "challenge_nonce") val challengeNonce: String = challenge,
  @Json(name = "timestamp") val timestampEpochMs: Long,
  @Json(name = "signature") val signature: String,
  @Json(name = "challenge_signature") val challengeSignature: String = signature,
  @Json(name = "keyFingerprint") val keyFingerprint: String,
  @Json(name = "public_key_fingerprint") val publicKeyFingerprint: String = keyFingerprint,
  @Json(name = "public_key") val publicKeyBase64: String? = null,
  @Json(name = "signatureAlg") val signatureAlgCamel: String = "SHA256withECDSA",
  @Json(name = "signature_alg") val signatureAlg: String = "SHA256withECDSA",
  @Json(name = "biometric_enabled") val biometricEnabled: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class DeviceActivateResponse(
  @Json(name = "status") val status: String,
  @Json(name = "device_id") val deviceId: String? = null,
  @Json(name = "public_key_fingerprint") val publicKeyFingerprint: String? = null,
  @Json(name = "activated") val activated: Boolean? = null,
  @Json(name = "success") val success: Boolean? = null,
  @Json(name = "session_token") val sessionToken: String? = null,
  @Json(name = "session_expires_at") val sessionExpiresAtEpochMs: Long? = null,
  @Json(name = "verified_at") val verifiedAtEpochMs: Long? = null,
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class DeviceStatusResponse(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "status") val status: String,
  @Json(name = "last_verified_at") val lastVerifiedAtEpochMs: Long? = null,
  @Json(name = "approved_at") val approvedAtEpochMs: Long? = null,
  @Json(name = "session_expires_at") val sessionExpiresAtEpochMs: Long? = null,
  @Json(name = "server_time") val serverTimeEpochMs: Long? = null,
  @Json(name = "key_ttl_seconds") val keyTtlSeconds: Long? = null,
  @Json(name = "require_root_check") val requireRootCheck: Boolean = false,
  @Json(name = "revoked_reason") val revokedReason: String? = null,
  @Json(name = "rejected_reason") val rejectedReason: String? = null,
  @Json(name = "challenge_id") val challengeId: String? = null,
  @Json(name = "challenge") val challenge: String? = null,
  @Json(name = "challenge_expires_at") val challengeExpiresAtEpochMs: Long? = null,
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class SecurityKeyIssueRequest(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "nonce") val nonce: String,
  @Json(name = "timestamp") val timestampEpochMs: Long,
  @Json(name = "biometric_verified") val biometricVerified: Boolean,
  @Json(name = "root_detected") val rootDetected: Boolean,
)

@JsonClass(generateAdapter = true)
data class SecurityKeyRenewRequest(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "previous_key_id") val previousKeyId: String?,
  @Json(name = "previous_key_hash") val previousKeyHash: String?,
  @Json(name = "nonce") val nonce: String,
  @Json(name = "timestamp") val timestampEpochMs: Long,
  @Json(name = "biometric_verified") val biometricVerified: Boolean,
)

@JsonClass(generateAdapter = true)
data class SecurityKeyResponse(
  @Json(name = "key_id") val keyId: String,
  @Json(name = "security_key") val securityKey: String,
  @Json(name = "key_hash_sha256") val keyHashSha256: String,
  @Json(name = "issued_at") val issuedAtEpochMs: Long,
  @Json(name = "expires_at") val expiresAtEpochMs: Long,
  @Json(name = "ttl_seconds") val ttlSeconds: Long = AppSettings.KEY_VALIDITY_SECONDS,
  @Json(name = "one_time_use") val oneTimeUse: Boolean = true,
  @Json(name = "already_used") val alreadyUsed: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class DeviceAuthenticateRequest(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "nonce") val nonce: String,
  @Json(name = "timestamp") val timestampEpochMs: Long,
  @Json(name = "biometric_verified") val biometricVerified: Boolean,
  @Json(name = "root_detected") val rootDetected: Boolean,
)

@JsonClass(generateAdapter = true)
data class DeviceAuthenticateResponse(
  @Json(name = "authenticated") val authenticated: Boolean,
  @Json(name = "status") val status: String,
  @Json(name = "verified_at") val verifiedAtEpochMs: Long? = null,
  @Json(name = "session_token") val sessionToken: String? = null,
  @Json(name = "session_expires_at") val sessionExpiresAtEpochMs: Long? = null,
)

@JsonClass(generateAdapter = true)
data class DeviceRevocationResponse(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "revoked") val revoked: Boolean,
  @Json(name = "reason") val reason: String? = null,
  @Json(name = "checked_at") val checkedAtEpochMs: Long? = null,
)

@JsonClass(generateAdapter = true)
data class DeviceRenewRequest(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "public_key_fingerprint") val publicKeyFingerprint: String,
  @Json(name = "timestamp") val timestampEpochMs: Long,
)

@JsonClass(generateAdapter = true)
data class DeviceUnregisterRequest(
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "timestamp") val timestampEpochMs: Long,
  @Json(name = "reason") val reason: String = "user_requested",
)

@JsonClass(generateAdapter = true)
data class GenericStatusResponse(
  @Json(name = "success") val success: Boolean,
  @Json(name = "status") val status: String? = null,
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class ApiErrorResponse(
  @Json(name = "error") val error: String? = null,
  @Json(name = "code") val code: String? = null,
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class BrowserAuthVerifyRequest(
  @Json(name = "challenge_id") val challengeId: String,
  @Json(name = "nonce") val nonce: String,
  @Json(name = "device_id") val deviceId: String,
  @Json(name = "origin") val origin: String,
  @Json(name = "timestamp") val timestampEpochMs: Long,
  @Json(name = "signature") val signature: String,
  @Json(name = "signature_alg") val signatureAlg: String = "SHA256withECDSA",
  @Json(name = "biometric_verified") val biometricVerified: Boolean,
)

@JsonClass(generateAdapter = true)
data class BrowserAuthVerifyResponse(
  @Json(name = "approved") val approved: Boolean,
  @Json(name = "session_id") val sessionId: String? = null,
  @Json(name = "browser_label") val browserLabel: String? = null,
  @Json(name = "verified_at") val verifiedAtEpochMs: Long? = null,
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class PendingBrowserChallengeResponse(
  @Json(name = "has_pending") val hasPending: Boolean = false,
  @Json(name = "challenge_id") val challengeId: String? = null,
  @Json(name = "nonce") val nonce: String? = null,
  @Json(name = "origin") val origin: String? = null,
  @Json(name = "browser_label") val browserLabel: String? = null,
  @Json(name = "issued_at") val issuedAtEpochMs: Long? = null,
  @Json(name = "expires_at") val expiresAtEpochMs: Long? = null,
)
