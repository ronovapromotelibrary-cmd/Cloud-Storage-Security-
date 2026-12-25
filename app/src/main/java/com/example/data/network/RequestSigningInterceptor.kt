package com.example.data.network

import com.example.data.network.SecurityEndpoints
import com.example.data.security.CryptoUtils
import com.example.data.security.KeyIdentityProvider
import okhttp3.Interceptor
import okhttp3.Response
import okio.Buffer
import java.util.UUID

class RequestSigningInterceptor(
  private val keyIdentityProvider: KeyIdentityProvider,
  private val sessionTokenProvider: () -> String?,
) : Interceptor {

  override fun intercept(chain: Interceptor.Chain): Response {
    val original = chain.request()
    val timestamp = System.currentTimeMillis()
    val nonce = UUID.randomUUID().toString()

    val bodyBytes = original.body?.let { body ->
      val buffer = Buffer()
      body.writeTo(buffer)
      buffer.readByteArray()
    } ?: ByteArray(0)

    val builder = original.newBuilder()
      .header("Accept", "application/json")
      .header("X-Client-Platform", "android")
      .header("X-Timestamp", timestamp.toString())
      .header("X-Nonce", nonce)
      .header("Cache-Control", "no-store")

    val identity = keyIdentityProvider.getIdentityInfo()
    if (identity != null) {
      val canonical = CryptoUtils.canonicalRequestString(
        method = original.method,
        encodedPath = original.url.encodedPath,
        timestampEpochMs = timestamp,
        nonce = nonce,
        bodyBytes = bodyBytes,
      )
      val signature = runCatching {
        keyIdentityProvider.signCanonicalString(canonical)
      }.getOrNull()

      builder.header("X-Device-Id", identity.deviceId)
      if (!signature.isNullOrBlank()) {
        builder.header("X-Signature", signature)
        builder.header("X-Signature-Alg", "SHA256withECDSA")
      }
    }

    val encodedPath = original.url.encodedPath
    val isRegistrationEndpoint = encodedPath.endsWith("/${SecurityEndpoints.DEVICES_REGISTER}") ||
      encodedPath.equals("/${SecurityEndpoints.DEVICES_REGISTER}", ignoreCase = true)

    if (!isRegistrationEndpoint) {
      val token = sessionTokenProvider()
      if (!token.isNullOrBlank()) {
        builder.header("Authorization", "Bearer $token")
      }
    }

    return chain.proceed(builder.build())
  }
}
