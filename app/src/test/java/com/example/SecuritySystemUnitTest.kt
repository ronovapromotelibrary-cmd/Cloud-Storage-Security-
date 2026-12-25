package com.example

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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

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

    override suspend fun activateDevice(request: DeviceActivateRequest): Response<DeviceActivateResponse> {
      if (failNetwork) throw IOException("offline")
      return Response.success(
        DeviceActivateResponse(
          status = deviceStatus,
          sessionToken = "tok-active",
          verifiedAtEpochMs = nowMs,
        ),
      )
    }

    override suspend fun checkDeviceStatus(deviceId: String): Response<DeviceStatusResponse> {
      if (failNetwork) throw IOException("offline")
      return Response.success(
        DeviceStatusResponse(
          deviceId = deviceId,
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

    api.deviceStatus = "ACTIVE"
    val actResult = repo.activateDevice()
    assertTrue(actResult is SecurityResult.Success)
    assertEquals(DeviceStatus.ACTIVE, (actResult as SecurityResult.Success).data.status)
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
}
