package com.example.data.network

import com.example.data.model.ActivationChallengeResponse
import com.example.data.model.ApiErrorResponse
import com.example.data.model.AppSettings
import com.example.data.model.BrowserAuthVerifyResponse
import com.example.data.model.DeviceActivateResponse
import com.example.data.model.DeviceAuthenticateResponse
import com.example.data.model.DeviceRegisterResponse
import com.example.data.model.DeviceRevocationResponse
import com.example.data.model.DeviceStatusResponse
import com.example.data.model.GenericStatusResponse
import com.example.data.model.PendingBrowserChallengeResponse
import com.example.data.model.SecurityKeyResponse
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Tolerant response adapters that accept snake_case, camelCase, common aliases,
 * wrapped envelopes (data/device/result/key/challenge/payload), integer booleans,
 * and epoch-ms / epoch-s / ISO-8601 timestamps without weakening request security.
 */
object FlexibleResponseAdapters {

  private val ENVELOPE_KEYS = listOf("data", "device", "result", "key", "challenge", "payload")
  private val ISO_PATTERNS = listOf(
    "yyyy-MM-dd'T'HH:mm:ss.SSSX",
    "yyyy-MM-dd'T'HH:mm:ssX",
    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
    "yyyy-MM-dd'T'HH:mm:ss'Z'",
    "yyyy-MM-dd'T'HH:mm:ss",
    "yyyy-MM-dd HH:mm:ss",
  )

  fun registerAll(builder: Moshi.Builder): Moshi.Builder {
    return builder
      .add(DeviceRegisterResponse::class.java, mapAdapter { map ->
        DeviceRegisterResponse(
          deviceId = map.string("device_id", "deviceId", "id").orEmpty(),
          status = map.string("status", "device_status", "deviceStatus", "state") ?: "",
          sessionToken = map.string("session_token", "sessionToken", "token", "access_token", "accessToken"),
          sessionExpiresAtEpochMs = map.epochMillis(
            "session_expires_at", "sessionExpiresAt", "expires_at", "expiresAt", "expiry",
          ),
          challenge = map.string("challenge", "nonce"),
          challengeId = map.string("challenge_id", "challengeId"),
          challengeExpiresAtEpochMs = map.epochMillis(
            "challenge_expires_at", "challengeExpiresAt", "challenge_expiry", "challengeExpiry",
          ),
          message = map.string("message", "msg", "detail"),
          requireRootCheck = map.bool("require_root_check", "requireRootCheck", "root_check_required") ?: false,
        )
      })
      .add(DeviceActivateResponse::class.java, mapAdapter { map ->
        DeviceActivateResponse(
          status = map.string("status", "device_status", "deviceStatus", "state") ?: "",
          deviceId = map.string("device_id", "deviceId", "id"),
          publicKeyFingerprint = map.string("public_key_fingerprint", "publicKeyFingerprint", "key_fingerprint", "fingerprint"),
          activated = map.bool("activated", "is_activated", "isActivated"),
          success = map.bool("success", "ok"),
          sessionToken = map.string("session_token", "sessionToken", "token", "access_token", "accessToken"),
          sessionExpiresAtEpochMs = map.epochMillis(
            "session_expires_at", "sessionExpiresAt", "expires_at", "expiresAt",
          ),
          verifiedAtEpochMs = map.epochMillis("verified_at", "verifiedAt", "activated_at", "activatedAt"),
          message = map.string("message", "msg", "detail"),
        )
      })
      .add(DeviceStatusResponse::class.java, mapAdapter { map ->
        DeviceStatusResponse(
          deviceId = map.string("device_id", "deviceId", "id").orEmpty(),
          status = map.string("status", "device_status", "deviceStatus", "approval_status", "approvalStatus", "state") ?: "",
          lastVerifiedAtEpochMs = map.epochMillis("last_verified_at", "lastVerifiedAt", "verified_at", "verifiedAt", "activated_at", "activatedAt"),
          approvedAtEpochMs = map.epochMillis("approved_at", "approvedAt"),
          sessionExpiresAtEpochMs = map.epochMillis(
            "session_expires_at", "sessionExpiresAt", "expires_at", "expiresAt",
          ),
          serverTimeEpochMs = map.epochMillis("server_time", "serverTime", "timestamp"),
          keyTtlSeconds = map.long("key_ttl_seconds", "keyTtlSeconds", "ttl_seconds", "ttlSeconds"),
          requireRootCheck = map.bool("require_root_check", "requireRootCheck") ?: false,
          revokedReason = map.string("revoked_reason", "revokedReason", "reason"),
          rejectedReason = map.string("rejected_reason", "rejectedReason"),
          challengeId = map.string("challenge_id", "challengeId"),
          challenge = map.string("challenge", "nonce"),
          challengeExpiresAtEpochMs = map.epochMillis(
            "challenge_expires_at", "challengeExpiresAt", "challenge_expiry", "challengeExpiry",
          ),
          message = map.string("message", "msg", "detail"),
        )
      })
      .add(ActivationChallengeResponse::class.java, mapAdapter { map ->
        ActivationChallengeResponse(
          challengeId = map.string("challenge_id", "challengeId", "id"),
          challenge = map.string("challenge", "nonce", "token"),
          deviceId = map.string("device_id", "deviceId"),
          issuedAtEpochMs = map.epochMillis("issued_at", "issuedAt", "created_at", "createdAt"),
          expiresAtEpochMs = map.epochMillis(
            "expires_at", "expiresAt", "expiry", "challenge_expires_at", "challengeExpiresAt",
          ),
          canonicalPayload = map.string(
            "canonical_payload",
            "canonicalPayload",
            "payload",
            "signing_payload",
            "signingPayload",
            "message_to_sign",
            "messageToSign",
          ),
          message = map.string("message", "msg", "detail"),
        )
      })
      .add(SecurityKeyResponse::class.java, mapAdapter { map ->
        val now = System.currentTimeMillis()
        val ttl = map.long("ttl_seconds", "ttlSeconds", "ttl")?.coerceAtLeast(1L)
          ?: AppSettings.KEY_VALIDITY_SECONDS
        val issuedAt = map.epochMillis("issued_at", "issuedAt", "created_at", "createdAt") ?: now
        val expiresAt = map.epochMillis("expires_at", "expiresAt", "expiry") ?: (issuedAt + ttl * 1000L)
        SecurityKeyResponse(
          keyId = map.string("key_id", "keyId", "id").orEmpty(),
          securityKey = map.string("security_key", "securityKey", "key", "otp", "token").orEmpty(),
          keyHashSha256 = map.string("key_hash_sha256", "keyHashSha256", "key_hash", "keyHash", "hash").orEmpty(),
          issuedAtEpochMs = issuedAt,
          expiresAtEpochMs = expiresAt,
          ttlSeconds = ttl,
          oneTimeUse = map.bool("one_time_use", "oneTimeUse") ?: true,
          alreadyUsed = map.bool("already_used", "alreadyUsed", "used") ?: false,
        )
      })
      .add(DeviceAuthenticateResponse::class.java, mapAdapter { map ->
        val status = map.string("status", "device_status", "deviceStatus", "state") ?: ""
        val auth = map.bool("authenticated", "success", "verified")
          ?: (status.equals("ACTIVE", ignoreCase = true) || status.equals("APPROVED", ignoreCase = true))
        DeviceAuthenticateResponse(
          authenticated = auth,
          status = status,
          verifiedAtEpochMs = map.epochMillis("verified_at", "verifiedAt", "last_verified_at"),
          sessionToken = map.string("session_token", "sessionToken", "token", "access_token", "accessToken"),
          sessionExpiresAtEpochMs = map.epochMillis(
            "session_expires_at", "sessionExpiresAt", "expires_at", "expiresAt",
          ),
        )
      })
      .add(DeviceRevocationResponse::class.java, mapAdapter { map ->
        val status = map.string("status", "device_status", "deviceStatus").orEmpty()
        val isRevoked = map.bool("revoked", "is_revoked", "isRevoked")
          ?: status.equals("REVOKED", ignoreCase = true)
        DeviceRevocationResponse(
          deviceId = map.string("device_id", "deviceId", "id").orEmpty(),
          revoked = isRevoked,
          reason = map.string("reason", "revoked_reason", "revokedReason", "message"),
          checkedAtEpochMs = map.epochMillis("checked_at", "checkedAt", "server_time"),
        )
      })
      .add(GenericStatusResponse::class.java, mapAdapter { map ->
        GenericStatusResponse(
          success = map.bool("success", "ok") ?: true,
          status = map.string("status", "state"),
          message = map.string("message", "msg", "detail"),
        )
      })
      .add(ApiErrorResponse::class.java, mapAdapter { map ->
        ApiErrorResponse(
          error = map.string("error", "err"),
          code = map.string("code", "error_code", "errorCode"),
          message = map.string("message", "msg", "detail", "error_description", "errorDescription"),
        )
      })
      .add(BrowserAuthVerifyResponse::class.java, mapAdapter { map ->
        BrowserAuthVerifyResponse(
          approved = map.bool("approved", "success", "verified") ?: false,
          sessionId = map.string("session_id", "sessionId"),
          browserLabel = map.string("browser_label", "browserLabel", "browser"),
          verifiedAtEpochMs = map.epochMillis("verified_at", "verifiedAt"),
          message = map.string("message", "msg", "detail"),
        )
      })
      .add(PendingBrowserChallengeResponse::class.java, mapAdapter { map ->
        val cid = map.string("challenge_id", "challengeId", "cid", "id")
        val nonce = map.string("nonce")
        PendingBrowserChallengeResponse(
          hasPending = map.bool("has_pending", "hasPending", "pending")
            ?: (!cid.isNullOrBlank() && !nonce.isNullOrBlank()),
          challengeId = cid,
          nonce = nonce,
          origin = map.string("origin", "host"),
          browserLabel = map.string("browser_label", "browserLabel", "browser"),
          issuedAtEpochMs = map.epochMillis("issued_at", "issuedAt", "created_at"),
          expiresAtEpochMs = map.epochMillis("expires_at", "expiresAt", "expiry"),
        )
      })
  }

  private fun <T> mapAdapter(decode: (Map<String, Any?>) -> T): JsonAdapter<T> {
    return object : JsonAdapter<T>() {
      override fun fromJson(reader: JsonReader): T? {
        if (reader.peek() == JsonReader.Token.NULL) {
          reader.nextNull<Unit>()
          return null
        }
        val raw = reader.readJsonValue()
        val rootMap = (raw as? Map<*, *>)?.entries
          ?.mapNotNull { (k, v) -> if (k is String) k to v else null }
          ?.toMap()
          ?: emptyMap()
        val effectiveMap = flattenEnvelope(rootMap)
        return decode(effectiveMap)
      }

      override fun toJson(writer: JsonWriter, value: T?) {
        throw UnsupportedOperationException("Response-only adapter")
      }
    }
  }

  private fun flattenEnvelope(root: Map<String, Any?>): Map<String, Any?> {
    val merged = LinkedHashMap<String, Any?>()
    for (key in ENVELOPE_KEYS) {
      val nested = root[key] as? Map<*, *> ?: continue
      nested.forEach { (k, v) ->
        if (k is String) merged.putIfAbsent(k, v)
      }
    }
    root.forEach { (k, v) ->
      if (v !is Map<*, *> || k !in ENVELOPE_KEYS) {
        merged[k] = v
      }
    }
    return merged
  }

  private fun Map<String, Any?>.string(vararg keys: String): String? {
    for (key in keys) {
      val value = this[key] ?: continue
      val str = when (value) {
        is String -> value.trim()
        is Number, is Boolean -> value.toString()
        else -> null
      }
      if (!str.isNullOrEmpty()) return str
    }
    return null
  }

  private fun Map<String, Any?>.bool(vararg keys: String): Boolean? {
    for (key in keys) {
      val value = this[key] ?: continue
      when (value) {
        is Boolean -> return value
        is Number -> return value.toInt() != 0
        is String -> when (value.trim().lowercase(Locale.US)) {
          "true", "1", "yes", "active" -> return true
          "false", "0", "no", "inactive" -> return false
        }
      }
    }
    return null
  }

  private fun Map<String, Any?>.long(vararg keys: String): Long? {
    for (key in keys) {
      val value = this[key] ?: continue
      when (value) {
        is Number -> return value.toLong()
        is String -> value.trim().toDoubleOrNull()?.toLong()?.let { return it }
      }
    }
    return null
  }

  private fun Map<String, Any?>.epochMillis(vararg keys: String): Long? {
    for (key in keys) {
      val value = this[key] ?: continue
      when (value) {
        is Number -> return normalizeEpoch(value.toDouble().toLong())
        is String -> {
          val trimmed = value.trim()
          if (trimmed.isEmpty()) continue
          trimmed.toDoubleOrNull()?.let { return normalizeEpoch(it.toLong()) }
          parseIsoTimestamp(trimmed)?.let { return it }
        }
      }
    }
    return null
  }

  private fun normalizeEpoch(raw: Long): Long? {
    if (raw <= 0L) return null
    return if (raw < 100_000_000_000L) raw * 1000L else raw
  }

  private fun parseIsoTimestamp(raw: String): Long? {
    val sanitized = raw
      .replace(Regex("(\\.\\d{3})\\d+"), "$1") // trim microseconds/nanoseconds to ms
    for (pattern in ISO_PATTERNS) {
      val parsed = runCatching {
        SimpleDateFormat(pattern, Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
          isLenient = true
        }.parse(sanitized)?.time
      }.getOrNull()
      if (parsed != null && parsed > 0L) return parsed
    }
    return null
  }
}
