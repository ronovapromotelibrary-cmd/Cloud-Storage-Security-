package com.example.data.network

import com.example.data.security.KeyIdentityProvider
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.ConnectionSpec
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.TlsVersion
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object ApiClientFactory {

  private const val CONNECT_TIMEOUT_SECONDS = 15L
  private const val READ_TIMEOUT_SECONDS = 20L
  private const val WRITE_TIMEOUT_SECONDS = 20L

  val moshi: Moshi by lazy {
    Moshi.Builder()
      .let(FlexibleResponseAdapters::registerAll)
      .addLast(KotlinJsonAdapterFactory())
      .build()
  }

  fun validateAndNormalizeHttpsBaseUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null
    if (!trimmed.startsWith("https://", ignoreCase = true)) return null
    val withTrailingSlash = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    val parsed = withTrailingSlash.toHttpUrlOrNull() ?: return null
    if (!parsed.isHttps) return null
    if (parsed.host.isBlank()) return null
    return parsed.toString()
  }

  fun createService(
    baseUrl: String,
    keyIdentityProvider: KeyIdentityProvider,
    sessionTokenProvider: () -> String?,
    deviceIdProvider: () -> String? = { null },
  ): SecurityApiService {
    val normalized = requireNotNull(validateAndNormalizeHttpsBaseUrl(baseUrl)) {
      "HTTPS backend URL is required"
    }

    val strictTls = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
      .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
      .build()

    // Intentionally omit body/header logging to guarantee zero sensitive data in Logcat.
    val okHttpClient = OkHttpClient.Builder()
      .connectionSpecs(listOf(strictTls))
      .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
      .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
      .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
      .retryOnConnectionFailure(false)
      .followRedirects(false)
      .followSslRedirects(false)
      .addInterceptor(
        RequestSigningInterceptor(
          keyIdentityProvider = keyIdentityProvider,
          sessionTokenProvider = sessionTokenProvider,
          deviceIdProvider = deviceIdProvider,
        ),
      )
      .build()

    return Retrofit.Builder()
      .baseUrl(normalized)
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(SecurityApiService::class.java)
  }
}
