package com.example.data.network

import com.example.data.model.ApiErrorResponse
import com.example.data.model.SecurityError
import com.example.data.model.SecurityResult
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

object ApiErrorMapper {

  private val errorAdapter by lazy {
    ApiClientFactory.moshi.adapter(ApiErrorResponse::class.java)
  }

  fun <T> mapHttpFailure(
    response: Response<T>,
    fallback: SecurityError = SecurityError.BACKEND_CONNECTION_FAILED,
  ): SecurityResult.Failure {
    val rawErrorBody = runCatching { response.errorBody()?.string() }.getOrNull()
    val parsed = rawErrorBody?.let { runCatching { errorAdapter.fromJson(it) }.getOrNull() }
    val combinedCode = "${parsed?.code.orEmpty()} ${parsed?.error.orEmpty()} ${parsed?.message.orEmpty()}"
      .lowercase()

    val mapped = when {
      combinedCode.contains("revoked") -> SecurityError.DEVICE_REVOKED
      combinedCode.contains("pending") -> SecurityError.DEVICE_PENDING_APPROVAL
      combinedCode.contains("invalid_activation") || combinedCode.contains("activation key") ->
        SecurityError.INVALID_ACTIVATION_KEY
      combinedCode.contains("replay") || combinedCode.contains("challenge_used") ->
        SecurityError.CHALLENGE_ALREADY_USED
      combinedCode.contains("challenge_expired") ->
        SecurityError.CHALLENGE_EXPIRED
      combinedCode.contains("invalid_challenge") ->
        SecurityError.INVALID_BROWSER_CHALLENGE
      combinedCode.contains("already_used") || combinedCode.contains("reused") ->
        SecurityError.SECURITY_KEY_ALREADY_USED
      combinedCode.contains("key_expired") || combinedCode.contains("expired key") ->
        SecurityError.SECURITY_KEY_EXPIRED
      combinedCode.contains("session_expired") || combinedCode.contains("token expired") ->
        SecurityError.SESSION_EXPIRED
      response.code() == 401 -> SecurityError.SESSION_EXPIRED
      response.code() == 403 && fallback == SecurityError.DEVICE_REGISTRATION_FAILED ->
        SecurityError.INVALID_ACTIVATION_KEY
      response.code() == 403 -> SecurityError.DEVICE_REVOKED
      response.code() == 409 -> SecurityError.SECURITY_KEY_ALREADY_USED
      response.code() == 410 -> SecurityError.SECURITY_KEY_EXPIRED
      response.code() == 423 -> SecurityError.DEVICE_PENDING_APPROVAL
      response.code() in 400..499 && fallback == SecurityError.DEVICE_REGISTRATION_FAILED ->
        SecurityError.DEVICE_REGISTRATION_FAILED
      else -> fallback
    }

    val safeDetail = parsed?.message
      ?.takeIf { it.isNotBlank() && it.length <= 160 }
      ?: "Server responded with HTTP ${response.code()}."

    return SecurityResult.Failure(mapped, safeDetail)
  }

  fun mapException(
    throwable: Throwable,
    fallback: SecurityError = SecurityError.BACKEND_CONNECTION_FAILED,
  ): SecurityResult.Failure {
    val detail = when (throwable) {
      is UnknownHostException -> "Unable to resolve security host."
      is SocketTimeoutException -> "Connection timed out waiting for security server."
      is SSLException -> "TLS certificate verification failed."
      is IOException -> "Network unreachable. Verify HTTPS connection."
      else -> "Unexpected communication error with security server."
    }
    return SecurityResult.Failure(fallback, detail)
  }
}
