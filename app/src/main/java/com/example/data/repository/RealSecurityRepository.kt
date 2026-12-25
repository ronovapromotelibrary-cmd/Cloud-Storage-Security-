package com.example.data.repository

import android.os.Build
import com.example.data.model.AppSettings
import com.example.data.model.BrowserAuthApproval
import com.example.data.model.BrowserAuthChallenge
import com.example.data.model.BrowserAuthVerifyRequest
import com.example.data.model.ChallengeSource
import com.example.data.model.DeviceActivateRequest
import com.example.data.model.DeviceAuthenticateRequest
import com.example.data.model.DeviceIdentity
import com.example.data.model.DeviceRegisterRequest
import com.example.data.model.DeviceRenewRequest
import com.example.data.model.DeviceStatus
import com.example.data.model.DeviceStatusRequest
import com.example.data.model.DeviceStatusResponse
import com.example.data.model.DeviceRevocationResponse
import com.example.data.model.DeviceUnregisterRequest
import com.example.data.model.RootCheckResult
import com.example.data.model.SecurityError
import com.example.data.model.SecurityKeyIssueRequest
import com.example.data.model.SecurityKeyRecord
import com.example.data.model.SecurityKeyRenewRequest
import com.example.data.model.SecurityKeyResponse
import com.example.data.model.SecurityResult
import com.example.data.network.ApiClientFactory
import com.example.data.network.ApiErrorMapper
import com.example.data.network.SecurityApiService
import com.example.data.network.SecurityEndpoints
import com.example.data.security.CryptoUtils
import com.example.data.security.KeyIdentityProvider
import com.example.data.security.RootDetector
import retrofit2.Response
import com.example.data.security.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class RealSecurityRepository(
  private val keyIdentityProvider: KeyIdentityProvider,
  private val secureStorage: SecureStorage,
  private val appVersion: String = "1.0",
  private val apiServiceFactory: (String) -> SecurityApiService = { baseUrl ->
    ApiClientFactory.createService(
      baseUrl = baseUrl,
      keyIdentityProvider = keyIdentityProvider,
      sessionTokenProvider = { secureStorage.loadSessionToken() },
    )
  },
  private val rootEvaluator: () -> RootCheckResult = { RootDetector.evaluate() },
  private val clock: () -> Long = { System.currentTimeMillis() },
) : SecurityRepository {

  private var cachedBaseUrl: String? = null
  private var cachedApiService: SecurityApiService? = null
  private val registrationInFlight = AtomicBoolean(false)

  private suspend fun getApiService(): SecurityResult<SecurityApiService> {
    val configuredUrl = secureStorage.getSettings().apiBaseUrl
    val normalized = ApiClientFactory.validateAndNormalizeHttpsBaseUrl(configuredUrl)
      ?: return SecurityResult.Failure(
        SecurityError.INVALID_ENDPOINT_URL,
        "Backend endpoint must use HTTPS.",
      )
    val existing = cachedApiService
    if (existing != null && cachedBaseUrl == normalized) {
      return SecurityResult.Success(existing)
    }
    return try {
      val service = apiServiceFactory(normalized)
      cachedBaseUrl = normalized
      cachedApiService = service
      SecurityResult.Success(service)
    } catch (e: Exception) {
      ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
    }
  }

  override fun observeSettings(): Flow<AppSettings> = secureStorage.observeSettings()

  override suspend fun getSettings(): AppSettings = secureStorage.getSettings()

  override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
    secureStorage.updateSettings(transform)
    cachedApiService = null
    cachedBaseUrl = null
  }

  override fun loadStoredIdentity(): DeviceIdentity? = secureStorage.loadDeviceIdentity()

  override fun loadStoredKey(): SecurityKeyRecord? = secureStorage.loadCurrentKey()

  override fun getUsedKeyCount(): Int = secureStorage.getUsedKeyCount()

  override fun evaluateRootIntegrity(): RootCheckResult = rootEvaluator()

  override suspend fun registerDevice(
    activationKey: String,
    deviceLabel: String,
  ): SecurityResult<DeviceIdentity> = withContext(Dispatchers.IO) {
    if (!registrationInFlight.compareAndSet(false, true)) {
      return@withContext SecurityResult.Failure(
        SecurityError.DEVICE_REGISTRATION_FAILED,
        "A registration request is already in progress.",
      )
    }
    try {
      val normalizedKey = CryptoUtils.normalizeActivationKey(activationKey)
      if (!CryptoUtils.isValidActivationKeyFormat(normalizedKey)) {
        return@withContext SecurityResult.Failure(
          SecurityError.INVALID_ACTIVATION_KEY,
          "Enter a valid one-time activation key generated from the Admin Panel.",
        )
      }

      val apiResult = getApiService()
      if (apiResult is SecurityResult.Failure) return@withContext apiResult
      val api = (apiResult as SecurityResult.Success).data

      val settings = secureStorage.getSettings()
      val rootCheck = if (settings.rootDetectionEnabled) evaluateRootIntegrity() else null
      val keyInfo = runCatching { keyIdentityProvider.ensureIdentityExists() }
        .getOrElse {
          return@withContext SecurityResult.Failure(
            SecurityError.DEVICE_REGISTRATION_FAILED,
            "Unable to create hardware-backed device identity.",
          )
        }

      val cleanLabel = deviceLabel.trim().ifBlank {
        "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim().ifBlank { "Android Device" }
      }

      val startMs = clock()
      val response = api.registerDevice(
        DeviceRegisterRequest(
          activationKey = normalizedKey,
          deviceId = keyInfo.deviceId,
          deviceName = cleanLabel,
          publicKeyBase64 = keyInfo.publicKeyBase64,
          publicKeyFingerprint = keyInfo.publicKeyFingerprint,
          keyAlgorithm = keyInfo.algorithm,
          keystoreBacking = keyInfo.keystoreBacking,
          osVersion = "Android ${Build.VERSION.RELEASE ?: "8+"}",
          apiLevel = Build.VERSION.SDK_INT,
          appVersion = appVersion,
          rootDetected = rootCheck?.isRooted ?: false,
        ),
      )
      val latency = (clock() - startMs).coerceAtLeast(1L)
      if (!response.isSuccessful) {
        return@withContext ApiErrorMapper.mapHttpFailure(
          response,
          fallback = SecurityError.DEVICE_REGISTRATION_FAILED,
        )
      }
      val body = response.body()
        ?: return@withContext SecurityResult.Failure(
          SecurityError.DEVICE_REGISTRATION_FAILED,
          "Empty registration response received from backend.",
        )

      val mappedStatus = parseDeviceStatus(body.status)
      val now = clock()
      val identity = DeviceIdentity(
        deviceId = body.deviceId.ifBlank { keyInfo.deviceId },
        deviceName = cleanLabel,
        publicKeyBase64 = keyInfo.publicKeyBase64,
        publicKeyFingerprint = keyInfo.publicKeyFingerprint,
        algorithm = keyInfo.algorithm,
        keystoreBacking = keyInfo.keystoreBacking,
        registeredAtEpochMs = now,
        androidVersion = "Android ${Build.VERSION.RELEASE ?: "8+"}",
        apiLevel = Build.VERSION.SDK_INT,
        status = mappedStatus,
        sessionExpiresAtEpochMs = body.sessionExpiresAtEpochMs,
        lastVerifiedAtEpochMs = if (mappedStatus == DeviceStatus.ACTIVE) now else null,
        lastSyncAtEpochMs = now,
        adminRootCheckRequired = body.requireRootCheck,
        activationHandshakeCompleted = false,
      )
      secureStorage.saveDeviceIdentity(identity)
      if (!body.sessionToken.isNullOrBlank()) {
        secureStorage.saveSessionToken(body.sessionToken)
      } else {
        secureStorage.saveSessionToken(null)
      }
      SecurityResult.Success(identity, latencyMs = latency)
    } catch (e: Exception) {
      ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
    } finally {
      registrationInFlight.set(false)
    }
  }

  override suspend fun syncExistingRegistration(): SecurityResult<DeviceIdentity> = withContext(Dispatchers.IO) {
    val keyInfo = keyIdentityProvider.getIdentityInfo()
      ?: return@withContext SecurityResult.Failure(
        SecurityError.DEVICE_REGISTRATION_FAILED,
        "No existing EC P-256 device identity found. Enter a fresh activation key to register.",
      )

    val apiResult = getApiService()
    if (apiResult is SecurityResult.Failure) return@withContext apiResult
    val api = (apiResult as SecurityResult.Success).data
    val startMs = clock()

    return@withContext try {
      val response = fetchStatusWithFallback(api, keyInfo.deviceId)
      val latency = (clock() - startMs).coerceAtLeast(1L)
      if (!response.isSuccessful) {
        return@withContext ApiErrorMapper.mapHttpFailure(
          response,
          fallback = SecurityError.ENDPOINT_NOT_FOUND,
        )
      }
      val body = response.body()
        ?: return@withContext SecurityResult.Failure(
          SecurityError.DEVICE_REGISTRATION_FAILED,
          "Backend returned no registration record for this device.",
        )
      if (body.deviceId.isNotBlank() && body.deviceId != keyInfo.deviceId) {
        return@withContext SecurityResult.Failure(
          SecurityError.DEVICE_ACTIVATION_FAILED,
          "Backend returned a mismatched Device ID.",
        )
      }
      val mappedStatus = parseDeviceStatus(body.status)
      if (mappedStatus == DeviceStatus.UNREGISTERED) {
        return@withContext SecurityResult.Failure(
          SecurityError.DEVICE_REGISTRATION_FAILED,
          "This device is not registered yet. Enter a fresh activation key.",
        )
      }
      val now = clock()
      val label = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim().ifBlank { "Android Device" }
      val recovered = DeviceIdentity(
        deviceId = body.deviceId.ifBlank { keyInfo.deviceId },
        deviceName = label,
        publicKeyBase64 = keyInfo.publicKeyBase64,
        publicKeyFingerprint = keyInfo.publicKeyFingerprint,
        algorithm = keyInfo.algorithm,
        keystoreBacking = keyInfo.keystoreBacking,
        registeredAtEpochMs = now,
        androidVersion = "Android ${Build.VERSION.RELEASE ?: "8+"}",
        apiLevel = Build.VERSION.SDK_INT,
        status = mappedStatus,
        sessionExpiresAtEpochMs = body.sessionExpiresAtEpochMs,
        lastVerifiedAtEpochMs = body.lastVerifiedAtEpochMs,
        lastSyncAtEpochMs = now,
        adminRootCheckRequired = body.requireRootCheck,
        activationHandshakeCompleted = mappedStatus == DeviceStatus.ACTIVE && body.lastVerifiedAtEpochMs != null,
      )
      secureStorage.saveDeviceIdentity(recovered)
      when (mappedStatus) {
        DeviceStatus.REVOKED -> SecurityResult.Failure(
          SecurityError.DEVICE_REVOKED,
          body.revokedReason ?: body.message ?: "This device has been revoked from the Admin Panel.",
        )
        DeviceStatus.REJECTED -> SecurityResult.Failure(
          SecurityError.DEVICE_REJECTED,
          body.rejectedReason ?: body.message ?: "Device approval was rejected in the Admin Panel.",
        )
        else -> SecurityResult.Success(recovered, latencyMs = latency)
      }
    } catch (e: Exception) {
      ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
    }
  }

  override suspend fun activateDevice(): SecurityResult<DeviceIdentity> = withContext(Dispatchers.IO) {
    val current = secureStorage.loadDeviceIdentity()
      ?: return@withContext SecurityResult.Failure(SecurityError.DEVICE_REGISTRATION_FAILED)

    // Never bypass Admin Panel Approval or allow activation of rejected/revoked devices.
    when (current.status) {
      DeviceStatus.REVOKED -> return@withContext SecurityResult.Failure(
        SecurityError.DEVICE_REVOKED,
        "This device has been revoked and cannot be activated.",
      )
      DeviceStatus.REJECTED -> return@withContext SecurityResult.Failure(
        SecurityError.DEVICE_REJECTED,
        "This device was rejected by an administrator and cannot be activated.",
      )
      DeviceStatus.PENDING_APPROVAL, DeviceStatus.UNREGISTERED -> return@withContext SecurityResult.Failure(
        SecurityError.DEVICE_PENDING_APPROVAL,
        "Admin Panel approval is required before activating this device.",
      )
      else -> Unit
    }

    // Verify existing Hardware Keystore Identity still exists and matches registered key.
    val keyInfo = keyIdentityProvider.getIdentityInfo()
      ?: return@withContext SecurityResult.Failure(
        SecurityError.DEVICE_ACTIVATION_FAILED,
        "Hardware Keystore identity not found. Your registration was not deleted.",
      )
    if (keyInfo.publicKeyFingerprint != current.publicKeyFingerprint) {
      return@withContext SecurityResult.Failure(
        SecurityError.DEVICE_ACTIVATION_FAILED,
        "Keystore public key fingerprint mismatch. Activation aborted for security.",
      )
    }

    val apiResult = getApiService()
    if (apiResult is SecurityResult.Failure) return@withContext apiResult
    val api = (apiResult as SecurityResult.Success).data
    val settings = secureStorage.getSettings()
    val timestamp = clock()
    val nonce = UUID.randomUUID().toString()
    val challengePayload = "ACTIVATE|${current.deviceId}|$timestamp|$nonce|${current.publicKeyFingerprint}"
    val signature = runCatching { keyIdentityProvider.signCanonicalString(challengePayload) }
      .getOrElse {
        return@withContext SecurityResult.Failure(
          SecurityError.DEVICE_ACTIVATION_FAILED,
          "Failed to sign activation challenge with Android Keystore.",
        )
      }

    return@withContext executeWithSessionRetry(biometricVerified = false) {
      try {
        val response = api.activateDevice(
          DeviceActivateRequest(
            deviceId = current.deviceId,
            challengeSignature = signature,
            timestampEpochMs = timestamp,
            biometricEnabled = settings.biometricEnabled,
            challengeNonce = nonce,
            publicKeyBase64 = current.publicKeyBase64,
            publicKeyFingerprint = current.publicKeyFingerprint,
            signatureAlg = "SHA256withECDSA",
          ),
        )
        val latency = (clock() - timestamp).coerceAtLeast(1L)
        if (!response.isSuccessful) {
          return@executeWithSessionRetry ApiErrorMapper.mapHttpFailure(
            response,
            fallback = SecurityError.DEVICE_ACTIVATION_FAILED,
          )
        }
        val body = response.body()
          ?: return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.DEVICE_ACTIVATION_FAILED,
            "Empty activation handshake response received from backend.",
          )

        // Never mark activated based only on HTTP 200 — verify identity & backend state explicitly.
        if (!body.deviceId.isNullOrBlank() && body.deviceId != current.deviceId) {
          return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.DEVICE_ACTIVATION_FAILED,
            "Activation response Device ID mismatch. Device remains inactive.",
          )
        }
        if (
          !body.publicKeyFingerprint.isNullOrBlank() &&
          !body.publicKeyFingerprint.equals(current.publicKeyFingerprint, ignoreCase = true)
        ) {
          return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.DEVICE_ACTIVATION_FAILED,
            "Activation response public key fingerprint mismatch. Device remains inactive.",
          )
        }
        if (body.activated == false || body.success == false) {
          return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.DEVICE_ACTIVATION_FAILED,
            body.message ?: "Backend did not confirm cryptographic activation.",
          )
        }

        val mappedStatus = parseDeviceStatus(body.status)
        if (mappedStatus == DeviceStatus.REVOKED) {
          secureStorage.saveDeviceIdentity(
            current.copy(
              status = DeviceStatus.REVOKED,
              activationHandshakeCompleted = false,
              lastSyncAtEpochMs = clock(),
            ),
          )
          secureStorage.saveCurrentKey(null)
          return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.DEVICE_REVOKED,
            body.message ?: "This device has been revoked from the Admin Panel.",
          )
        }
        if (mappedStatus == DeviceStatus.REJECTED) {
          secureStorage.saveDeviceIdentity(
            current.copy(
              status = DeviceStatus.REJECTED,
              activationHandshakeCompleted = false,
              lastSyncAtEpochMs = clock(),
            ),
          )
          return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.DEVICE_REJECTED,
            body.message ?: "Device approval was rejected in the Admin Panel.",
          )
        }
        if (mappedStatus == DeviceStatus.PENDING_APPROVAL) {
          secureStorage.saveDeviceIdentity(
            current.copy(
              status = DeviceStatus.PENDING_APPROVAL,
              activationHandshakeCompleted = false,
              lastSyncAtEpochMs = clock(),
            ),
          )
          return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.DEVICE_PENDING_APPROVAL,
            body.message ?: "Admin Panel approval is still pending.",
          )
        }
        if (mappedStatus != DeviceStatus.ACTIVE) {
          secureStorage.saveDeviceIdentity(
            current.copy(
              status = mappedStatus,
              activationHandshakeCompleted = false,
              lastSyncAtEpochMs = clock(),
            ),
          )
          return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.DEVICE_ACTIVATION_FAILED,
            body.message ?: "Backend did not return ACTIVATED status after challenge verification.",
          )
        }

        if (!body.sessionToken.isNullOrBlank()) {
          secureStorage.saveSessionToken(body.sessionToken)
        }
        val updated = current.copy(
          status = DeviceStatus.ACTIVE,
          sessionExpiresAtEpochMs = body.sessionExpiresAtEpochMs ?: current.sessionExpiresAtEpochMs,
          lastVerifiedAtEpochMs = body.verifiedAtEpochMs ?: clock(),
          lastSyncAtEpochMs = clock(),
          activationHandshakeCompleted = true,
        )
        secureStorage.saveDeviceIdentity(updated)
        SecurityResult.Success(updated, latencyMs = latency)
      } catch (e: Exception) {
        ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
      }
    }
  }

  override suspend fun checkDeviceStatus(): SecurityResult<DeviceIdentity> = withContext(Dispatchers.IO) {
    val current = secureStorage.loadDeviceIdentity()
      ?: return@withContext SecurityResult.Failure(SecurityError.DEVICE_REGISTRATION_FAILED)
    val apiResult = getApiService()
    if (apiResult is SecurityResult.Failure) return@withContext apiResult
    val api = (apiResult as SecurityResult.Success).data
    val startMs = clock()

    return@withContext executeWithSessionRetry(biometricVerified = false) {
      try {
        val response = fetchStatusWithFallback(api, current.deviceId)
        val latency = (clock() - startMs).coerceAtLeast(1L)
        if (!response.isSuccessful) {
          return@executeWithSessionRetry ApiErrorMapper.mapHttpFailure(
            response,
            fallback = SecurityError.ENDPOINT_NOT_FOUND,
          )
        }
        val body = response.body()
          ?: return@executeWithSessionRetry SecurityResult.Failure(SecurityError.BACKEND_CONNECTION_FAILED)
        if (body.deviceId.isNotBlank() && body.deviceId != current.deviceId) {
          return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.DEVICE_ACTIVATION_FAILED,
            "Backend returned a status record for a different Device ID.",
          )
        }
        val mappedStatus = parseDeviceStatus(body.status)
        val handshakeDone = when (mappedStatus) {
          DeviceStatus.ACTIVE -> current.activationHandshakeCompleted || body.lastVerifiedAtEpochMs != null
          else -> false
        }
        val updated = current.copy(
          status = mappedStatus,
          lastVerifiedAtEpochMs = body.lastVerifiedAtEpochMs ?: body.approvedAtEpochMs ?: current.lastVerifiedAtEpochMs,
          sessionExpiresAtEpochMs = body.sessionExpiresAtEpochMs ?: current.sessionExpiresAtEpochMs,
          lastSyncAtEpochMs = clock(),
          adminRootCheckRequired = body.requireRootCheck,
          activationHandshakeCompleted = handshakeDone,
        )
        secureStorage.saveDeviceIdentity(updated)
        when (mappedStatus) {
          DeviceStatus.REVOKED -> {
            secureStorage.saveCurrentKey(null)
            SecurityResult.Failure(
              SecurityError.DEVICE_REVOKED,
              body.revokedReason ?: body.message ?: "This device has been revoked from the Admin Panel.",
            )
          }
          DeviceStatus.REJECTED -> SecurityResult.Failure(
            SecurityError.DEVICE_REJECTED,
            body.rejectedReason ?: body.message ?: "Device approval was rejected in the Admin Panel.",
          )
          else -> SecurityResult.Success(updated, latencyMs = latency)
        }
      } catch (e: Exception) {
        ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
      }
    }
  }

  override suspend fun checkDeviceRevocation(): SecurityResult<Boolean> = withContext(Dispatchers.IO) {
    val current = secureStorage.loadDeviceIdentity()
      ?: return@withContext SecurityResult.Failure(SecurityError.DEVICE_REGISTRATION_FAILED)
    val apiResult = getApiService()
    if (apiResult is SecurityResult.Failure) return@withContext apiResult
    val api = (apiResult as SecurityResult.Success).data
    val startMs = clock()

    return@withContext executeWithSessionRetry(biometricVerified = false) {
      try {
        val response = fetchRevocationWithFallback(api, current.deviceId)
        val latency = (clock() - startMs).coerceAtLeast(1L)
        if (!response.isSuccessful) {
          return@executeWithSessionRetry ApiErrorMapper.mapHttpFailure(
            response,
            fallback = SecurityError.ENDPOINT_NOT_FOUND,
          )
        }
        val body = response.body()
          ?: return@executeWithSessionRetry SecurityResult.Failure(SecurityError.BACKEND_CONNECTION_FAILED)
        if (body.revoked) {
          secureStorage.saveDeviceIdentity(
            current.copy(
              status = DeviceStatus.REVOKED,
              activationHandshakeCompleted = false,
              lastSyncAtEpochMs = clock(),
            ),
          )
          secureStorage.saveCurrentKey(null)
          SecurityResult.Failure(
            SecurityError.DEVICE_REVOKED,
            body.reason ?: "Device access was revoked by the administrator.",
          )
        } else {
          SecurityResult.Success(false, latencyMs = latency)
        }
      } catch (e: Exception) {
        ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
      }
    }
  }

  override suspend fun issueSecurityKey(
    biometricVerified: Boolean,
  ): SecurityResult<SecurityKeyRecord> = withContext(Dispatchers.IO) {
    val current = secureStorage.loadDeviceIdentity()
      ?: return@withContext SecurityResult.Failure(SecurityError.DEVICE_REGISTRATION_FAILED)
    if (current.status == DeviceStatus.REVOKED) {
      return@withContext SecurityResult.Failure(SecurityError.DEVICE_REVOKED)
    }
    if (current.status == DeviceStatus.REJECTED) {
      return@withContext SecurityResult.Failure(SecurityError.DEVICE_REJECTED)
    }
    if (current.status != DeviceStatus.ACTIVE) {
      return@withContext SecurityResult.Failure(SecurityError.DEVICE_PENDING_APPROVAL)
    }

    val apiResult = getApiService()
    if (apiResult is SecurityResult.Failure) return@withContext apiResult
    val api = (apiResult as SecurityResult.Success).data
    val settings = secureStorage.getSettings()
    val rootDetected = if (settings.rootDetectionEnabled || current.adminRootCheckRequired) {
      evaluateRootIntegrity().isRooted
    } else {
      false
    }

    val startMs = clock()
    return@withContext executeWithSessionRetry(biometricVerified = biometricVerified) {
      try {
        val response = api.issueSecurityKey(
          SecurityKeyIssueRequest(
            deviceId = current.deviceId,
            nonce = UUID.randomUUID().toString(),
            timestampEpochMs = startMs,
            biometricVerified = biometricVerified,
            rootDetected = rootDetected,
          ),
        )
        val latency = (clock() - startMs).coerceAtLeast(1L)
        if (!response.isSuccessful) {
          return@executeWithSessionRetry ApiErrorMapper.mapHttpFailure(
            response,
            fallback = SecurityError.BACKEND_CONNECTION_FAILED,
          )
        }
        val body = response.body()
          ?: return@executeWithSessionRetry SecurityResult.Failure(SecurityError.BACKEND_CONNECTION_FAILED)
        validateAndPersistKeyResponse(body, current, latency)
      } catch (e: Exception) {
        ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
      }
    }
  }

  override suspend fun renewSecurityKey(
    biometricVerified: Boolean,
  ): SecurityResult<SecurityKeyRecord> = withContext(Dispatchers.IO) {
    val current = secureStorage.loadDeviceIdentity()
      ?: return@withContext SecurityResult.Failure(SecurityError.DEVICE_REGISTRATION_FAILED)
    if (current.status == DeviceStatus.REVOKED) {
      return@withContext SecurityResult.Failure(SecurityError.DEVICE_REVOKED)
    }
    val previous = secureStorage.loadCurrentKey()
    previous?.let { secureStorage.markKeyHashUsed(it.keyHashSha256) }

    val apiResult = getApiService()
    if (apiResult is SecurityResult.Failure) return@withContext apiResult
    val api = (apiResult as SecurityResult.Success).data
    val startMs = clock()

    return@withContext executeWithSessionRetry(biometricVerified = biometricVerified) {
      try {
        val response = api.renewSecurityKey(
          SecurityKeyRenewRequest(
            deviceId = current.deviceId,
            previousKeyId = previous?.keyId,
            previousKeyHash = previous?.keyHashSha256,
            nonce = UUID.randomUUID().toString(),
            timestampEpochMs = startMs,
            biometricVerified = biometricVerified,
          ),
        )
        val latency = (clock() - startMs).coerceAtLeast(1L)
        if (!response.isSuccessful) {
          return@executeWithSessionRetry ApiErrorMapper.mapHttpFailure(
            response,
            fallback = SecurityError.BACKEND_CONNECTION_FAILED,
          )
        }
        val body = response.body()
          ?: return@executeWithSessionRetry SecurityResult.Failure(SecurityError.BACKEND_CONNECTION_FAILED)
        validateAndPersistKeyResponse(body, current, latency)
      } catch (e: Exception) {
        ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
      }
    }
  }

  override suspend fun authenticateDevice(
    biometricVerified: Boolean,
  ): SecurityResult<DeviceIdentity> = withContext(Dispatchers.IO) {
    val current = secureStorage.loadDeviceIdentity()
      ?: return@withContext SecurityResult.Failure(SecurityError.DEVICE_REGISTRATION_FAILED)
    val apiResult = getApiService()
    if (apiResult is SecurityResult.Failure) return@withContext apiResult
    val api = (apiResult as SecurityResult.Success).data
    val settings = secureStorage.getSettings()
    val startMs = clock()

    return@withContext try {
      val response = api.authenticateDevice(
        DeviceAuthenticateRequest(
          deviceId = current.deviceId,
          nonce = UUID.randomUUID().toString(),
          timestampEpochMs = startMs,
          biometricVerified = biometricVerified,
          rootDetected = if (settings.rootDetectionEnabled) evaluateRootIntegrity().isRooted else false,
        ),
      )
      val latency = (clock() - startMs).coerceAtLeast(1L)
      if (!response.isSuccessful) {
        return@withContext ApiErrorMapper.mapHttpFailure(
          response,
          fallback = SecurityError.SESSION_EXPIRED,
        )
      }
      val body = response.body()
        ?: return@withContext SecurityResult.Failure(SecurityError.BACKEND_CONNECTION_FAILED)
      if (!body.sessionToken.isNullOrBlank()) {
        secureStorage.saveSessionToken(body.sessionToken)
      }
      val updated = current.copy(
        status = parseDeviceStatus(body.status),
        lastVerifiedAtEpochMs = body.verifiedAtEpochMs ?: clock(),
        sessionExpiresAtEpochMs = body.sessionExpiresAtEpochMs ?: current.sessionExpiresAtEpochMs,
        lastSyncAtEpochMs = clock(),
      )
      secureStorage.saveDeviceIdentity(updated)
      if (updated.status == DeviceStatus.REVOKED) {
        SecurityResult.Failure(SecurityError.DEVICE_REVOKED)
      } else if (!body.authenticated) {
        SecurityResult.Failure(SecurityError.SESSION_EXPIRED)
      } else {
        SecurityResult.Success(updated, latencyMs = latency)
      }
    } catch (e: Exception) {
      ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
    }
  }

  override suspend fun renewDevice(): SecurityResult<DeviceIdentity> = withContext(Dispatchers.IO) {
    val current = secureStorage.loadDeviceIdentity()
      ?: return@withContext SecurityResult.Failure(SecurityError.DEVICE_REGISTRATION_FAILED)
    val apiResult = getApiService()
    if (apiResult is SecurityResult.Failure) return@withContext apiResult
    val api = (apiResult as SecurityResult.Success).data
    val startMs = clock()

    return@withContext executeWithSessionRetry(biometricVerified = false) {
      try {
        val response = api.renewDevice(
          DeviceRenewRequest(
            deviceId = current.deviceId,
            publicKeyFingerprint = current.publicKeyFingerprint,
            timestampEpochMs = startMs,
          ),
        )
        val latency = (clock() - startMs).coerceAtLeast(1L)
        if (!response.isSuccessful) {
          return@executeWithSessionRetry ApiErrorMapper.mapHttpFailure(response)
        }
        val body = response.body()
          ?: return@executeWithSessionRetry SecurityResult.Failure(SecurityError.BACKEND_CONNECTION_FAILED)
        if (!body.sessionToken.isNullOrBlank()) {
          secureStorage.saveSessionToken(body.sessionToken)
        }
        val updated = current.copy(
          status = parseDeviceStatus(body.status),
          sessionExpiresAtEpochMs = body.sessionExpiresAtEpochMs ?: current.sessionExpiresAtEpochMs,
          lastVerifiedAtEpochMs = body.verifiedAtEpochMs ?: clock(),
          lastSyncAtEpochMs = clock(),
        )
        secureStorage.saveDeviceIdentity(updated)
        SecurityResult.Success(updated, latencyMs = latency)
      } catch (e: Exception) {
        ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
      }
    }
  }

  override suspend fun unregisterDevice(): SecurityResult<Unit> = withContext(Dispatchers.IO) {
    val current = secureStorage.loadDeviceIdentity()
    if (current != null) {
      val apiResult = getApiService()
      if (apiResult is SecurityResult.Success) {
        runCatching {
          apiResult.data.unregisterDevice(
            DeviceUnregisterRequest(
              deviceId = current.deviceId,
              timestampEpochMs = clock(),
            ),
          )
        }
      }
    }
    clearLocalRegistration()
    SecurityResult.Success(Unit)
  }

  override suspend fun fetchPendingBrowserChallenge(): SecurityResult<BrowserAuthChallenge?> =
    withContext(Dispatchers.IO) {
      val current = secureStorage.loadDeviceIdentity()
        ?: return@withContext SecurityResult.Failure(SecurityError.DEVICE_REGISTRATION_FAILED)
      if (current.status == DeviceStatus.REVOKED) {
        return@withContext SecurityResult.Failure(SecurityError.DEVICE_REVOKED)
      }
      val apiResult = getApiService()
      if (apiResult is SecurityResult.Failure) return@withContext apiResult
      val api = (apiResult as SecurityResult.Success).data
      val startMs = clock()

      return@withContext executeWithSessionRetry(biometricVerified = false) {
        try {
          val response = api.fetchPendingBrowserChallenge(current.deviceId)
          val latency = (clock() - startMs).coerceAtLeast(1L)
          if (!response.isSuccessful) {
            return@executeWithSessionRetry ApiErrorMapper.mapHttpFailure(response)
          }
          val body = response.body()
          if (body == null || !body.hasPending || body.challengeId.isNullOrBlank() || body.nonce.isNullOrBlank()) {
            return@executeWithSessionRetry SecurityResult.Success(null, latencyMs = latency)
          }
          val origin = body.origin ?: SecurityEndpoints.ADMIN_ORIGIN
          val issuedAt = body.issuedAtEpochMs ?: startMs
          val expiresAt = body.expiresAtEpochMs ?: (issuedAt + 180_000L)
          val challenge = BrowserAuthChallenge(
            challengeId = body.challengeId,
            nonce = body.nonce,
            origin = origin,
            browserLabel = body.browserLabel ?: "Admin Web Browser",
            issuedAtEpochMs = issuedAt,
            expiresAtEpochMs = expiresAt,
            source = ChallengeSource.BACKEND_POLL,
          )
          val replayKey = CryptoUtils.sha256Hex("${challenge.challengeId}:${challenge.nonce}")
          if (secureStorage.isChallengeNonceUsed(replayKey)) {
            return@executeWithSessionRetry SecurityResult.Failure(
              SecurityError.CHALLENGE_ALREADY_USED,
              "This browser login challenge was already consumed.",
            )
          }
          if (challenge.isExpired(clock())) {
            return@executeWithSessionRetry SecurityResult.Failure(
              SecurityError.CHALLENGE_EXPIRED,
              "Request a fresh login challenge from the Admin Panel.",
            )
          }
          SecurityResult.Success(challenge, latencyMs = latency)
        } catch (e: Exception) {
          ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
        }
      }
    }

  override suspend fun approveBrowserChallenge(
    challenge: BrowserAuthChallenge,
    biometricVerified: Boolean,
  ): SecurityResult<BrowserAuthApproval> = withContext(Dispatchers.IO) {
    val current = secureStorage.loadDeviceIdentity()
      ?: return@withContext SecurityResult.Failure(SecurityError.DEVICE_REGISTRATION_FAILED)
    if (current.status == DeviceStatus.REVOKED) {
      return@withContext SecurityResult.Failure(SecurityError.DEVICE_REVOKED)
    }
    if (current.status != DeviceStatus.ACTIVE) {
      return@withContext SecurityResult.Failure(SecurityError.DEVICE_PENDING_APPROVAL)
    }

    val now = clock()
    if (challenge.isExpired(now)) {
      return@withContext SecurityResult.Failure(
        SecurityError.CHALLENGE_EXPIRED,
        "Challenge expired. Reload the Admin Panel to start a new sign-in.",
      )
    }

    val replayKey = CryptoUtils.sha256Hex("${challenge.challengeId}:${challenge.nonce}")
    if (secureStorage.isChallengeNonceUsed(replayKey)) {
      return@withContext SecurityResult.Failure(
        SecurityError.CHALLENGE_ALREADY_USED,
        "Replayed browser challenge rejected.",
      )
    }

    val apiResult = getApiService()
    if (apiResult is SecurityResult.Failure) return@withContext apiResult
    val api = (apiResult as SecurityResult.Success).data

    val canonical = challenge.canonicalPayload(current.deviceId, now)
    val signature = runCatching { keyIdentityProvider.signCanonicalString(canonical) }
      .getOrElse {
        return@withContext SecurityResult.Failure(
          SecurityError.INVALID_BROWSER_CHALLENGE,
          "Unable to sign challenge with Android Keystore.",
        )
      }

    return@withContext executeWithSessionRetry(biometricVerified = biometricVerified) {
      try {
        val response = api.verifyBrowserAuth(
          BrowserAuthVerifyRequest(
            challengeId = challenge.challengeId,
            nonce = challenge.nonce,
            deviceId = current.deviceId,
            origin = challenge.origin,
            timestampEpochMs = now,
            signature = signature,
            signatureAlg = "SHA256withECDSA",
            biometricVerified = biometricVerified,
          ),
        )
        val latency = (clock() - now).coerceAtLeast(1L)
        if (!response.isSuccessful) {
          return@executeWithSessionRetry ApiErrorMapper.mapHttpFailure(
            response,
            fallback = SecurityError.BACKEND_CONNECTION_FAILED,
          )
        }
        val body = response.body()
          ?: return@executeWithSessionRetry SecurityResult.Failure(SecurityError.BACKEND_CONNECTION_FAILED)
        if (!body.approved) {
          return@executeWithSessionRetry SecurityResult.Failure(
            SecurityError.INVALID_BROWSER_CHALLENGE,
            body.message ?: "Backend rejected the browser login signature.",
          )
        }
        // Record consumed challenge hash to prevent local replay attacks.
        secureStorage.markChallengeNonceUsed(replayKey)
        val verifiedAt = body.verifiedAtEpochMs ?: clock()
        secureStorage.saveDeviceIdentity(
          current.copy(
            lastVerifiedAtEpochMs = verifiedAt,
            lastSyncAtEpochMs = clock(),
          ),
        )
        SecurityResult.Success(
          BrowserAuthApproval(
            challengeId = challenge.challengeId,
            browserLabel = body.browserLabel ?: challenge.browserLabel,
            origin = challenge.origin,
            sessionId = body.sessionId,
            approvedAtEpochMs = verifiedAt,
          ),
          latencyMs = latency,
        )
      } catch (e: Exception) {
        ApiErrorMapper.mapException(e, SecurityError.BACKEND_CONNECTION_FAILED)
      }
    }
  }

  override suspend fun clearLocalRegistration() {
    withContext(Dispatchers.IO) {
      secureStorage.clearDeviceVault()
      runCatching { keyIdentityProvider.deleteIdentity() }
    }
  }

  override fun markKeyConsumed(key: SecurityKeyRecord) {
    secureStorage.markKeyHashUsed(key.keyHashSha256)
    secureStorage.saveCurrentKey(key.copy(consumed = true))
  }

  private fun validateAndPersistKeyResponse(
    body: SecurityKeyResponse,
    identity: DeviceIdentity,
    latencyMs: Long,
  ): SecurityResult<SecurityKeyRecord> {
    if (body.alreadyUsed) {
      return SecurityResult.Failure(SecurityError.SECURITY_KEY_ALREADY_USED)
    }
    val computedHash = CryptoUtils.sha256Hex(body.securityKey)
    val effectiveHash = body.keyHashSha256.ifBlank { computedHash }
    if (secureStorage.isKeyHashUsed(effectiveHash) || secureStorage.isKeyHashUsed(computedHash)) {
      return SecurityResult.Failure(
        SecurityError.SECURITY_KEY_ALREADY_USED,
        "Backend returned a previously used security key hash. Request denied.",
      )
    }
    val now = clock()
    if (body.expiresAtEpochMs <= now) {
      return SecurityResult.Failure(
        SecurityError.SECURITY_KEY_EXPIRED,
        "Issued key has already expired. Check device clock synchronization.",
      )
    }
    val record = SecurityKeyRecord(
      keyId = body.keyId,
      keyValue = body.securityKey,
      keyHashSha256 = effectiveHash,
      issuedAtEpochMs = body.issuedAtEpochMs,
      expiresAtEpochMs = body.expiresAtEpochMs,
      ttlSeconds = body.ttlSeconds.coerceAtLeast(60L),
      consumed = false,
    )
    secureStorage.saveCurrentKey(record)
    secureStorage.markKeyHashUsed(effectiveHash)
    val updatedIdentity = identity.copy(
      lastVerifiedAtEpochMs = now,
      lastSyncAtEpochMs = now,
    )
    secureStorage.saveDeviceIdentity(updatedIdentity)
    return SecurityResult.Success(record, latencyMs = latencyMs)
  }

  private suspend fun <T> executeWithSessionRetry(
    biometricVerified: Boolean,
    action: suspend () -> SecurityResult<T>,
  ): SecurityResult<T> {
    val firstAttempt = action()
    if (firstAttempt !is SecurityResult.Failure) return firstAttempt

    val isSessionFailure = firstAttempt.error == SecurityError.SESSION_EXPIRED ||
      firstAttempt.error == SecurityError.INVALID_SESSION
    if (!isSessionFailure) return firstAttempt

    val storedIdentity = secureStorage.loadDeviceIdentity() ?: return firstAttempt
    if (storedIdentity.status == DeviceStatus.REVOKED) {
      return SecurityResult.Failure(SecurityError.DEVICE_REVOKED)
    }

    // Attempt one signed hardware re-authentication to renew the device session token.
    return when (val reauth = authenticateDevice(biometricVerified = biometricVerified)) {
      is SecurityResult.Success -> action()
      is SecurityResult.Failure -> {
        if (
          reauth.error == SecurityError.SESSION_EXPIRED ||
          reauth.error == SecurityError.INVALID_SESSION ||
          reauth.error == SecurityError.UNAUTHORIZED_REQUEST
        ) {
          // Clear only the stale session token; keep persistent Keystore device identity intact.
          secureStorage.saveSessionToken(null)
        }
        if (reauth.error == SecurityError.DEVICE_REVOKED) reauth else firstAttempt
      }
    }
  }

  /**
   * Tries alternate read-only status route conventions only when the backend router
   * specifically returns HTTP 404 (not "device not found"). Never fabricates success.
   */
  private suspend fun fetchStatusWithFallback(
    api: SecurityApiService,
    deviceId: String,
  ): Response<DeviceStatusResponse> {
    val primary = api.checkDeviceStatus(deviceId)
    if (!ApiErrorMapper.isRouteNotFoundResponse(primary)) return primary

    val byQuery = api.checkDeviceStatusByQuery(deviceId)
    if (!ApiErrorMapper.isRouteNotFoundResponse(byQuery)) return byQuery

    val byResource = api.checkDeviceStatusByResource(deviceId)
    if (!ApiErrorMapper.isRouteNotFoundResponse(byResource)) return byResource

    val byPost = api.checkDeviceStatusPost(DeviceStatusRequest(deviceId = deviceId))
    if (!ApiErrorMapper.isRouteNotFoundResponse(byPost)) return byPost

    // All read-only status route shapes returned 404; return the primary error for accurate diagnostics.
    return primary
  }

  private suspend fun fetchRevocationWithFallback(
    api: SecurityApiService,
    deviceId: String,
  ): Response<DeviceRevocationResponse> {
    val primary = api.checkDeviceRevocation(deviceId)
    if (!ApiErrorMapper.isRouteNotFoundResponse(primary)) return primary

    val byQuery = api.checkDeviceRevocationByQuery(deviceId)
    if (!ApiErrorMapper.isRouteNotFoundResponse(byQuery)) return byQuery

    val byPost = api.checkDeviceRevocationPost(DeviceStatusRequest(deviceId = deviceId))
    if (!ApiErrorMapper.isRouteNotFoundResponse(byPost)) return byPost

    return primary
  }

  private fun parseDeviceStatus(raw: String): DeviceStatus {
    return when (raw.trim().uppercase()) {
      "ACTIVE", "ACTIVATED" -> DeviceStatus.ACTIVE
      "APPROVED", "ADMIN_APPROVED" -> DeviceStatus.APPROVED
      "ACTIVATION_REQUIRED", "READY_FOR_ACTIVATION", "AWAITING_ACTIVATION" -> DeviceStatus.ACTIVATION_REQUIRED
      "PENDING", "PENDING_APPROVAL", "AWAITING_APPROVAL" -> DeviceStatus.PENDING_APPROVAL
      "REJECTED", "DENIED" -> DeviceStatus.REJECTED
      "REVOKED", "BLOCKED", "DISABLED" -> DeviceStatus.REVOKED
      "EXPIRED" -> DeviceStatus.EXPIRED
      else -> DeviceStatus.PENDING_APPROVAL
    }
  }
}
