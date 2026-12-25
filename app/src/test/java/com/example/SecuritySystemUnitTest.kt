package com.example

import com.example.data.model.ActivationChallengeRequest
import com.example.data.model.ActivationChallengeResponse
import com.example.data.model.AppSettings
import com.example.data.model.BrowserAuthVerifyRequest
import com.example.data.model.BrowserAuthVerifyResponse
import com.example.data.model.ChallengeSource
import com.example.data.model.DeviceActivateRequest
import com.example.data.model.DeviceActivateResponse
import com.example.data.model.DeviceAuthenticateRequest
import com.example.data.model.DeviceAuthenticateResponse
import com.example.data.model.DeviceIdentity
import com.example.data.model.PendingBrowserChallengeResponse
import com.example.data.model.DeviceRegisterRequest
import com.example.data.model.DeviceRegisterResponse
import com.example.data.model.DeviceRenewRequest
import com.example.data.model.DeviceRevocationResponse
import com.example.data.model.DeviceStatus
import com.example.data.model.DeviceStatusRequest
import com.example.data.model.DeviceStatusResponse
import com.example.data.model.DeviceUnregisterRequest
import com.example.data.model.GenericStatusResponse
import com.example.data.model.RootCheckResult
import com.example.data.model.SecurityError
import com.example.data.model.SecurityKeyIssueRequest
import com.example.data.model.SecurityKeyRecord
import com.example.data.model.SecurityKeyRenewRequest
import com.example.data.model.SecurityKeyResponse
import com.example.data.model.SecurityResult
import com.example.data.network.ApiClientFactory
import com.example.data.network.ApiErrorMapper
import com.example.data.network.RequestSigningInterceptor
import com.example.data.network.SecurityApiService
import com.example.data.repository.RealSecurityRepository
import com.example.data.security.BrowserChallengeParser
import com.example.data.security.CryptoUtils
import com.example.data.security.KeyIdentityInfo
import com.example.data.security.KeyIdentityProvider
import com.example.data.security.SecureStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.squareup.moshi.JsonDataException
import retrofit2.Response
import java.io.IOException
import java.net.ConnectException
import java.util.concurrent.TimeUnit

class SecuritySystemUnitTest {

  private class InMemoryKeyIdentityProvider : KeyIdentityProvider {
    private var info: KeyIdentityInfo? = null
    override fun ensureIdentityExists(): KeyIdentityInfo {
      return info ?: KeyIdentityInfo(
        deviceId = "RNV-DEV-AABBCC112233",
        publicKeyBase64 = "TEST_PUBLIC_KEY",
        publicKeyFingerprint = "aabbcc11223344556677889900aabbcc11223344556677889900aabbcc112233",
        algorithm = "EC P-256 / SHA256withECDSA",
        keystoreBacking = "TEE Hardware-Backed",
      ).also { info = it }
    }

    override fun getIdentityInfo(): KeyIdentityInfo? = info
    override fun signData(payload: ByteArray): ByteArray = CryptoUtils.sha256Hex(payload).toByteArray()
    override fun signCanonicalString(canonical: String): String = CryptoUtils.encodeBase64(signData(canonical.toByteArray()))
    override fun deleteIdentity() {
      info = null
    }
  }

  private class InMemorySecureStorage : SecureStorage {
    private val settingsFlow = MutableStateFlow(AppSettings())
    private var identity: DeviceIdentity? = null
    private var token: String? = null
    private var currentKey: SecurityKeyRecord? = null
    private val usedHashes = mutableSetOf<String>()
    private val usedNonces = mutableSetOf<String>()

    override fun observeSettings(): Flow<AppSettings> = settingsFlow
    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
      settingsFlow.value = transform(settingsFlow.value)
    }
    override suspend fun getSettings(): AppSettings = settingsFlow.value
    override fun saveDeviceIdentity(identity: DeviceIdentity) { this.identity = identity }
    override fun loadDeviceIdentity(): DeviceIdentity? = identity
    override fun saveSessionToken(token: String?) { this.token = token }
    override fun loadSessionToken(): String? = token
    override fun saveCurrentKey(record: SecurityKeyRecord?) { currentKey = record }
    override fun loadCurrentKey(): SecurityKeyRecord? = currentKey
    override fun markKeyHashUsed(hashSha256: String) { usedHashes.add(hashSha256) }
    override fun isKeyHashUsed(hashSha256: String): Boolean = usedHashes.contains(hashSha256)
    override fun getUsedKeyCount(): Int = usedHashes.size
    override fun markChallengeNonceUsed(nonceKey: String) { usedNonces.add(nonceKey) }
    override fun isChallengeNonceUsed(nonceKey: String): Boolean = usedNonces.contains(nonceKey)
    override fun clearDeviceVault() {
      identity = null
      token = null
      currentKey = null
      usedHashes.clear()
      usedNonces.clear()
    }
  }

  private class FakeBackendApi : SecurityApiService {
    var failNetwork = false
    var registerStatus = "PENDING_APPROVAL"
    var deviceStatus = "PENDING_APPROVAL"
    var revoked = false
    var nextKey = "RNV-SEC-7K9M-2PXA-84QD"
    var nextKeyId = "key-1"
    var nextTtlMs = 300_000L
    var nowMs = 1_700_000_000_000L
    var returnAlreadyUsed = false

    override suspend fun registerDevice(request: DeviceRegisterRequest): Response<DeviceRegisterResponse> {
      if (failNetwork) throw IOException("offline")
      return if (request.activationKey == "RNV-ACT-BAD0-0000") {
        Response.error(
          403,
          """{"code":"invalid_activation_key","message":"Invalid Activation Key"}"""
            .toResponseBody("application/json".toMediaType()),
        )
      } else {
        Response.success(
          DeviceRegisterResponse(
            deviceId = request.deviceId,
            status = registerStatus,
            sessionToken = "tok-123",
          ),
        )
      }
    }

    var lastActivateRequest: DeviceActivateRequest? = null
    var activateCallCount = 0
    var challengeCallCount = 0
    var challengeCalls = mutableListOf<String>()
    var challengeRoute404Mode = false
    var challengeAltPost404Mode = false
    var challengeGenericPost404Mode = false
    var challengePath404Mode = false
    var challengeActivationPath404Mode = false
    var challengeQuery404Mode = false
    var challengeExpiresAtOverride: Long? = null
    var challengeDeviceIdOverride: String? = null
    var fixedChallengeId: String? = null
    var fixedChallengeValue: String? = null
    var embeddedStatusChallengeId: String? = null
    var embeddedStatusChallenge: String? = null
    var embeddedStatusChallengeExpiresAt: Long? = null
    var returnEmptyChallenge = false

    override suspend fun activateDevice(request: DeviceActivateRequest): Response<DeviceActivateResponse> {
      activateCallCount++
      lastActivateRequest = request
      if (failNetwork) throw IOException("offline")
      return Response.success(
        DeviceActivateResponse(
          status = deviceStatus,
          deviceId = request.deviceId,
          publicKeyFingerprint = request.keyFingerprint,
          activated = deviceStatus == "ACTIVATED" || deviceStatus == "ACTIVE",
          success = true,
          sessionToken = "tok-active",
          verifiedAtEpochMs = nowMs,
        ),
      )
    }

    private fun buildChallengeResponse(): Response<ActivationChallengeResponse> {
      if (returnEmptyChallenge) {
        return Response.success(ActivationChallengeResponse())
      }
      val id = fixedChallengeId ?: "ch_act_${++challengeCallCount}"
      val value = fixedChallengeValue ?: "nonce_act_$challengeCallCount"
      return Response.success(
        ActivationChallengeResponse(
          challengeId = id,
          challenge = value,
          deviceId = challengeDeviceIdOverride,
          issuedAtEpochMs = nowMs,
          expiresAtEpochMs = challengeExpiresAtOverride ?: (nowMs + 120_000L),
        ),
      )
    }

    override suspend fun requestActivationChallenge(
      request: ActivationChallengeRequest,
    ): Response<ActivationChallengeResponse> {
      challengeCalls.add("POST_ACTIVATION_CHALLENGE")
      if (failNetwork) throw IOException("offline")
      if (challengeRoute404Mode) {
        return Response.error(404, """{"message":"Security endpoint not found"}""".toResponseBody("application/json".toMediaType()))
      }
      return buildChallengeResponse()
    }

    override suspend fun requestActivationChallengeAltPost(
      request: ActivationChallengeRequest,
    ): Response<ActivationChallengeResponse> {
      challengeCalls.add("POST_ACTIVATE_CHALLENGE")
      if (failNetwork) throw IOException("offline")
      if (challengeAltPost404Mode) {
        return Response.error(404, """{"message":"Security endpoint not found"}""".toResponseBody("application/json".toMediaType()))
      }
      return buildChallengeResponse()
    }

    override suspend fun requestDeviceChallengePost(
      request: ActivationChallengeRequest,
    ): Response<ActivationChallengeResponse> {
      challengeCalls.add("POST_DEVICES_CHALLENGE")
      if (failNetwork) throw IOException("offline")
      if (challengeGenericPost404Mode) {
        return Response.error(404, """{"message":"Security endpoint not found"}""".toResponseBody("application/json".toMediaType()))
      }
      return buildChallengeResponse()
    }

    override suspend fun requestDeviceChallengeByPath(
      deviceId: String,
    ): Response<ActivationChallengeResponse> {
      challengeCalls.add("GET_DEVICE_CHALLENGE_PATH")
      if (failNetwork) throw IOException("offline")
      if (challengePath404Mode) {
        return Response.error(404, """{"message":"Security endpoint not found"}""".toResponseBody("application/json".toMediaType()))
      }
      return buildChallengeResponse()
    }

    override suspend fun requestActivationChallengeByPath(
      deviceId: String,
    ): Response<ActivationChallengeResponse> {
      challengeCalls.add("GET_ACTIVATION_CHALLENGE_PATH")
      if (failNetwork) throw IOException("offline")
      if (challengeActivationPath404Mode) {
        return Response.error(404, """{"message":"Security endpoint not found"}""".toResponseBody("application/json".toMediaType()))
      }
      return buildChallengeResponse()
    }

    override suspend fun requestActivationChallengeByQuery(
      deviceId: String,
    ): Response<ActivationChallengeResponse> {
      challengeCalls.add("GET_ACTIVATION_CHALLENGE_QUERY")
      if (failNetwork) throw IOException("offline")
      if (challengeQuery404Mode) {
        return Response.error(404, """{"message":"Security endpoint not found"}""".toResponseBody("application/json".toMediaType()))
      }
      return buildChallengeResponse()
    }

    var statusRoute404Mode = false
    var statusQuery404Mode = false
    var statusResource404Mode = false
    var statusPost404Mode = false
    var status404Body = """{"message":"Security endpoint not found"}"""
    var statusCalls = mutableListOf<String>()

    override suspend fun checkDeviceStatus(deviceId: String): Response<DeviceStatusResponse> {
      statusCalls.add("GET_PATH")
      if (failNetwork) throw IOException("offline")
      if (statusRoute404Mode) {
        return Response.error(
          404,
          status404Body.toResponseBody("application/json".toMediaType()),
        )
      }
      return Response.success(
        DeviceStatusResponse(
          deviceId = deviceId,
          status = if (revoked) "REVOKED" else deviceStatus,
          lastVerifiedAtEpochMs = nowMs,
          serverTimeEpochMs = nowMs,
          challengeId = embeddedStatusChallengeId,
          challenge = embeddedStatusChallenge,
          challengeExpiresAtEpochMs = embeddedStatusChallengeExpiresAt,
        ),
      )
    }

    override suspend fun checkDeviceStatusByQuery(deviceId: String): Response<DeviceStatusResponse> {
      statusCalls.add("GET_QUERY")
      if (failNetwork) throw IOException("offline")
      if (statusQuery404Mode) {
        return Response.error(
          404,
          status404Body.toResponseBody("application/json".toMediaType()),
        )
      }
      return Response.success(
        DeviceStatusResponse(
          deviceId = deviceId,
          status = if (revoked) "REVOKED" else deviceStatus,
          lastVerifiedAtEpochMs = nowMs,
          serverTimeEpochMs = nowMs,
        ),
      )
    }

    override suspend fun checkDeviceStatusByResource(deviceId: String): Response<DeviceStatusResponse> {
      statusCalls.add("GET_RESOURCE")
      if (failNetwork) throw IOException("offline")
      if (statusResource404Mode) {
        return Response.error(
          404,
          status404Body.toResponseBody("application/json".toMediaType()),
        )
      }
      return Response.success(
        DeviceStatusResponse(
          deviceId = deviceId,
          status = if (revoked) "REVOKED" else deviceStatus,
          lastVerifiedAtEpochMs = nowMs,
          serverTimeEpochMs = nowMs,
        ),
      )
    }

    override suspend fun checkDeviceStatusPost(request: DeviceStatusRequest): Response<DeviceStatusResponse> {
      statusCalls.add("POST_STATUS")
      if (failNetwork) throw IOException("offline")
      if (statusPost404Mode) {
        return Response.error(
          404,
          status404Body.toResponseBody("application/json".toMediaType()),
        )
      }
      return Response.success(
        DeviceStatusResponse(
          deviceId = request.deviceId,
          status = if (revoked) "REVOKED" else deviceStatus,
          lastVerifiedAtEpochMs = nowMs,
          serverTimeEpochMs = nowMs,
        ),
      )
    }

    override suspend fun issueSecurityKey(request: SecurityKeyIssueRequest): Response<SecurityKeyResponse> {
      if (failNetwork) throw IOException("offline")
      return Response.success(
        SecurityKeyResponse(
          keyId = nextKeyId,
          securityKey = nextKey,
          keyHashSha256 = CryptoUtils.sha256Hex(nextKey),
          issuedAtEpochMs = nowMs,
          expiresAtEpochMs = nowMs + nextTtlMs,
          ttlSeconds = 300L,
          alreadyUsed = returnAlreadyUsed,
        ),
      )
    }

    override suspend fun renewSecurityKey(request: SecurityKeyRenewRequest): Response<SecurityKeyResponse> {
      if (failNetwork) throw IOException("offline")
      return Response.success(
        SecurityKeyResponse(
          keyId = nextKeyId,
          securityKey = nextKey,
          keyHashSha256 = CryptoUtils.sha256Hex(nextKey),
          issuedAtEpochMs = nowMs,
          expiresAtEpochMs = nowMs + nextTtlMs,
          ttlSeconds = 300L,
          alreadyUsed = returnAlreadyUsed,
        ),
      )
    }

    override suspend fun authenticateDevice(request: DeviceAuthenticateRequest): Response<DeviceAuthenticateResponse> {
      if (failNetwork) throw IOException("offline")
      return Response.success(
        DeviceAuthenticateResponse(
          authenticated = !revoked,
          status = if (revoked) "REVOKED" else "ACTIVE",
          verifiedAtEpochMs = nowMs,
        ),
      )
    }

    override suspend fun checkDeviceRevocation(deviceId: String): Response<DeviceRevocationResponse> {
      if (failNetwork) throw IOException("offline")
      return Response.success(
        DeviceRevocationResponse(
          deviceId = deviceId,
          revoked = revoked,
          reason = if (revoked) "Revoked by Admin" else null,
        ),
      )
    }

    override suspend fun checkDeviceRevocationByQuery(deviceId: String): Response<DeviceRevocationResponse> =
      checkDeviceRevocation(deviceId)

    override suspend fun checkDeviceRevocationPost(request: DeviceStatusRequest): Response<DeviceRevocationResponse> =
      checkDeviceRevocation(request.deviceId)

    override suspend fun renewDevice(request: DeviceRenewRequest): Response<DeviceActivateResponse> {
      if (failNetwork) throw IOException("offline")
      return Response.success(
        DeviceActivateResponse(
          status = "ACTIVE",
          sessionToken = "tok-renewed",
          verifiedAtEpochMs = nowMs,
        ),
      )
    }

    override suspend fun unregisterDevice(request: DeviceUnregisterRequest): Response<GenericStatusResponse> {
      return Response.success(GenericStatusResponse(success = true, status = "UNREGISTERED"))
    }

    var lastVerifiedChallengeRequest: BrowserAuthVerifyRequest? = null
    override suspend fun fetchPendingBrowserChallenge(deviceId: String): Response<PendingBrowserChallengeResponse> {
      if (failNetwork) throw IOException("offline")
      return Response.success(
        PendingBrowserChallengeResponse(
          hasPending = true,
          challengeId = "ch_pending_01",
          nonce = "nonce1234567890",
          origin = "https://ronova.cyou",
          browserLabel = "Chrome Desktop",
          issuedAtEpochMs = nowMs,
          expiresAtEpochMs = nowMs + 180_000L,
        ),
      )
    }

    override suspend fun verifyBrowserAuth(request: BrowserAuthVerifyRequest): Response<BrowserAuthVerifyResponse> {
      if (failNetwork) throw IOException("offline")
      lastVerifiedChallengeRequest = request
      return Response.success(
        BrowserAuthVerifyResponse(
          approved = true,
          sessionId = "sess_admin_01",
          browserLabel = "Chrome Desktop",
          verifiedAtEpochMs = nowMs,
        ),
      )
    }
  }

  private fun createRepo(api: FakeBackendApi, nowProvider: () -> Long = { api.nowMs }): Pair<RealSecurityRepository, InMemorySecureStorage> {
    val storage = InMemorySecureStorage()
    val keys = InMemoryKeyIdentityProvider()
    val repo = RealSecurityRepository(
      keyIdentityProvider = keys,
      secureStorage = storage,
      apiServiceFactory = { api },
      rootEvaluator = { RootCheckResult(false, emptyList(), nowProvider()) },
      clock = nowProvider,
    )
    return repo to storage
  }

  @Test
  fun activationKeyValidationRejectsMalformedInput() {
    assertFalse(CryptoUtils.isValidActivationKeyFormat("123"))
    assertFalse(CryptoUtils.isValidActivationKeyFormat("short key"))
    assertTrue(CryptoUtils.isValidActivationKeyFormat("RNV-ACT-7K9M-2PXA"))
  }

  @Test
  fun httpsUrlValidationRejectsCleartextHttp() {
    assertNull(ApiClientFactory.validateAndNormalizeHttpsBaseUrl("http://ronova.cyou/api/"))
    assertNull(ApiClientFactory.validateAndNormalizeHttpsBaseUrl("ftp://ronova.cyou/"))
    assertEquals(
      "https://ronova.cyou/api/v1/security/",
      ApiClientFactory.validateAndNormalizeHttpsBaseUrl("https://ronova.cyou/api/v1/security"),
    )
  }

  @Test
  fun firstTimeRegistrationAndApprovalTransition() = runTest {
    val api = FakeBackendApi()
    val (repo, _) = createRepo(api)

    val badResult = repo.registerDevice("RNV-ACT-BAD0-0000", "Pixel Test")
    assertTrue(badResult is SecurityResult.Failure)
    assertEquals(SecurityError.INVALID_ACTIVATION_KEY, (badResult as SecurityResult.Failure).error)

    val regResult = repo.registerDevice("RNV-ACT-GOOD-1234", "Pixel Test")
    assertTrue(regResult is SecurityResult.Success)
    assertEquals(DeviceStatus.PENDING_APPROVAL, (regResult as SecurityResult.Success).data.status)

    // Pending device cannot bypass approval to activate
    val blockedPending = repo.activateDevice()
    assertTrue(blockedPending is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_PENDING_APPROVAL, (blockedPending as SecurityResult.Failure).error)

    // Admin approves device -> status check sets APPROVED (not yet ACTIVE)
    api.deviceStatus = "APPROVED"
    val approvedCheck = repo.checkDeviceStatus()
    assertTrue(approvedCheck is SecurityResult.Success)
    assertEquals(DeviceStatus.APPROVED, (approvedCheck as SecurityResult.Success).data.status)
    assertFalse((approvedCheck).data.activationHandshakeCompleted)

    // Signed activation handshake completes only when backend returns ACTIVATED/ACTIVE
    api.deviceStatus = "ACTIVATED"
    val actResult = repo.activateDevice()
    assertTrue(actResult is SecurityResult.Success)
    assertEquals(DeviceStatus.ACTIVE, (actResult as SecurityResult.Success).data.status)
    assertTrue(actResult.data.activationHandshakeCompleted)
  }

  @Test
  fun keyIssuanceFiveMinuteExpiryAndReusePrevention() = runTest {
    val api = FakeBackendApi()
    val (repo, _) = createRepo(api)
    api.registerStatus = "ACTIVE"
    api.deviceStatus = "ACTIVE"
    repo.registerDevice("RNV-ACT-GOOD-1234", "Pixel Test")

    val issued = repo.issueSecurityKey(biometricVerified = true)
    assertTrue(issued is SecurityResult.Success)
    val key = (issued as SecurityResult.Success).data
    assertEquals(300L, key.remainingSeconds(api.nowMs))
    assertFalse(key.isExpired(api.nowMs + 299_000L))
    assertTrue(key.isExpired(api.nowMs + 300_000L))

    // Attempting to reuse the same key hash must fail
    val reused = repo.renewSecurityKey(biometricVerified = true)
    assertTrue(reused is SecurityResult.Failure)
    assertEquals(SecurityError.SECURITY_KEY_ALREADY_USED, (reused as SecurityResult.Failure).error)

    // Issuing a fresh key succeeds
    api.nextKey = "RNV-SEC-99ZZ-4MNP-11QK"
    api.nextKeyId = "key-2"
    val renewed = repo.renewSecurityKey(biometricVerified = true)
    assertTrue(renewed is SecurityResult.Success)
    assertEquals("RNV-SEC-99ZZ-4MNP-11QK", (renewed as SecurityResult.Success).data.keyValue)
  }

  @Test
  fun expiredKeyFromBackendIsRejected() = runTest {
    val api = FakeBackendApi()
    val (repo, _) = createRepo(api)
    api.registerStatus = "ACTIVE"
    repo.registerDevice("RNV-ACT-GOOD-1234", "Pixel Test")

    api.nextTtlMs = -1000L
    val result = repo.issueSecurityKey(biometricVerified = true)
    assertTrue(result is SecurityResult.Failure)
    assertEquals(SecurityError.SECURITY_KEY_EXPIRED, (result as SecurityResult.Failure).error)
  }

  @Test
  fun offlineBackendBlocksKeyGeneration() = runTest {
    val api = FakeBackendApi()
    val (repo, _) = createRepo(api)
    api.registerStatus = "ACTIVE"
    repo.registerDevice("RNV-ACT-GOOD-1234", "Pixel Test")

    api.failNetwork = true
    val result = repo.issueSecurityKey(biometricVerified = true)
    assertTrue(result is SecurityResult.Failure)
    assertEquals(SecurityError.BACKEND_CONNECTION_FAILED, (result as SecurityResult.Failure).error)
  }

  @Test
  fun revocationLocksDeviceAndClearsCurrentKey() = runTest {
    val api = FakeBackendApi()
    val (repo, storage) = createRepo(api)
    api.registerStatus = "ACTIVE"
    repo.registerDevice("RNV-ACT-GOOD-1234", "Pixel Test")
    repo.issueSecurityKey(biometricVerified = true)
    assertNotNull(storage.loadCurrentKey())

    api.revoked = true
    val check = repo.checkDeviceRevocation()
    assertTrue(check is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_REVOKED, (check as SecurityResult.Failure).error)
    assertNull(storage.loadCurrentKey())
    assertEquals(DeviceStatus.REVOKED, storage.loadDeviceIdentity()?.status)
  }

  @Test
  fun browserChallengeParserAcceptsTrustedLinksAndBlocksUntrustedOrigins() {
    val now = 1_700_000_000_000L
    val appLink = "https://ronova.cyou/admin/auth?challenge_id=ch_abc123&nonce=xyz987654321&origin=https%3A%2F%2Fronova.cyou&browser=Firefox&exp=${now + 120_000L}"
    val parsedAppLink = BrowserChallengeParser.parse(appLink, ChallengeSource.APP_LINK, nowEpochMs = now)
    assertNotNull(parsedAppLink)
    assertEquals("ch_abc123", parsedAppLink?.challengeId)
    assertEquals("https://ronova.cyou", parsedAppLink?.origin)
    assertEquals("Firefox", parsedAppLink?.browserLabel)

    val customScheme = "ronovasec://auth?cid=ch_custom1&nonce=abc123456789&origin=https%3A%2F%2Fronova.cyou"
    assertNotNull(BrowserChallengeParser.parse(customScheme, ChallengeSource.APP_LINK, nowEpochMs = now))

    val jsonQr = """{"challenge_id":"ch_qr_99","nonce":"qrnonce123456","origin":"https://ronova.cyou","browser":"Edge","expires_at":${now + 90_000L}}"""
    assertNotNull(BrowserChallengeParser.parse(jsonQr, ChallengeSource.QR_CODE, nowEpochMs = now))

    // Reject untrusted host and cleartext http
    val evilHost = "https://evil.example/admin/auth?challenge_id=ch_evil&nonce=nonce123456"
    assertNull(BrowserChallengeParser.parse(evilHost, ChallengeSource.APP_LINK, nowEpochMs = now))
    val cleartext = "http://ronova.cyou/admin/auth?challenge_id=ch_http&nonce=nonce123456"
    assertNull(BrowserChallengeParser.parse(cleartext, ChallengeSource.APP_LINK, nowEpochMs = now))
  }

  @Test
  fun browserChallengeApprovalSignsPayloadAndBlocksReplayAndExpiry() = runTest {
    val api = FakeBackendApi()
    val (repo, storage) = createRepo(api)
    api.registerStatus = "ACTIVE"
    repo.registerDevice("RNV-ACT-GOOD-1234", "Pixel Admin")

    val challengeResult = repo.fetchPendingBrowserChallenge()
    assertTrue(challengeResult is SecurityResult.Success)
    val challenge = (challengeResult as SecurityResult.Success).data!!

    val approved = repo.approveBrowserChallenge(challenge, biometricVerified = true)
    assertTrue(approved is SecurityResult.Success)
    assertNotNull(api.lastVerifiedChallengeRequest?.signature)
    assertEquals(true, api.lastVerifiedChallengeRequest?.biometricVerified)

    // Replay of the exact same challenge must be blocked locally
    val replay = repo.approveBrowserChallenge(challenge, biometricVerified = true)
    assertTrue(replay is SecurityResult.Failure)
    assertEquals(SecurityError.CHALLENGE_ALREADY_USED, (replay as SecurityResult.Failure).error)

    // Expired challenge must be blocked
    val expiredChallenge = challenge.copy(
      challengeId = "ch_exp_1",
      nonce = "expnonce123456",
      expiresAtEpochMs = api.nowMs - 1000L,
    )
    val expiredResult = repo.approveBrowserChallenge(expiredChallenge, biometricVerified = true)
    assertTrue(expiredResult is SecurityResult.Failure)
    assertEquals(SecurityError.CHALLENGE_EXPIRED, (expiredResult as SecurityResult.Failure).error)

    // Identity persists across simulated app restart (new repository reading same encrypted vault)
    val restartedRepo = RealSecurityRepository(
      keyIdentityProvider = InMemoryKeyIdentityProvider().apply { ensureIdentityExists() },
      secureStorage = storage,
      apiServiceFactory = { api },
      rootEvaluator = { RootCheckResult(false, emptyList(), api.nowMs) },
      clock = { api.nowMs },
    )
    assertEquals(DeviceStatus.ACTIVE, restartedRepo.loadStoredIdentity()?.status)
  }

  @Test
  fun interceptorOmitsStaleBearerTokenOnRegisterButKeepsItOnAuthenticatedRoutes() {
    val keys = InMemoryKeyIdentityProvider().apply { ensureIdentityExists() }
    val interceptor = RequestSigningInterceptor(
      keyIdentityProvider = keys,
      sessionTokenProvider = { "stale-old-token" },
      deviceIdProvider = { "adev_200c4113d9220e57" },
    )

    var capturedRegister: Request? = null
    val registerChain = fakeChain(
      Request.Builder().url("https://ronova.cyou/api/v1/security/devices/register").build(),
    ) { req -> capturedRegister = req }
    interceptor.intercept(registerChain)
    assertNull(capturedRegister?.header("Authorization"))
    assertEquals("RNV-DEV-AABBCC112233", capturedRegister?.header("X-Device-Id"))
    assertNotNull(capturedRegister?.header("X-Signature"))
    assertEquals("SHA256withECDSA", capturedRegister?.header("X-Signature-Alg"))

    var capturedStatus: Request? = null
    val statusChain = fakeChain(
      Request.Builder().url("https://ronova.cyou/api/v1/security/devices/adev_200c4113d9220e57/status").build(),
    ) { req -> capturedStatus = req }
    interceptor.intercept(statusChain)
    assertEquals("Bearer stale-old-token", capturedStatus?.header("Authorization"))
    assertEquals("adev_200c4113d9220e57", capturedStatus?.header("X-Device-Id"))

    var capturedChallenge: Request? = null
    val challengeChain = fakeChain(
      Request.Builder().url("https://ronova.cyou/api/v1/security/devices/activation-challenge").build(),
    ) { req -> capturedChallenge = req }
    interceptor.intercept(challengeChain)
    assertEquals("adev_200c4113d9220e57", capturedChallenge?.header("X-Device-Id"))
  }

  @Test
  fun apiErrorMapperReportsActivationDeviceNotFoundWithRouteContext() {
    val raw404 = okhttp3.Response.Builder()
      .request(Request.Builder().url("https://ronova.cyou/api/v1/security/devices/activation-challenge").build())
      .protocol(Protocol.HTTP_1_1)
      .code(404)
      .message("Not Found")
      .build()
    val activation404 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(
        """{"message":"Device not found."}""".toResponseBody("application/json".toMediaType()),
        raw404,
      ),
      fallback = SecurityError.DEVICE_ACTIVATION_FAILED,
    )
    assertEquals(SecurityError.DEVICE_ACTIVATION_FAILED, activation404.error)
    assertEquals(
      "Device not found. (GET /api/v1/security/devices/activation-challenge)",
      activation404.detail,
    )
  }

  @Test
  fun apiErrorMapperDistinguishes401RegistrationAndSessionErrors() {
    val generic401Register = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(401, "".toResponseBody("text/plain".toMediaType())),
      fallback = SecurityError.DEVICE_REGISTRATION_FAILED,
    )
    assertEquals(SecurityError.UNAUTHORIZED_REQUEST, generic401Register.error)

    val expiredKey401 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(
        401,
        """{"code":"expired_activation_key","message":"Activation key has expired"}"""
          .toResponseBody("application/json".toMediaType()),
      ),
      fallback = SecurityError.DEVICE_REGISTRATION_FAILED,
    )
    assertEquals(SecurityError.EXPIRED_ACTIVATION_KEY, expiredKey401.error)

    val invalidKey401 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(
        401,
        """{"code":"invalid_activation_key","message":"Activation key invalid"}"""
          .toResponseBody("application/json".toMediaType()),
      ),
      fallback = SecurityError.DEVICE_REGISTRATION_FAILED,
    )
    assertEquals(SecurityError.INVALID_ACTIVATION_KEY, invalidKey401.error)

    val usedKey409 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(409, "{}".toResponseBody("application/json".toMediaType())),
      fallback = SecurityError.DEVICE_REGISTRATION_FAILED,
    )
    assertEquals(SecurityError.ACTIVATION_KEY_ALREADY_USED, usedKey409.error)

    val expiredKey410 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(410, "{}".toResponseBody("application/json".toMediaType())),
      fallback = SecurityError.DEVICE_REGISTRATION_FAILED,
    )
    assertEquals(SecurityError.EXPIRED_ACTIVATION_KEY, expiredKey410.error)

    val invalidSession401 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(
        401,
        """{"code":"invalid_session","message":"Session token invalid"}"""
          .toResponseBody("application/json".toMediaType()),
      ),
      fallback = SecurityError.BACKEND_CONNECTION_FAILED,
    )
    assertEquals(SecurityError.INVALID_SESSION, invalidSession401.error)

    val expiredSession401 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(
        401,
        """{"code":"session_expired","message":"Session expired"}"""
          .toResponseBody("application/json".toMediaType()),
      ),
      fallback = SecurityError.BACKEND_CONNECTION_FAILED,
    )
    assertEquals(SecurityError.SESSION_EXPIRED, expiredSession401.error)
  }

  @Test
  fun authenticatedCallRenewsSessionOnceOnHttp401AndRetries() = runTest {
    var issueAttempts = 0
    var authAttempts = 0
    val base = FakeBackendApi().apply {
      registerStatus = "ACTIVE"
      deviceStatus = "ACTIVE"
    }
    val api = object : SecurityApiService by base {
      override suspend fun issueSecurityKey(request: SecurityKeyIssueRequest): Response<SecurityKeyResponse> {
        issueAttempts++
        return if (issueAttempts == 1) {
          Response.error(
            401,
            """{"code":"session_expired","message":"Session expired"}"""
              .toResponseBody("application/json".toMediaType()),
          )
        } else {
          base.issueSecurityKey(request)
        }
      }

      override suspend fun authenticateDevice(request: DeviceAuthenticateRequest): Response<DeviceAuthenticateResponse> {
        authAttempts++
        return Response.success(
          DeviceAuthenticateResponse(
            authenticated = true,
            status = "ACTIVE",
            sessionToken = "tok-refreshed-2",
            verifiedAtEpochMs = base.nowMs,
          ),
        )
      }
    }

    val storage = InMemorySecureStorage()
    val repo = RealSecurityRepository(
      keyIdentityProvider = InMemoryKeyIdentityProvider(),
      secureStorage = storage,
      apiServiceFactory = { api },
      rootEvaluator = { RootCheckResult(false, emptyList(), base.nowMs) },
      clock = { base.nowMs },
    )
    repo.registerDevice("ACT-D695-9K2P-H246", "realme RMX2103")
    val result = repo.issueSecurityKey(biometricVerified = true)
    assertTrue(result is SecurityResult.Success)
    assertEquals(1, authAttempts)
    assertEquals(2, issueAttempts)
    assertEquals("tok-refreshed-2", storage.loadSessionToken())
  }

  @Test
  fun failedSessionRenewalClearsOnlySessionTokenAndKeepsDeviceIdentity() = runTest {
    val base = FakeBackendApi().apply {
      registerStatus = "ACTIVE"
      deviceStatus = "ACTIVE"
    }
    val api = object : SecurityApiService by base {
      override suspend fun checkDeviceStatus(deviceId: String): Response<DeviceStatusResponse> {
        return Response.error(
          401,
          """{"code":"invalid_session","message":"Invalid session"}"""
            .toResponseBody("application/json".toMediaType()),
        )
      }

      override suspend fun authenticateDevice(request: DeviceAuthenticateRequest): Response<DeviceAuthenticateResponse> {
        return Response.error(
          401,
          """{"code":"invalid_session","message":"Invalid session"}"""
            .toResponseBody("application/json".toMediaType()),
        )
      }
    }

    val storage = InMemorySecureStorage()
    val repo = RealSecurityRepository(
      keyIdentityProvider = InMemoryKeyIdentityProvider(),
      secureStorage = storage,
      apiServiceFactory = { api },
      rootEvaluator = { RootCheckResult(false, emptyList(), base.nowMs) },
      clock = { base.nowMs },
    )
    repo.registerDevice("ACT-D695-9K2P-H246", "realme RMX2103")
    assertNotNull(storage.loadSessionToken())

    val statusResult = repo.checkDeviceStatus()
    assertTrue(statusResult is SecurityResult.Failure)
    assertEquals(SecurityError.INVALID_SESSION, (statusResult as SecurityResult.Failure).error)
    assertNull(storage.loadSessionToken())
    assertNotNull(storage.loadDeviceIdentity())
  }

  @Test
  fun flexibleAdaptersParseEnvelopeIsoTimestampTokenAliasAndIntBoolean() {
    val adapter = ApiClientFactory.moshi.adapter(DeviceRegisterResponse::class.java)
    val json = """
      {
        "data": {
          "status": "PENDING_APPROVAL",
          "token": "tok-alias-99",
          "session_expires_at": "2026-12-26T00:00:00Z",
          "require_root_check": 1
        }
      }
    """.trimIndent()
    val parsed = adapter.fromJson(json)
    assertNotNull(parsed)
    assertEquals("", parsed?.deviceId)
    assertEquals("PENDING_APPROVAL", parsed?.status)
    assertEquals("tok-alias-99", parsed?.sessionToken)
    assertNotNull(parsed?.sessionExpiresAtEpochMs)
    assertTrue((parsed?.sessionExpiresAtEpochMs ?: 0L) > 1_700_000_000_000L)
    assertTrue(parsed?.requireRootCheck == true)
  }

  @Test
  fun flexibleAdaptersNormalizeEpochSecondsAndCamelCaseSecurityKey() {
    val adapter = ApiClientFactory.moshi.adapter(SecurityKeyResponse::class.java)
    val json = """
      {
        "keyId": "k-camel-1",
        "securityKey": "RNV-SEC-1234-ABCD-5678",
        "issuedAt": 1798192869,
        "expiresAt": 1798193169,
        "ttlSeconds": "300"
      }
    """.trimIndent()
    val parsed = adapter.fromJson(json)
    assertNotNull(parsed)
    assertEquals("k-camel-1", parsed?.keyId)
    assertEquals("RNV-SEC-1234-ABCD-5678", parsed?.securityKey)
    assertEquals(1_798_192_869_000L, parsed?.issuedAtEpochMs)
    assertEquals(1_798_193_169_000L, parsed?.expiresAtEpochMs)
    assertEquals(300L, parsed?.ttlSeconds)
  }

  @Test
  fun apiErrorMapperReportsSpecificJsonAndConnectExceptionCauses() {
    val jsonError = ApiErrorMapper.mapException(JsonDataException("Expected string"))
    assertEquals(SecurityError.BACKEND_CONNECTION_FAILED, jsonError.error)
    assertTrue(jsonError.detail?.contains("JsonDataException") == true)

    val connectError = ApiErrorMapper.mapException(ConnectException("failed"))
    assertEquals(SecurityError.BACKEND_CONNECTION_FAILED, connectError.error)
    assertTrue(connectError.detail?.contains("Could not connect") == true)
  }

  @Test
  fun syncExistingRegistrationRecoversRegisteredDeviceFromStatusEndpoint() = runTest {
    val api = FakeBackendApi().apply { deviceStatus = "PENDING_APPROVAL" }
    val keys = InMemoryKeyIdentityProvider().apply { ensureIdentityExists() }
    val storage = InMemorySecureStorage()
    val repo = RealSecurityRepository(
      keyIdentityProvider = keys,
      secureStorage = storage,
      apiServiceFactory = { api },
      rootEvaluator = { RootCheckResult(false, emptyList(), api.nowMs) },
      clock = { api.nowMs },
    )
    assertNull(storage.loadDeviceIdentity())

    val recovered = repo.syncExistingRegistration()
    assertTrue(recovered is SecurityResult.Success)
    assertEquals(DeviceStatus.PENDING_APPROVAL, (recovered as SecurityResult.Success).data.status)
    assertEquals(DeviceStatus.PENDING_APPROVAL, storage.loadDeviceIdentity()?.status)
  }

  @Test
  fun checkDeviceStatusFallsBackToQueryAndPostOnRouter404ButNotOnDeviceNotFound() = runTest {
    val api = FakeBackendApi().apply {
      statusRoute404Mode = true
      deviceStatus = "APPROVED"
    }
    val (repo, storage) = createRepo(api)
    repo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")

    // Falls back to GET devices/status?device_id=...
    val viaQuery = repo.checkDeviceStatus()
    assertTrue(viaQuery is SecurityResult.Success)
    assertEquals(DeviceStatus.APPROVED, (viaQuery as SecurityResult.Success).data.status)
    assertEquals(listOf("GET_PATH", "GET_QUERY"), api.statusCalls)

    // Falls back to POST devices/status when GET routes all return 404
    api.statusCalls.clear()
    api.statusQuery404Mode = true
    api.statusResource404Mode = true
    val viaPost = repo.checkDeviceStatus()
    assertTrue(viaPost is SecurityResult.Success)
    assertEquals(listOf("GET_PATH", "GET_QUERY", "GET_RESOURCE", "POST_STATUS"), api.statusCalls)

    // Stops immediately if 404 indicates missing device record (not missing route)
    api.statusCalls.clear()
    api.status404Body = """{"code":"device_not_found","message":"Device not found"}"""
    val deviceMissing = repo.checkDeviceStatus()
    assertTrue(deviceMissing is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_REGISTRATION_FAILED, (deviceMissing as SecurityResult.Failure).error)
    assertEquals(listOf("GET_PATH"), api.statusCalls)
    assertNotNull(storage.loadDeviceIdentity())
  }

  @Test
  fun checkDeviceStatusAll404ReturnsEndpointNotFoundAndPreservesIdentity() = runTest {
    val api = FakeBackendApi().apply {
      statusRoute404Mode = true
      statusQuery404Mode = true
      statusResource404Mode = true
      statusPost404Mode = true
    }
    val (repo, storage) = createRepo(api)
    val reg = repo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")
    val deviceId = (reg as SecurityResult.Success).data.deviceId

    val res = repo.checkDeviceStatus()
    assertTrue(res is SecurityResult.Failure)
    assertEquals(SecurityError.ENDPOINT_NOT_FOUND, (res as SecurityResult.Failure).error)
    // Registration & Keystore identity must never be deleted on API failure
    assertEquals(deviceId, storage.loadDeviceIdentity()?.deviceId)
  }

  @Test
  fun approvalStatesRejectedAndActivationRequiredBehaveCorrectly() = runTest {
    val api = FakeBackendApi()
    val (repo, storage) = createRepo(api)
    repo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")

    api.deviceStatus = "REJECTED"
    val rejected = repo.checkDeviceStatus()
    assertTrue(rejected is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_REJECTED, (rejected as SecurityResult.Failure).error)
    assertEquals(DeviceStatus.REJECTED, storage.loadDeviceIdentity()?.status)

    val blockedRejected = repo.activateDevice()
    assertTrue(blockedRejected is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_REJECTED, (blockedRejected as SecurityResult.Failure).error)

    api.deviceStatus = "ACTIVATION_REQUIRED"
    val req = repo.checkDeviceStatus()
    assertTrue(req is SecurityResult.Success)
    assertEquals(DeviceStatus.ACTIVATION_REQUIRED, (req as SecurityResult.Success).data.status)
    assertFalse(req.data.activationHandshakeCompleted)
  }

  @Test
  fun activationHandshakeRejectsDeviceIdMismatchAndUnconfirmedStatus() = runTest {
    val base = FakeBackendApi().apply { deviceStatus = "ACTIVATED" }
    var mode = "mismatch"
    val api = object : SecurityApiService by base {
      override suspend fun activateDevice(request: DeviceActivateRequest): Response<DeviceActivateResponse> {
        return when (mode) {
          "mismatch" -> Response.success(
            DeviceActivateResponse(status = "ACTIVATED", deviceId = "WRONG-DEVICE"),
          )
          "unconfirmed_flag" -> Response.success(
            DeviceActivateResponse(status = "ACTIVATED", deviceId = request.deviceId, activated = false),
          )
          else -> Response.success(
            DeviceActivateResponse(status = "APPROVED", deviceId = request.deviceId),
          )
        }
      }
    }
    val storage = InMemorySecureStorage()
    val repo = RealSecurityRepository(
      keyIdentityProvider = InMemoryKeyIdentityProvider(),
      secureStorage = storage,
      apiServiceFactory = { api },
      rootEvaluator = { RootCheckResult(false, emptyList(), base.nowMs) },
      clock = { base.nowMs },
    )
    repo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")
    base.deviceStatus = "APPROVED"
    repo.checkDeviceStatus()

    val r1 = repo.activateDevice()
    assertTrue(r1 is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_ACTIVATION_FAILED, (r1 as SecurityResult.Failure).error)
    assertFalse(storage.loadDeviceIdentity()?.activationHandshakeCompleted == true)

    mode = "unconfirmed_flag"
    val r2 = repo.activateDevice()
    assertTrue(r2 is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_ACTIVATION_FAILED, (r2 as SecurityResult.Failure).error)

    mode = "still_approved"
    val r3 = repo.activateDevice()
    assertTrue(r3 is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_ACTIVATION_FAILED, (r3 as SecurityResult.Failure).error)
  }

  @Test
  fun apiErrorMapperMapsPrdHttpCodes404_403_409_429_500() {
    val err404 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(404, """{"message":"Security endpoint not found: GET /api/v1/security/devices/id/status"}""".toResponseBody("application/json".toMediaType())),
      fallback = SecurityError.ENDPOINT_NOT_FOUND,
    )
    assertEquals(SecurityError.ENDPOINT_NOT_FOUND, err404.error)

    val err403Act = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(403, "{}".toResponseBody("application/json".toMediaType())),
      fallback = SecurityError.DEVICE_ACTIVATION_FAILED,
    )
    assertEquals(SecurityError.DEVICE_REJECTED, err403Act.error)

    val err409Status = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(409, "{}".toResponseBody("application/json".toMediaType())),
      fallback = SecurityError.ENDPOINT_NOT_FOUND,
    )
    assertEquals(SecurityError.REGISTRATION_CONFLICT, err409Status.error)

    val raw429 = okhttp3.Response.Builder()
      .request(Request.Builder().url("https://ronova.cyou/api/v1/security/devices/status").build())
      .protocol(Protocol.HTTP_1_1)
      .code(429)
      .message("Too Many Requests")
      .header("Retry-After", "60")
      .build()
    val err429 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>("{}".toResponseBody("application/json".toMediaType()), raw429),
      fallback = SecurityError.ENDPOINT_NOT_FOUND,
    )
    assertEquals(SecurityError.RATE_LIMITED, err429.error)
    assertTrue(err429.detail?.contains("60") == true)

    val err500 = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(500, "{}".toResponseBody("application/json".toMediaType())),
      fallback = SecurityError.ENDPOINT_NOT_FOUND,
    )
    assertEquals(SecurityError.SERVER_ERROR, err500.error)
  }

  @Test
  fun activationHandshakeRequestsChallengeSendsRequiredFieldsAndSerializesContractKeys() = runTest {
    val api = FakeBackendApi().apply {
      registerStatus = "APPROVED"
      deviceStatus = "ACTIVATED"
    }
    val (repo, storage) = createRepo(api)
    repo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")

    val result = repo.activateDevice()
    assertTrue(result is SecurityResult.Success)
    assertEquals(DeviceStatus.ACTIVE, (result as SecurityResult.Success).data.status)
    assertTrue(result.data.activationHandshakeCompleted)

    val req = api.lastActivateRequest
    assertNotNull(req)
    assertEquals(listOf("POST_ACTIVATION_CHALLENGE"), api.challengeCalls)
    assertEquals("ch_act_1", req?.challengeId)
    assertEquals("nonce_act_1", req?.challenge)
    assertEquals(api.nowMs, req?.timestampEpochMs)
    assertTrue(!req?.signature.isNullOrBlank())
    assertEquals(storage.loadDeviceIdentity()?.publicKeyFingerprint, req?.keyFingerprint)

    val json = ApiClientFactory.moshi.adapter(DeviceActivateRequest::class.java).toJson(req!!)
    assertTrue(json.contains("\"deviceId\""))
    assertTrue(json.contains("\"challengeId\""))
    assertTrue(json.contains("\"challenge\""))
    assertTrue(json.contains("\"timestamp\""))
    assertTrue(json.contains("\"signature\""))
    assertTrue(json.contains("\"keyFingerprint\""))

    // Stored pending challenge cleared after confirmed activation
    assertNull(storage.loadDeviceIdentity()?.pendingActivationChallengeId)
    assertNull(storage.loadDeviceIdentity()?.pendingActivationChallenge)
  }

  @Test
  fun activationHandshakeFallsBackAcrossChallengeRoutesAndUsesEmbeddedStatusChallenge() = runTest {
    val api = FakeBackendApi().apply {
      registerStatus = "APPROVED"
      deviceStatus = "ACTIVATED"
      challengeRoute404Mode = true
      challengeAltPost404Mode = true
    }
    val (repo, _) = createRepo(api)
    repo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")

    val viaFallback = repo.activateDevice()
    assertTrue(viaFallback is SecurityResult.Success)
    assertEquals(
      listOf("POST_ACTIVATION_CHALLENGE", "POST_ACTIVATE_CHALLENGE", "POST_DEVICES_CHALLENGE"),
      api.challengeCalls,
    )

    // When all challenge endpoints 404, refresh status and consume embedded challenge
    val api2 = FakeBackendApi().apply {
      registerStatus = "APPROVED"
      deviceStatus = "APPROVED"
      challengeRoute404Mode = true
      challengeAltPost404Mode = true
      challengeGenericPost404Mode = true
      challengePath404Mode = true
      challengeActivationPath404Mode = true
      challengeQuery404Mode = true
      embeddedStatusChallengeId = "ch_status_77"
      embeddedStatusChallenge = "nonce_status_77"
      embeddedStatusChallengeExpiresAt = nowMs + 60_000L
    }
    val (repo2, _) = createRepo(api2)
    repo2.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")
    api2.deviceStatus = "ACTIVATED"
    val viaStatus = repo2.activateDevice()
    assertTrue(viaStatus is SecurityResult.Success)
    assertEquals("ch_status_77", api2.lastActivateRequest?.challengeId)
    assertEquals("nonce_status_77", api2.lastActivateRequest?.challenge)
  }

  @Test
  fun activationHandshakeBlocksExpiredReplayedMismatchedAndMissingChallenges() = runTest {
    // Expired challenge
    val expiredApi = FakeBackendApi().apply {
      registerStatus = "APPROVED"
      deviceStatus = "ACTIVATED"
      challengeExpiresAtOverride = nowMs - 1000L
    }
    val (expiredRepo, _) = createRepo(expiredApi)
    expiredRepo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")
    val expiredRes = expiredRepo.activateDevice()
    assertTrue(expiredRes is SecurityResult.Failure)
    assertEquals(SecurityError.CHALLENGE_EXPIRED, (expiredRes as SecurityResult.Failure).error)
    assertEquals(0, expiredApi.activateCallCount)

    // Replayed challenge (same challengeId/value after a prior successful activation)
    val replayApi = FakeBackendApi().apply {
      registerStatus = "APPROVED"
      deviceStatus = "ACTIVATED"
      fixedChallengeId = "ch_fixed_1"
      fixedChallengeValue = "nonce_fixed_1"
    }
    val (replayRepo, _) = createRepo(replayApi)
    replayRepo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")
    assertTrue(replayRepo.activateDevice() is SecurityResult.Success)
    val replayed = replayRepo.activateDevice()
    assertTrue(replayed is SecurityResult.Failure)
    assertEquals(SecurityError.CHALLENGE_ALREADY_USED, (replayed as SecurityResult.Failure).error)
    assertEquals(1, replayApi.activateCallCount)

    // Mismatched deviceId in challenge response
    val mismatchApi = FakeBackendApi().apply {
      registerStatus = "APPROVED"
      deviceStatus = "ACTIVATED"
      challengeDeviceIdOverride = "OTHER-DEV-999"
    }
    val (mismatchRepo, _) = createRepo(mismatchApi)
    mismatchRepo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")
    val mismatched = mismatchRepo.activateDevice()
    assertTrue(mismatched is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_ACTIVATION_FAILED, (mismatched as SecurityResult.Failure).error)
    assertEquals(0, mismatchApi.activateCallCount)

    // Missing challenge when all endpoints 404 and status includes no challengeId
    val missingApi = FakeBackendApi().apply {
      registerStatus = "APPROVED"
      deviceStatus = "APPROVED"
      challengeRoute404Mode = true
      challengeAltPost404Mode = true
      challengeGenericPost404Mode = true
      challengePath404Mode = true
      challengeActivationPath404Mode = true
      challengeQuery404Mode = true
    }
    val (missingRepo, _) = createRepo(missingApi)
    missingRepo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")
    val missing = missingRepo.activateDevice()
    assertTrue(missing is SecurityResult.Failure)
    assertEquals(SecurityError.DEVICE_ACTIVATION_FAILED, (missing as SecurityResult.Failure).error)
    assertEquals(0, missingApi.activateCallCount)
  }

  @Test
  fun activationHandshakeRetriesSigningOnceOnTransientFailure() = runTest {
    val api = FakeBackendApi().apply {
      registerStatus = "APPROVED"
      deviceStatus = "ACTIVATED"
    }
    var signCalls = 0
    val baseKeys = InMemoryKeyIdentityProvider()
    val flakyKeys = object : KeyIdentityProvider by baseKeys {
      override fun signCanonicalString(canonical: String): String {
        signCalls++
        if (signCalls == 1) throw IllegalStateException("Transient TEE error")
        return baseKeys.signCanonicalString(canonical)
      }
    }
    val storage = InMemorySecureStorage()
    val repo = RealSecurityRepository(
      keyIdentityProvider = flakyKeys,
      secureStorage = storage,
      apiServiceFactory = { api },
      rootEvaluator = { RootCheckResult(false, emptyList(), api.nowMs) },
      clock = { api.nowMs },
    )
    repo.registerDevice("RNV-ACT-GOOD-1234", "realme RMX2103")
    val result = repo.activateDevice()
    assertTrue(result is SecurityResult.Success)
    assertEquals(2, signCalls)
  }

  @Test
  fun flexibleAdapterParsesActivationChallengeEnvelopeAndErrorMapperHandlesHandshakeErrors() {
    val adapter = ApiClientFactory.moshi.adapter(ActivationChallengeResponse::class.java)
    val json = """
      {
        "data": {
          "challengeId": "ch_env_42",
          "nonce": "nonce_env_42",
          "deviceId": "adev_43030ce15da66404",
          "expiresAt": "2026-12-26T00:00:00Z"
        }
      }
    """.trimIndent()
    val parsed = adapter.fromJson(json)
    assertNotNull(parsed)
    assertEquals("ch_env_42", parsed?.challengeId)
    assertEquals("nonce_env_42", parsed?.challenge)
    assertEquals("adev_43030ce15da66404", parsed?.deviceId)
    assertNotNull(parsed?.expiresAtEpochMs)

    val expiredChallengeErr = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(
        400,
        """{"code":"challenge_expired","message":"Activation challenge expired"}"""
          .toResponseBody("application/json".toMediaType()),
      ),
      fallback = SecurityError.DEVICE_ACTIVATION_FAILED,
    )
    assertEquals(SecurityError.CHALLENGE_EXPIRED, expiredChallengeErr.error)

    val replayedChallengeErr = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(
        409,
        """{"message":"Challenge already consumed"}"""
          .toResponseBody("application/json".toMediaType()),
      ),
      fallback = SecurityError.DEVICE_ACTIVATION_FAILED,
    )
    assertEquals(SecurityError.CHALLENGE_ALREADY_USED, replayedChallengeErr.error)

    val missingFieldsErr = ApiErrorMapper.mapHttpFailure(
      response = Response.error<Any>(
        400,
        """{"message":"challengeId, timestamp, and signature are required for activation handshake."}"""
          .toResponseBody("application/json".toMediaType()),
      ),
      fallback = SecurityError.DEVICE_ACTIVATION_FAILED,
    )
    assertEquals(SecurityError.DEVICE_ACTIVATION_FAILED, missingFieldsErr.error)
    assertEquals(
      "challengeId, timestamp, and signature are required for activation handshake.",
      missingFieldsErr.detail,
    )
  }

  private fun fakeChain(
    initialRequest: Request,
    onProceed: (Request) -> Unit,
  ): Interceptor.Chain {
    return object : Interceptor.Chain {
      override fun request(): Request = initialRequest
      override fun proceed(request: Request): okhttp3.Response {
        onProceed(request)
        return okhttp3.Response.Builder()
          .request(request)
          .protocol(Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body("{}".toResponseBody("application/json".toMediaType()))
          .build()
      }
      override fun connection() = null
      override fun call() = throw UnsupportedOperationException()
      override fun connectTimeoutMillis() = 15_000
      override fun withConnectTimeout(timeout: Int, unit: TimeUnit) = this
      override fun readTimeoutMillis() = 20_000
      override fun withReadTimeout(timeout: Int, unit: TimeUnit) = this
      override fun writeTimeoutMillis() = 20_000
      override fun withWriteTimeout(timeout: Int, unit: TimeUnit) = this
    }
  }
}
