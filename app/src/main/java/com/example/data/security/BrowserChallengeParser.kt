package com.example.data.security

import com.example.data.model.AppSettings
import com.example.data.model.BrowserAuthChallenge
import com.example.data.model.ChallengeSource
import com.example.data.network.ApiClientFactory
import com.example.data.network.SecurityEndpoints
import com.squareup.moshi.Types
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

object BrowserChallengeParser {

  private const val MAX_INPUT_LENGTH = 2048
  private const val DEFAULT_CHALLENGE_TTL_MS = 180_000L
  private const val MAX_CHALLENGE_TTL_MS = 600_000L
  private const val MIN_NONCE_LENGTH = 8
  private const val CUSTOM_SCHEME = "ronovasec"
  private const val CUSTOM_HOST = "auth"

  fun parse(
    rawInput: String,
    source: ChallengeSource,
    configuredApiBaseUrl: String = AppSettings.DEFAULT_API_BASE_URL,
    nowEpochMs: Long = System.currentTimeMillis(),
  ): BrowserAuthChallenge? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty() || trimmed.length > MAX_INPUT_LENGTH) return null

    val allowedHosts = buildAllowedHosts(configuredApiBaseUrl)

    return if (trimmed.startsWith("{")) {
      parseJsonPayload(trimmed, source, allowedHosts, nowEpochMs)
    } else {
      parseUriPayload(trimmed, source, allowedHosts, nowEpochMs)
    }
  }

  private fun parseUriPayload(
    rawUri: String,
    source: ChallengeSource,
    allowedHosts: Set<String>,
    nowEpochMs: Long,
  ): BrowserAuthChallenge? {
    val uri = runCatching { URI(rawUri) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
    val host = uri.host?.lowercase(Locale.US) ?: return null
    val path = uri.path.orEmpty()

    val isAllowedAppLink = scheme == "https" &&
      host in allowedHosts &&
      path.startsWith("/admin/auth")
    val isAllowedCustomScheme = scheme == CUSTOM_SCHEME && host == CUSTOM_HOST

    if (!isAllowedAppLink && !isAllowedCustomScheme) return null

    val params = parseQueryParams(uri.rawQuery.orEmpty())
    val challengeId = params["challenge_id"] ?: params["cid"] ?: return null
    val nonce = params["nonce"] ?: return null
    val rawOrigin = params["origin"] ?: "https://$host"
    val browserLabel = params["browser"] ?: params["client"] ?: "Admin Web Browser"
    val issuedAt = (params["issued_at"] ?: params["iat"])?.toLongOrNull() ?: nowEpochMs
    val expiresAt = (params["expires_at"] ?: params["exp"])?.toLongOrNull()
      ?: (issuedAt + DEFAULT_CHALLENGE_TTL_MS)

    val safeOrigin = validateHttpsOrigin(rawOrigin, allowedHosts) ?: return null
    return buildValidatedChallenge(
      challengeId = challengeId,
      nonce = nonce,
      origin = safeOrigin,
      browserLabel = browserLabel,
      issuedAt = normalizeEpochMs(issuedAt),
      expiresAt = normalizeEpochMs(expiresAt),
      source = source,
      nowEpochMs = nowEpochMs,
    )
  }

  private val jsonMapAdapter by lazy {
    val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    ApiClientFactory.moshi.adapter<Map<String, Any?>>(mapType)
  }

  private fun parseJsonPayload(
    rawJson: String,
    source: ChallengeSource,
    allowedHosts: Set<String>,
    nowEpochMs: Long,
  ): BrowserAuthChallenge? {
    val map = runCatching { jsonMapAdapter.fromJson(rawJson) }.getOrNull() ?: return null
    val challengeId = (map["challenge_id"] as? String)?.ifBlank { null }
      ?: (map["cid"] as? String)?.ifBlank { null }
      ?: return null
    val nonce = (map["nonce"] as? String)?.ifBlank { null } ?: return null
    val rawOrigin = (map["origin"] as? String)?.ifBlank { null } ?: SecurityEndpoints.ADMIN_ORIGIN
    val browserLabel = (map["browser_label"] as? String)?.ifBlank { null }
      ?: (map["browser"] as? String)?.ifBlank { null }
      ?: "Admin Web Browser"
    val issuedAt = ((map["issued_at"] as? Number)?.toLong() ?: nowEpochMs).let(::normalizeEpochMs)
    val expiresAt = ((map["expires_at"] as? Number)?.toLong() ?: (issuedAt + DEFAULT_CHALLENGE_TTL_MS))
      .let(::normalizeEpochMs)

    val safeOrigin = validateHttpsOrigin(rawOrigin, allowedHosts) ?: return null
    return buildValidatedChallenge(
      challengeId = challengeId,
      nonce = nonce,
      origin = safeOrigin,
      browserLabel = browserLabel,
      issuedAt = issuedAt,
      expiresAt = expiresAt,
      source = source,
      nowEpochMs = nowEpochMs,
    )
  }

  private fun buildValidatedChallenge(
    challengeId: String,
    nonce: String,
    origin: String,
    browserLabel: String,
    issuedAt: Long,
    expiresAt: Long,
    source: ChallengeSource,
    nowEpochMs: Long,
  ): BrowserAuthChallenge? {
    val cleanId = challengeId.trim()
    val cleanNonce = nonce.trim()
    if (cleanId.length !in 4..128) return null
    if (cleanNonce.length !in MIN_NONCE_LENGTH..256) return null
    if (!cleanId.matches(Regex("^[A-Za-z0-9._:-]+$"))) return null
    if (!cleanNonce.matches(Regex("^[A-Za-z0-9._+/=-]+$"))) return null

    // Clamp overly long expirations to reduce replay window exposure.
    val safeExpiresAt = expiresAt.coerceAtMost(nowEpochMs + MAX_CHALLENGE_TTL_MS)
    val cleanBrowser = browserLabel.trim().take(64).ifBlank { "Admin Web Browser" }

    return BrowserAuthChallenge(
      challengeId = cleanId,
      nonce = cleanNonce,
      origin = origin,
      browserLabel = cleanBrowser,
      issuedAtEpochMs = issuedAt,
      expiresAtEpochMs = safeExpiresAt,
      source = source,
    )
  }

  private fun buildAllowedHosts(configuredApiBaseUrl: String): Set<String> {
    val hosts = mutableSetOf(SecurityEndpoints.DEFAULT_HOST)
    runCatching {
      URI(configuredApiBaseUrl).host?.lowercase(Locale.US)?.let {
        if (it.isNotBlank()) hosts.add(it)
      }
    }
    return hosts
  }

  private fun validateHttpsOrigin(rawOrigin: String, allowedHosts: Set<String>): String? {
    val uri = runCatching { URI(rawOrigin.trim()) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
    val host = uri.host?.lowercase(Locale.US) ?: return null
    if (scheme != "https") return null
    if (host !in allowedHosts) return null
    return "https://$host"
  }

  private fun parseQueryParams(rawQuery: String): Map<String, String> {
    if (rawQuery.isBlank()) return emptyMap()
    val map = mutableMapOf<String, String>()
    for (pair in rawQuery.split("&")) {
      val idx = pair.indexOf('=')
      if (idx <= 0) continue
      val key = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrNull() ?: continue
      val value = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrNull() ?: continue
      map[key] = value
    }
    return map
  }

  private fun normalizeEpochMs(raw: Long): Long =
    if (raw in 1_000_000_000L..9_999_999_999L) raw * 1000L else raw
}
