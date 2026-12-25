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

  /**
   * Distinguishes a missing backend route (safe to try alternate read-only route shapes)
   * from a missing device record ("device not found", where route fallback should NOT run).
   */
  fun <T> isRouteNotFoundResponse(response: Response<T>): Boolean {
    if (response.code() != 404) return false
    val peekText = runCatching {
      val peeked = response.errorBody()?.source()?.peek() ?: return@runCatching ""
      peeked.request(2048L)
      val bytesToRead = minOf(peeked.buffer.size, 2048L)
      if (bytesToRead <= 0L) "" else peeked.readUtf8(bytesToRead)
    }.getOrNull().orEmpty().lowercase()
    val isMissingDeviceRecord =
      peekText.contains("device_not_found") ||
        peekText.contains("device not found") ||
        peekText.contains("unknown device") ||
        peekText.contains("not registered") ||
        peekText.contains("no device")
    return !isMissingDeviceRecord
  }

  fun <T> mapHttpFailure(
    response: Response<T>,
    fallback: SecurityError = SecurityError.BACKEND_CONNECTION_FAILED,
  ): SecurityResult.Failure {
    val statusCode = response.code()
    val isRegistration = fallback == SecurityError.DEVICE_REGISTRATION_FAILED
    val isActivation = fallback == SecurityError.DEVICE_ACTIVATION_FAILED ||
      fallback == SecurityError.DEVICE_PENDING_APPROVAL
    val isStatusCheck = fallback == SecurityError.ENDPOINT_NOT_FOUND
    val rawErrorBody = runCatching { response.errorBody()?.string() }.getOrNull()
    val parsed = rawErrorBody?.let { runCatching { errorAdapter.fromJson(it) }.getOrNull() }
    val retryAfterHeader = response.headers()["Retry-After"]?.trim()?.takeIf { it.isNotEmpty() }
    val requestInfo = runCatching {
      val req = response.raw().request
      "${req.method} ${req.url.encodedPath}"
    }.getOrNull()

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
    val mentionsRejected = combinedText.contains("rejected") || combinedText.contains("denied")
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
      statusCode == 429 -> SecurityError.RATE_LIMITED
      statusCode in 500..599 -> SecurityError.SERVER_ERROR

      combinedText.contains("revoked") -> SecurityError.DEVICE_REVOKED
      mentionsRejected && !isRegistration -> SecurityError.DEVICE_REJECTED
      combinedText.contains("pending") -> SecurityError.DEVICE_PENDING_APPROVAL

      // HTTP 404: endpoint configuration error unless server specifically reports missing device
      statusCode == 404 -> {
        val missingDeviceRecord = combinedText.contains("device_not_found") ||
          combinedText.contains("device not found") ||
          combinedText.contains("not registered")
        if (missingDeviceRecord && isActivation) {
          SecurityError.DEVICE_ACTIVATION_FAILED
        } else if (missingDeviceRecord && !isRegistration) {
          SecurityError.DEVICE_REGISTRATION_FAILED
        } else {
          SecurityError.ENDPOINT_NOT_FOUND
        }
      }

      // Activation & browser challenge errors (checked before generic activation+expired key checks)
      combinedText.contains("replay") ||
        combinedText.contains("challenge_used") ||
        combinedText.contains("challenge_already_used") ||
        combinedText.contains("challenge already used") ||
        ((!isRegistration || combinedText.contains("challenge")) &&
          (combinedText.contains("already consumed") || combinedText.contains("already_consumed"))) ->
        SecurityError.CHALLENGE_ALREADY_USED
      combinedText.contains("challenge_expired") ||
        combinedText.contains("expired_challenge") ||
        combinedText.contains("challenge expired") ||
        combinedText.contains("expired challenge") ->
        SecurityError.CHALLENGE_EXPIRED
      isActivation && (
        combinedText.contains("invalid_signature") ||
          combinedText.contains("invalid signature") ||
          combinedText.contains("signature verification") ||
          combinedText.contains("invalid_challenge") ||
          combinedText.contains("invalid challenge") ||
          (combinedText.contains("challengeid") && combinedText.contains("signature")) ||
          (combinedText.contains("timestamp") && combinedText.contains("signature"))
        ) ->
        SecurityError.DEVICE_ACTIVATION_FAILED
      combinedText.contains("invalid_challenge") ->
        SecurityError.INVALID_BROWSER_CHALLENGE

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

      // One-time security key errors
      !isRegistration && !isActivation && !isStatusCheck && (combinedText.contains("already_used") || combinedText.contains("reused")) ->
        SecurityError.SECURITY_KEY_ALREADY_USED
      !isRegistration && !isActivation && !isStatusCheck && (combinedText.contains("key_expired") || combinedText.contains("expired key")) ->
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
      statusCode == 403 && isActivation -> SecurityError.DEVICE_REJECTED
      statusCode == 403 -> SecurityError.DEVICE_REVOKED
      statusCode == 409 && (isActivation || isStatusCheck) -> SecurityError.REGISTRATION_CONFLICT
      statusCode == 409 -> SecurityError.SECURITY_KEY_ALREADY_USED
      statusCode == 410 && isRegistration -> SecurityError.EXPIRED_ACTIVATION_KEY
      statusCode == 410 -> SecurityError.SECURITY_KEY_EXPIRED
      statusCode == 423 -> SecurityError.DEVICE_PENDING_APPROVAL
      statusCode in 400..499 && isRegistration -> SecurityError.DEVICE_REGISTRATION_FAILED
      statusCode in 400..499 && isStatusCheck -> SecurityError.BACKEND_CONNECTION_FAILED
      else -> fallback
    }

    val safeDetail = buildSafeDetail(
      parsed = parsed,
      rawErrorBody = rawErrorBody,
      statusCode = statusCode,
      mapped = mapped,
      isRegistration = isRegistration,
      requestInfo = requestInfo,
      retryAfterHeader = retryAfterHeader,
    )
    return SecurityResult.Failure(mapped, safeDetail)
  }

  private fun buildSafeDetail(
    parsed: ApiErrorResponse?,
    rawErrorBody: String?,
    statusCode: Int,
    mapped: SecurityError,
    isRegistration: Boolean,
    requestInfo: String?,
    retryAfterHeader: String?,
  ): String {
    val jsonMessage = parsed?.message
      ?.trim()
      ?.takeIf { it.isNotBlank() && it.length <= 180 }
    if (jsonMessage != null) {
      return when {
        mapped == SecurityError.ENDPOINT_NOT_FOUND ->
          if (jsonMessage.contains("HTTP", ignoreCase = true)) jsonMessage
          else "$jsonMessage (HTTP $statusCode). Verify the backend API route."
        mapped == SecurityError.RATE_LIMITED ->
          if (retryAfterHeader != null) "$jsonMessage Retry after ${retryAfterHeader}s."
          else jsonMessage
        statusCode == 404 && mapped == SecurityError.DEVICE_ACTIVATION_FAILED -> {
          val routeSuffix = requestInfo?.let { " ($it)" }.orEmpty()
          "$jsonMessage$routeSuffix"
        }
        else -> jsonMessage
      }
    }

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
      mapped == SecurityError.ENDPOINT_NOT_FOUND -> {
        val routeLabel = requestInfo?.let { ": $it" }.orEmpty()
        "API endpoint configuration error (HTTP 404)$routeLabel. Your device registration and Keystore identity are preserved."
      }
      mapped == SecurityError.RATE_LIMITED -> {
        if (retryAfterHeader != null) {
          "Rate limit reached (HTTP 429). Retry after ${retryAfterHeader}s."
        } else {
          "Rate limit reached (HTTP 429). Please wait a moment and retry."
        }
      }
      mapped == SecurityError.SERVER_ERROR ->
        "Backend server error (HTTP $statusCode). Your device registration is preserved — please retry shortly."
      mapped == SecurityError.REGISTRATION_CONFLICT ->
        "Registration conflict (HTTP $statusCode). Sync status from the Admin Panel and retry."
      mapped == SecurityError.DEVICE_REJECTED ->
        "Device approval was denied in the Admin Panel (HTTP $statusCode)."
      statusCode == 401 && isRegistration && mapped == SecurityError.UNAUTHORIZED_REQUEST ->
        "Authentication required (HTTP 401). Confirm the Activation Key is valid and /devices/register accepts activation-key auth without a prior session."
      mapped == SecurityError.UNAUTHORIZED_REQUEST ->
        "Authentication required (HTTP $statusCode). Verify device credentials or re-authenticate."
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
      is UnknownHostException -> "Unable to resolve security host (${SecurityEndpoints.DEFAULT_HOST}). Check internet/DNS."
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
