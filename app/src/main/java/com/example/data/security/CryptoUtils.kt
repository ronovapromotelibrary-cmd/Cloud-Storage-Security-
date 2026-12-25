package com.example.data.security

import java.security.MessageDigest
import java.util.Base64
import java.util.Locale

object CryptoUtils {

  private val ACTIVATION_KEY_REGEX = Regex("^[A-Z0-9]{3,}(-[A-Z0-9]{2,})+$|^[A-Z0-9]{12,64}$")

  fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    val builder = StringBuilder(digest.size * 2)
    for (b in digest) {
      builder.append(String.format(Locale.US, "%02x", b))
    }
    return builder.toString()
  }

  fun sha256Hex(input: String): String = sha256Hex(input.toByteArray(Charsets.UTF_8))

  fun shortFingerprint(sha256Hex: String): String {
    if (sha256Hex.length < 16) return sha256Hex.uppercase(Locale.US)
    val upper = sha256Hex.uppercase(Locale.US)
    return "${upper.substring(0, 4)}:${upper.substring(4, 8)}:${upper.substring(upper.length - 8, upper.length - 4)}:${upper.substring(upper.length - 4)}"
  }

  fun encodeBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

  fun decodeBase64(value: String): ByteArray = Base64.getDecoder().decode(value)

  fun canonicalRequestString(
    method: String,
    encodedPath: String,
    timestampEpochMs: Long,
    nonce: String,
    bodyBytes: ByteArray,
  ): String {
    val bodyHash = sha256Hex(bodyBytes)
    return "${method.uppercase(Locale.US)}|$encodedPath|$timestampEpochMs|$nonce|$bodyHash"
  }

  fun normalizeActivationKey(raw: String): String =
    raw.trim().uppercase(Locale.US).replace(Regex("\\s+"), "")

  fun isValidActivationKeyFormat(raw: String): Boolean {
    val normalized = normalizeActivationKey(raw)
    if (normalized.length !in 10..64) return false
    return ACTIVATION_KEY_REGEX.matches(normalized)
  }

  fun maskSecurityKey(key: String): String {
    if (key.isBlank()) return "•••-•••-••••-••••-••••"
    val parts = key.split("-")
    return if (parts.size >= 3) {
      parts.mapIndexed { index, segment ->
        when {
          index == 0 -> segment
          index == parts.lastIndex -> segment
          else -> "•".repeat(segment.length)
        }
      }.joinToString("-")
    } else {
      val keep = (key.length / 4).coerceAtLeast(2).coerceAtMost(4)
      key.take(keep) + "•".repeat((key.length - keep * 2).coerceAtLeast(4)) + key.takeLast(keep)
    }
  }
}
