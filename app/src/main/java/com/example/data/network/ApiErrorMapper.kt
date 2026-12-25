package com.example.data.network

import com.example.data.model.ApiErrorResponse
import com.example.data.model.SecurityError
import com.example.data.model.SecurityResult
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import retrofit2.Response
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

object ApiErrorMapper {

  private val errorAdapter by lazy {
    ApiClientFactory.moshi.adapter(ApiErrorResponse::class.java)
  }

  private val htmlTagRegex = Regex("<[^>]+>")
  private val whitespaceRegex = Regex("\\s+")

  fun <T> mapHttpFailure(
    response: Response<T>,
    fallback: SecurityError = SecurityError.BACKEND_CONNECTION_FAILED,
  ): SecurityResult.Failure {
    val statusCode = response.code()
    val isRegistration = fallback == SecurityError.DEVICE_REGISTRATION_FAILED
    val rawErrorBody = runCatching { response.errorBody()?.string() }.getOrNull()
    val parsed = rawErrorBody?.let { runCatching { errorAdapter.fromJson(it) }.getOrNull() }
    val combinedText = buildString {
      if (parsed != null) {
        append(parsed.code.orEmpty()).append(' ')
        append(parsed.error.orEmpty()).append(' ')
        append(parsed.message.orEmpty())
      } else if (!rawErrorBody.isNullOrBlank()) {
        append(rawErrorBody.replace(htmlTagRegex, " ").take(240))
      }
    }.lowercase()

    val mentionsActivationOrKey =
      combinedText.contains("activation") ||
        combinedText.contains("invite") ||
        combinedText.contains("enrollment")
    val mentionsExpired = combinedText.contains("expired") || combinedText.contains("expiry")
    val mentionsInvalid =
      combinedText.contains("invalid") ||
        combinedText.contains("incorrect") ||
        combinedText.contains("wrong") ||
        combinedText.contains("not found") ||
        combinedText.contains("not_found") ||
        combinedText.contains("already_used") ||
        combinedText.contains("already used") ||
        combinedText.contains("consumed") ||
        combinedText.contains("mismatch")
    val mentionsSession =
      combinedText.contains("session") ||
        combinedText.contains("token") ||
        combinedText.contains("jwt") ||
        combinedText.contains("bearer")

    val mapped = when {
      combinedText.contains("revoked") -> SecurityError.DEVICE_REVOKED
      combinedText.contains("pending") -> SecurityError.DEVICE_PENDING_APPROVAL

      // Activation key checks (especially important during Step 1 registration)
      (combinedText.contains("expired_activation") ||
        (mentionsActivationOrKey && mentionsExpired) ||
        (isRegistration && mentionsExpired && !mentionsSession)) ->
        SecurityError.EXPIRED_ACTIVATION_KEY

      (isRegistration && (
        combinedText.contains("already_used") ||
          combinedText.contains("already used") ||
          combinedText.contains("consumed") ||
          combinedText.contains("already_registered") ||
          combinedText.contains("already registered") ||
          statusCode == 409
        )) ->
        SecurityError.ACTIVATION_KEY_ALREADY_USED

      (combinedText.contains("invalid_activation") ||
        combinedText.contains("activation_key") ||
        combinedText.contains("activation key") ||
        (isRegistration && mentionsInvalid && !mentionsSession)) ->
        SecurityError.INVALID_ACTIVATION_KEY

      // Browser challenge errors
      combinedText.contains("replay") || combinedText.contains("challenge_used") ->
        SecurityError.CHALLENGE_ALREADY_USED
      combinedText.contains("challenge_expired") ->
        SecurityError.CHALLENGE_EXPIRED
      combinedText.contains("invalid_challenge") ->
        SecurityError.INVALID_BROWSER_CHALLENGE

      // One-time security key errors
      !isRegistration && (combinedText.contains("already_used") || combinedText.contains("reused")) ->
        SecurityError.SECURITY_KEY_ALREADY_USED
      !isRegistration && (combinedText.contains("key_expired") || combinedText.contains("expired key")) ->
        SecurityError.SECURITY_KEY_EXPIRED

      // Session & auth errors
      combinedText.contains("session_expired") ||
        combinedText.contains("session expired") ||
        combinedText.contains("token_expired") ||
        combinedText.contains("token expired") ->
        SecurityError.SESSION_EXPIRED

      combinedText.contains("invalid_session") ||
        combinedText.contains("invalid session") ||
        combinedText.contains("invalid_token") ||
        combinedText.contains("invalid token") ||
        combinedText.contains("invalid_jwt") ->
        SecurityError.INVALID_SESSION

      // HTTP 401 contextual handling: registration has no prior session yet.
      statusCode == 401 && isRegistration -> SecurityError.UNAUTHORIZED_REQUEST
      statusCode == 401 && combinedText.contains("unauthorized") && !mentionsSession ->
        SecurityError.UNAUTHORIZED_REQUEST
      statusCode == 401 -> SecurityError.SESSION_EXPIRED

      // HTTP 403 / 409 / 410 / 423 contextual handling
      statusCode == 403 && isRegistration -> SecurityError.INVALID_ACTIVATION_KEY
      statusCode == 403 -> SecurityError.DEVICE_REVOKED
      statusCode == 409 -> SecurityError.SECURITY_KEY_ALREADY_USED
      statusCode == 410 && isRegistration -> SecurityError.EXPIRED_ACTIVATION_KEY
      statusCode == 410 -> SecurityError.SECURITY_KEY_EXPIRED
      statusCode == 423 -> SecurityError.DEVICE_PENDING_APPROVAL
      statusCode in 400..499 && isRegistration -> SecurityError.DEVICE_REGISTRATION_FAILED
      else -> fallback
    }

    val safeDetail = buildSafeDetail(parsed, rawErrorBody, statusCode, mapped, isRegistration)
    return SecurityResult.Failure(mapped, safeDetail)
  }

  private fun buildSafeDetail(
    parsed: ApiErrorResponse?,
    rawErrorBody: String?,
    statusCode: Int,
    mapped: SecurityError,
    isRegistration: Boolean,
  ): String {
    val jsonMessage = parsed?.message
      ?.trim()
      ?.takeIf { it.isNotBlank() && it.length <= 160 }
    if (jsonMessage != null) return jsonMessage

    val jsonError = parsed?.error
      ?.trim()
      ?.takeIf { it.isNotBlank() && it.length <= 120 && !it.equals("error", ignoreCase = true) }
    if (jsonError != null) return "$jsonError (HTTP $statusCode)."

    val looksLikeHtml = rawErrorBody?.contains("<html", ignoreCase = true) == true ||
      rawErrorBody?.contains("<!doctype", ignoreCase = true) == true
    if (!looksLikeHtml && !rawErrorBody.isNullOrBlank()) {
      val cleaned = rawErrorBody.replace(htmlTagRegex, " ").replace(whitespaceRegex, " ").trim()
      if (cleaned.isNotEmpty() && cleaned.length <= 140 && !cleaned.startsWith("{")) {
        return "$cleaned (HTTP $statusCode)."
      }
    }

    return when {
      statusCode == 401 && isRegistration && mapped == SecurityError.UNAUTHORIZED_REQUEST ->
        "Server rejected registration (HTTP 401). Confirm the Activation Key is valid and /devices/register accepts activation-key auth without a prior session."
      mapped == SecurityError.EXPIRED_ACTIVATION_KEY ->
        "This activation key has expired (HTTP $statusCode). Generate a fresh key in the Admin Panel."
      mapped == SecurityError.ACTIVATION_KEY_ALREADY_USED ->
        "This activation key has already been used (HTTP $statusCode). If this device just registered, tap Check If Already Registered; otherwise generate a new key in the Admin Panel."
      mapped == SecurityError.INVALID_SESSION ->
        "Device session token is invalid (HTTP $statusCode). Re-authentication is required."
      mapped == SecurityError.SESSION_EXPIRED ->
        "Device session expired (HTTP $statusCode). Re-authenticate to continue."
      else -> "Server responded with HTTP $statusCode."
    }
  }

  fun mapException(
    throwable: Throwable,
    fallback: SecurityError = SecurityError.BACKEND_CONNECTION_FAILED,
  ): SecurityResult.Failure {
    val detail = when (throwable) {
      is UnknownHostException -> "Unable to resolve security host (ronova.cyou). Check internet/DNS."
      is SocketTimeoutException -> "Connection timed out waiting for security server. Please retry."
      is ConnectException -> "Could not connect to security server. Verify HTTPS endpoint and retry."
      is SSLException -> "TLS certificate verification failed."
      is JsonDataException, is JsonEncodingException ->
        "Server returned an unexpected JSON response format (${throwable.javaClass.simpleName})."
      is EOFException -> "Server returned an empty or truncated response."
      is IOException -> "Network unreachable. Verify HTTPS connection and retry."
      else -> "Unexpected communication error (${throwable.javaClass.simpleName})."
    }
    return SecurityResult.Failure(fallback, detail)
  }
}
