package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppSettings
import com.example.data.model.BrowserAuthChallenge
import com.example.data.model.ChallengeSource
import com.example.data.model.ConnectionState
import com.example.data.model.DeviceStatus
import com.example.data.model.SecurityError
import com.example.data.model.SecurityKeyRecord
import com.example.data.model.SecurityResult
import com.example.data.model.SecurityUiState
import com.example.data.model.ThemePreference
import com.example.data.network.ApiClientFactory
import com.example.data.repository.SecurityRepository
import com.example.data.security.BrowserChallengeParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class NavigationEvent {
  data object ToWelcome : NavigationEvent()
  data object ToActivation : NavigationEvent()
  data object ToBiometricSetup : NavigationEvent()
  data object ToDashboard : NavigationEvent()
  data object ToBrowserAuth : NavigationEvent()
  data object ToConnectionError : NavigationEvent()
  data object ToDeviceRevoked : NavigationEvent()
}

class SecurityViewModel(
  private val repository: SecurityRepository,
  private val clock: () -> Long = { System.currentTimeMillis() },
  private val enableTicker: Boolean = true,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SecurityUiState(nowEpochMs = clock()))
  val uiState: StateFlow<SecurityUiState> = _uiState.asStateFlow()

  private val _navEvent = MutableStateFlow<NavigationEvent?>(null)
  val navEvent: StateFlow<NavigationEvent?> = _navEvent.asStateFlow()

  private var tickerJob: Job? = null
  private var autoRenewAttemptedForKeyId: String? = null

  init {
    viewModelScope.launch {
      repository.observeSettings().collect { settings ->
        _uiState.update { it.copy(settings = settings) }
      }
    }
    if (enableTicker) {
      startCountdownTicker()
    }
  }

  fun updateBiometricCapability(available: Boolean, label: String) {
    _uiState.update {
      it.copy(
        biometricAvailable = available,
        biometricStatusLabel = label,
      )
    }
  }

  fun consumeNavEvent() {
    _navEvent.value = null
  }

  fun clearMessages() {
    _uiState.update {
      it.copy(
        lastError = null,
        lastErrorDetail = null,
        statusMessage = null,
      )
    }
  }

  fun setStatusMessage(message: String) {
    _uiState.update { it.copy(statusMessage = message, lastError = null, lastErrorDetail = null) }
  }

  fun setError(error: SecurityError, detail: String? = null) {
    _uiState.update { it.copy(lastError = error, lastErrorDetail = detail, statusMessage = null) }
  }

  fun initializeApp() {
    if (_uiState.value.isInitialized) return
    viewModelScope.launch {
      val settings = repository.getSettings()
      val rootCheck = if (settings.rootDetectionEnabled) repository.evaluateRootIntegrity() else null
      val storedIdentity = repository.loadStoredIdentity()
      val storedKey = repository.loadStoredKey()
      val now = clock()

      _uiState.update { state ->
        state.copy(
          settings = settings,
          deviceIdentity = storedIdentity,
          currentKey = storedKey,
          rootCheckResult = rootCheck,
          usedKeyCount = repository.getUsedKeyCount(),
          keyRemainingSeconds = storedKey?.remainingSeconds(now) ?: 0L,
          keyProgressFraction = storedKey?.progressFraction(now) ?: 0f,
          isKeyExpired = storedKey?.isExpired(now) ?: false,
          nowEpochMs = now,
        )
      }

      if (storedIdentity == null) {
        _uiState.update { it.copy(isInitialized = true, connectionState = ConnectionState.OFFLINE) }
        _navEvent.value = NavigationEvent.ToWelcome
        return@launch
      }

      if (storedIdentity.status == DeviceStatus.REVOKED) {
        _uiState.update { it.copy(isInitialized = true) }
        _navEvent.value = NavigationEvent.ToDeviceRevoked
        return@launch
      }

      // Check live device status from backend on startup
      _uiState.update { it.copy(connectionState = ConnectionState.SYNCING) }
      when (val result = repository.checkDeviceStatus()) {
        is SecurityResult.Success -> {
          val identity = result.data
          _uiState.update {
            it.copy(
              isInitialized = true,
              deviceIdentity = identity,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = result.latencyMs,
              lastError = null,
              lastErrorDetail = null,
            )
          }
          _navEvent.value = when (identity.status) {
            DeviceStatus.ACTIVE -> if (_uiState.value.pendingBrowserChallenge != null) {
              NavigationEvent.ToBrowserAuth
            } else {
              NavigationEvent.ToDashboard
            }
            DeviceStatus.PENDING_APPROVAL,
            DeviceStatus.APPROVED,
            DeviceStatus.ACTIVATION_REQUIRED,
            DeviceStatus.REJECTED,
            DeviceStatus.EXPIRED,
            -> NavigationEvent.ToActivation
            DeviceStatus.REVOKED -> NavigationEvent.ToDeviceRevoked
            DeviceStatus.UNREGISTERED -> NavigationEvent.ToWelcome
          }
        }
        is SecurityResult.Failure -> {
          val isOfflineError = result.error == SecurityError.BACKEND_CONNECTION_FAILED ||
            result.error == SecurityError.INVALID_ENDPOINT_URL
          _uiState.update {
            it.copy(
              isInitialized = true,
              connectionState = if (isOfflineError) ConnectionState.OFFLINE else ConnectionState.ONLINE,
              lastError = result.error,
              lastErrorDetail = result.detail,
            )
          }
          _navEvent.value = when (result.error) {
            SecurityError.DEVICE_REVOKED -> NavigationEvent.ToDeviceRevoked
            SecurityError.DEVICE_PENDING_APPROVAL,
            SecurityError.DEVICE_REJECTED,
            -> NavigationEvent.ToActivation
            SecurityError.BACKEND_CONNECTION_FAILED,
            SecurityError.INVALID_ENDPOINT_URL,
            SecurityError.ENDPOINT_NOT_FOUND,
            SecurityError.SERVER_ERROR,
            SecurityError.RATE_LIMITED,
            -> if (storedIdentity.status == DeviceStatus.ACTIVE) {
              NavigationEvent.ToConnectionError
            } else {
              // Keep Step 2 Activation checklist visible so user can inspect status & retry.
              NavigationEvent.ToActivation
            }
            else -> if (storedIdentity.status == DeviceStatus.ACTIVE) {
              NavigationEvent.ToDashboard
            } else {
              NavigationEvent.ToActivation
            }
          }
        }
      }
    }
  }

  fun registerDevice(activationKey: String, deviceLabel: String) {
    if (_uiState.value.isLoading) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          loadingMessage = "Verifying activation key & creating hardware identity...",
          lastError = null,
          lastErrorDetail = null,
          connectionState = ConnectionState.SYNCING,
        )
      }
      when (val result = repository.registerDevice(activationKey, deviceLabel)) {
        is SecurityResult.Success -> {
          val identity = result.data
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              deviceIdentity = identity,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = result.latencyMs,
              statusMessage = when (identity.status) {
                DeviceStatus.ACTIVE -> "Device registered and activated."
                DeviceStatus.APPROVED, DeviceStatus.ACTIVATION_REQUIRED ->
                  "Device registered and approved. Complete activation handshake to continue."
                else -> "Device registered. Awaiting Admin Panel approval."
              },
            )
          }
          _navEvent.value = when (identity.status) {
            DeviceStatus.ACTIVE -> if (identity.activationHandshakeCompleted) {
              NavigationEvent.ToBiometricSetup
            } else {
              NavigationEvent.ToActivation
            }
            DeviceStatus.REVOKED -> NavigationEvent.ToDeviceRevoked
            else -> NavigationEvent.ToActivation
          }
        }
        is SecurityResult.Failure -> {
          val offline = result.error == SecurityError.BACKEND_CONNECTION_FAILED ||
            result.error == SecurityError.INVALID_ENDPOINT_URL
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              connectionState = if (offline) ConnectionState.OFFLINE else ConnectionState.ONLINE,
              lastError = result.error,
              lastErrorDetail = result.detail,
            )
          }
        }
      }
    }
  }

  fun verifyExistingRegistration() {
    if (_uiState.value.isLoading) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          loadingMessage = "Checking if this device is already registered...",
          lastError = null,
          lastErrorDetail = null,
          connectionState = ConnectionState.SYNCING,
        )
      }
      when (val result = repository.syncExistingRegistration()) {
        is SecurityResult.Success -> {
          val identity = result.data
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              deviceIdentity = identity,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = result.latencyMs,
              statusMessage = when (identity.status) {
                DeviceStatus.ACTIVE -> "Existing activated device verified."
                DeviceStatus.APPROVED, DeviceStatus.ACTIVATION_REQUIRED ->
                  "Existing registration approved. Complete activation handshake."
                else -> "Existing registration found. Awaiting Admin Panel approval."
              },
            )
          }
          _navEvent.value = when (identity.status) {
            DeviceStatus.ACTIVE -> if (identity.activationHandshakeCompleted) {
              NavigationEvent.ToBiometricSetup
            } else {
              NavigationEvent.ToActivation
            }
            DeviceStatus.REVOKED -> NavigationEvent.ToDeviceRevoked
            else -> NavigationEvent.ToActivation
          }
        }
        is SecurityResult.Failure -> {
          val offline = result.error == SecurityError.BACKEND_CONNECTION_FAILED ||
            result.error == SecurityError.INVALID_ENDPOINT_URL
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              connectionState = if (offline) ConnectionState.OFFLINE else ConnectionState.ONLINE,
              lastError = result.error,
              lastErrorDetail = result.detail,
            )
          }
          if (result.error == SecurityError.DEVICE_REVOKED) {
            _navEvent.value = NavigationEvent.ToDeviceRevoked
          }
        }
      }
    }
  }

  fun checkApprovalStatus() {
    if (_uiState.value.isLoading) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          loadingMessage = "Checking approval status with backend...",
          lastError = null,
          lastErrorDetail = null,
          connectionState = ConnectionState.SYNCING,
        )
      }
      when (val statusResult = repository.checkDeviceStatus()) {
        is SecurityResult.Success -> {
          val identity = statusResult.data
          when (identity.status) {
            DeviceStatus.APPROVED, DeviceStatus.ACTIVATION_REQUIRED -> {
              _uiState.update {
                it.copy(
                  isLoading = false,
                  loadingMessage = null,
                  deviceIdentity = identity,
                  connectionState = ConnectionState.ONLINE,
                  lastLatencyMs = statusResult.latencyMs,
                  statusMessage = "Admin Panel approved this device. Tap Activate Device to complete handshake.",
                )
              }
            }
            DeviceStatus.ACTIVE -> {
              _uiState.update {
                it.copy(
                  isLoading = false,
                  loadingMessage = null,
                  deviceIdentity = identity,
                  connectionState = ConnectionState.ONLINE,
                  lastLatencyMs = statusResult.latencyMs,
                  statusMessage = if (identity.activationHandshakeCompleted) {
                    "Device activated and verified with backend."
                  } else {
                    "Admin approval confirmed. Complete Device Activation Handshake to finish."
                  },
                )
              }
            }
            DeviceStatus.PENDING_APPROVAL -> {
              _uiState.update {
                it.copy(
                  isLoading = false,
                  loadingMessage = null,
                  deviceIdentity = identity,
                  connectionState = ConnectionState.ONLINE,
                  lastLatencyMs = statusResult.latencyMs,
                  lastError = SecurityError.DEVICE_PENDING_APPROVAL,
                  lastErrorDetail = "Approve this Device ID in ${AppSettings.ADMIN_PANEL_URL} to continue.",
                )
              }
            }
            DeviceStatus.REJECTED -> {
              _uiState.update {
                it.copy(
                  isLoading = false,
                  loadingMessage = null,
                  deviceIdentity = identity,
                  connectionState = ConnectionState.ONLINE,
                  lastLatencyMs = statusResult.latencyMs,
                  lastError = SecurityError.DEVICE_REJECTED,
                  lastErrorDetail = "Admin Panel rejected this device. Contact your administrator.",
                )
              }
            }
            DeviceStatus.REVOKED -> {
              _uiState.update {
                it.copy(
                  isLoading = false,
                  loadingMessage = null,
                  deviceIdentity = identity,
                  connectionState = ConnectionState.ONLINE,
                  lastLatencyMs = statusResult.latencyMs,
                )
              }
              _navEvent.value = NavigationEvent.ToDeviceRevoked
            }
            else -> {
              _uiState.update {
                it.copy(
                  isLoading = false,
                  loadingMessage = null,
                  deviceIdentity = identity,
                  connectionState = ConnectionState.ONLINE,
                  lastLatencyMs = statusResult.latencyMs,
                  lastError = SecurityError.SESSION_EXPIRED,
                  lastErrorDetail = "Device registration requires renewal or re-registration.",
                )
              }
            }
          }
        }
        is SecurityResult.Failure -> {
          val offline = statusResult.error == SecurityError.BACKEND_CONNECTION_FAILED ||
            statusResult.error == SecurityError.INVALID_ENDPOINT_URL
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              deviceIdentity = repository.loadStoredIdentity() ?: it.deviceIdentity,
              connectionState = if (offline) ConnectionState.OFFLINE else ConnectionState.ONLINE,
              lastError = statusResult.error,
              lastErrorDetail = statusResult.detail,
            )
          }
          if (statusResult.error == SecurityError.DEVICE_REVOKED) {
            _navEvent.value = NavigationEvent.ToDeviceRevoked
          }
        }
      }
    }
  }

  fun activateDevice() {
    if (_uiState.value.isLoading) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          loadingMessage = "Performing cryptographic activation handshake...",
          lastError = null,
          lastErrorDetail = null,
          connectionState = ConnectionState.SYNCING,
        )
      }
      when (val actResult = repository.activateDevice()) {
        is SecurityResult.Success -> {
          val identity = actResult.data
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              deviceIdentity = identity,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = actResult.latencyMs,
              statusMessage = "Device Activated — cryptographic handshake verified.",
            )
          }
          if (identity.status == DeviceStatus.ACTIVE && identity.activationHandshakeCompleted) {
            _navEvent.value = NavigationEvent.ToBiometricSetup
          }
        }
        is SecurityResult.Failure -> {
          val offline = actResult.error == SecurityError.BACKEND_CONNECTION_FAILED ||
            actResult.error == SecurityError.INVALID_ENDPOINT_URL
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              deviceIdentity = repository.loadStoredIdentity() ?: it.deviceIdentity,
              connectionState = if (offline) ConnectionState.OFFLINE else ConnectionState.ONLINE,
              lastError = actResult.error,
              lastErrorDetail = actResult.detail,
            )
          }
          if (actResult.error == SecurityError.DEVICE_REVOKED) {
            _navEvent.value = NavigationEvent.ToDeviceRevoked
          }
        }
      }
    }
  }

  fun continueAfterActivation() {
    val identity = _uiState.value.deviceIdentity ?: return
    if (identity.status == DeviceStatus.ACTIVE && identity.activationHandshakeCompleted) {
      _navEvent.value = NavigationEvent.ToBiometricSetup
    }
  }

  fun checkApprovalAndActivate() {
    checkApprovalStatus()
  }

  fun completeBiometricSetup(enableBiometric: Boolean, verified: Boolean) {
    viewModelScope.launch {
      repository.updateSettings { it.copy(biometricEnabled = enableBiometric) }
      _uiState.update {
        it.copy(
          biometricVerifiedThisSession = verified,
          statusMessage = if (enableBiometric && verified) {
            "Biometric protection enabled."
          } else null,
        )
      }
      _navEvent.value = NavigationEvent.ToDashboard
    }
  }

  fun onBiometricVerificationSucceeded() {
    _uiState.update {
      it.copy(
        biometricVerifiedThisSession = true,
        isKeyRevealed = true,
        lastError = null,
        lastErrorDetail = null,
        statusMessage = "Biometric identity verified.",
      )
    }
    viewModelScope.launch {
      if (_uiState.value.deviceIdentity?.status == DeviceStatus.ACTIVE) {
        when (val result = repository.authenticateDevice(biometricVerified = true)) {
          is SecurityResult.Success -> {
            _uiState.update {
              it.copy(
                deviceIdentity = result.data,
                connectionState = ConnectionState.ONLINE,
                lastLatencyMs = result.latencyMs,
              )
            }
          }
          is SecurityResult.Failure -> {
            if (result.error == SecurityError.DEVICE_REVOKED) {
              _navEvent.value = NavigationEvent.ToDeviceRevoked
            }
          }
        }
      }
    }
  }

  fun onBiometricVerificationFailed(reason: String) {
    _uiState.update {
      it.copy(
        biometricVerifiedThisSession = false,
        lastError = SecurityError.BIOMETRIC_AUTH_FAILED,
        lastErrorDetail = reason.ifBlank { "Authentication was canceled or did not match." },
      )
    }
  }

  fun toggleKeyVisibility() {
    _uiState.update { it.copy(isKeyRevealed = !it.isKeyRevealed) }
  }

  fun issueOrRenewSecurityKey(isManualRefresh: Boolean = false) {
    val identity = _uiState.value.deviceIdentity ?: return
    if (identity.status == DeviceStatus.REVOKED) {
      _navEvent.value = NavigationEvent.ToDeviceRevoked
      return
    }
    if (_uiState.value.isLoading) return

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          loadingMessage = if (isManualRefresh) "Renewing one-time security key..." else "Requesting security key...",
          connectionState = ConnectionState.SYNCING,
          lastError = null,
          lastErrorDetail = null,
        )
      }

      val hasPrevious = _uiState.value.currentKey != null
      val biometricOk = _uiState.value.biometricVerifiedThisSession || !_uiState.value.settings.biometricEnabled
      val result = if (hasPrevious) {
        repository.renewSecurityKey(biometricVerified = biometricOk)
      } else {
        repository.issueSecurityKey(biometricVerified = biometricOk)
      }

      when (result) {
        is SecurityResult.Success -> {
          val record = result.data
          autoRenewAttemptedForKeyId = null
          val now = clock()
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              currentKey = record,
              deviceIdentity = repository.loadStoredIdentity() ?: it.deviceIdentity,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = result.latencyMs,
              usedKeyCount = repository.getUsedKeyCount(),
              keyRemainingSeconds = record.remainingSeconds(now),
              keyProgressFraction = record.progressFraction(now),
              isKeyExpired = record.isExpired(now),
              statusMessage = "Fresh 5-minute security key issued.",
              nowEpochMs = now,
            )
          }
        }
        is SecurityResult.Failure -> {
          val offline = result.error == SecurityError.BACKEND_CONNECTION_FAILED ||
            result.error == SecurityError.INVALID_ENDPOINT_URL
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              connectionState = if (offline) ConnectionState.OFFLINE else ConnectionState.ONLINE,
              lastError = result.error,
              lastErrorDetail = result.detail,
            )
          }
          if (result.error == SecurityError.DEVICE_REVOKED) {
            _navEvent.value = NavigationEvent.ToDeviceRevoked
          }
        }
      }
    }
  }

  fun onKeyCopied(key: SecurityKeyRecord) {
    val now = clock()
    if (key.isExpired(now)) {
      _uiState.update {
        it.copy(
          isKeyExpired = true,
          lastError = SecurityError.SECURITY_KEY_EXPIRED,
          lastErrorDetail = "Renew the key before authenticating in the Admin Panel.",
        )
      }
      return
    }
    _uiState.update {
      it.copy(
        lastCopiedAtEpochMs = now,
        statusMessage = if (it.settings.autoClearClipboard) {
          "Key copied securely. Clipboard clears in 30s."
        } else {
          "Key copied securely."
        },
        lastError = null,
        lastErrorDetail = null,
      )
    }
  }

  fun retryBackendConnection() {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          loadingMessage = "Reconnecting to security server...",
          connectionState = ConnectionState.SYNCING,
          lastError = null,
          lastErrorDetail = null,
        )
      }
      val identity = repository.loadStoredIdentity()
      if (identity == null) {
        _uiState.update { it.copy(isLoading = false, loadingMessage = null) }
        _navEvent.value = NavigationEvent.ToWelcome
        return@launch
      }
      when (val result = repository.checkDeviceStatus()) {
        is SecurityResult.Success -> {
          val updated = result.data
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              deviceIdentity = updated,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = result.latencyMs,
              statusMessage = "Connected to backend.",
            )
          }
          _navEvent.value = when (updated.status) {
            DeviceStatus.ACTIVE -> NavigationEvent.ToDashboard
            DeviceStatus.REVOKED -> NavigationEvent.ToDeviceRevoked
            else -> NavigationEvent.ToActivation
          }
        }
        is SecurityResult.Failure -> {
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              connectionState = ConnectionState.OFFLINE,
              lastError = result.error,
              lastErrorDetail = result.detail,
            )
          }
          if (result.error == SecurityError.DEVICE_REVOKED) {
            _navEvent.value = NavigationEvent.ToDeviceRevoked
          }
        }
      }
    }
  }

  fun checkRevocationNow() {
    viewModelScope.launch {
      _uiState.update {
        it.copy(isLoading = true, loadingMessage = "Checking revocation status...")
      }
      when (val result = repository.checkDeviceRevocation()) {
        is SecurityResult.Success -> {
          val statusRes = repository.checkDeviceStatus()
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              deviceIdentity = (statusRes as? SecurityResult.Success)?.data ?: it.deviceIdentity,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = result.latencyMs,
              statusMessage = "Device is active and not revoked.",
            )
          }
          if ((statusRes as? SecurityResult.Success)?.data?.status == DeviceStatus.ACTIVE) {
            _navEvent.value = NavigationEvent.ToDashboard
          }
        }
        is SecurityResult.Failure -> {
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              lastError = result.error,
              lastErrorDetail = result.detail,
            )
          }
          if (result.error == SecurityError.DEVICE_REVOKED) {
            _navEvent.value = NavigationEvent.ToDeviceRevoked
          }
        }
      }
    }
  }

  fun renewDeviceBinding() {
    viewModelScope.launch {
      _uiState.update {
        it.copy(isLoading = true, loadingMessage = "Renewing cryptographic device binding...")
      }
      when (val result = repository.renewDevice()) {
        is SecurityResult.Success -> {
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              deviceIdentity = result.data,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = result.latencyMs,
              statusMessage = "Device binding renewed successfully.",
            )
          }
        }
        is SecurityResult.Failure -> {
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              lastError = result.error,
              lastErrorDetail = result.detail,
            )
          }
          if (result.error == SecurityError.DEVICE_REVOKED) {
            _navEvent.value = NavigationEvent.ToDeviceRevoked
          }
        }
      }
    }
  }

  fun unregisterDevice() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, loadingMessage = "Unregistering device & wiping Keystore...") }
      repository.unregisterDevice()
      autoRenewAttemptedForKeyId = null
      _uiState.update {
        it.copy(
          isLoading = false,
          loadingMessage = null,
          deviceIdentity = null,
          currentKey = null,
          isKeyRevealed = false,
          keyRemainingSeconds = 0L,
          keyProgressFraction = 0f,
          isKeyExpired = false,
          connectionState = ConnectionState.OFFLINE,
          biometricVerifiedThisSession = false,
          usedKeyCount = 0,
          statusMessage = "Device unregistered and local vault cleared.",
        )
      }
      _navEvent.value = NavigationEvent.ToWelcome
    }
  }

  fun updateThemePreference(preference: ThemePreference) {
    viewModelScope.launch {
      repository.updateSettings { it.copy(themePreference = preference) }
    }
  }

  fun cycleThemePreference() {
    val current = _uiState.value.settings.themePreference
    val next = when (current) {
      ThemePreference.DARK -> ThemePreference.LIGHT
      ThemePreference.LIGHT -> ThemePreference.DARK
      ThemePreference.SYSTEM -> ThemePreference.LIGHT
    }
    updateThemePreference(next)
  }

  fun setBiometricEnabled(enabled: Boolean) {
    viewModelScope.launch {
      repository.updateSettings { it.copy(biometricEnabled = enabled) }
      _uiState.update {
        it.copy(statusMessage = if (enabled) "Biometric authentication enabled." else "Biometric authentication disabled.")
      }
    }
  }

  fun setRequireBiometricToReveal(enabled: Boolean) {
    viewModelScope.launch {
      repository.updateSettings { it.copy(requireBiometricToReveal = enabled) }
    }
  }

  fun setScreenCaptureProtection(enabled: Boolean) {
    viewModelScope.launch {
      repository.updateSettings { it.copy(screenCaptureProtection = enabled) }
    }
  }

  fun setAutoClearClipboard(enabled: Boolean) {
    viewModelScope.launch {
      repository.updateSettings { it.copy(autoClearClipboard = enabled) }
    }
  }

  fun setRootDetectionEnabled(enabled: Boolean) {
    viewModelScope.launch {
      repository.updateSettings { it.copy(rootDetectionEnabled = enabled) }
      val result = if (enabled) repository.evaluateRootIntegrity() else null
      _uiState.update { it.copy(rootCheckResult = result) }
    }
  }

  fun runRootCheck() {
    val result = repository.evaluateRootIntegrity()
    _uiState.update {
      it.copy(
        rootCheckResult = result,
        statusMessage = if (result.isRooted) {
          "Integrity warning: elevated privileges detected."
        } else {
          "Device integrity verified clean."
        },
      )
    }
  }

  fun updateApiBaseUrl(rawUrl: String): Boolean {
    val normalized = ApiClientFactory.validateAndNormalizeHttpsBaseUrl(rawUrl)
    if (normalized == null) {
      _uiState.update {
        it.copy(
          lastError = SecurityError.INVALID_ENDPOINT_URL,
          lastErrorDetail = "Endpoint URL must start with https:// and include a valid host.",
        )
      }
      return false
    }
    viewModelScope.launch {
      repository.updateSettings { it.copy(apiBaseUrl = normalized) }
      _uiState.update {
        it.copy(
          lastError = null,
          lastErrorDetail = null,
          statusMessage = "HTTPS backend endpoint updated.",
        )
      }
    }
    return true
  }

  fun ingestBrowserChallengePayload(
    rawPayload: String,
    source: ChallengeSource,
    navigateImmediately: Boolean = true,
  ): Boolean {
    val now = clock()
    val parsed = BrowserChallengeParser.parse(
      rawInput = rawPayload,
      source = source,
      configuredApiBaseUrl = _uiState.value.settings.apiBaseUrl,
      nowEpochMs = now,
    )
    if (parsed == null) {
      _uiState.update {
        it.copy(
          lastError = SecurityError.INVALID_BROWSER_CHALLENGE,
          lastErrorDetail = "Challenge link or QR payload did not pass host and format verification.",
        )
      }
      return false
    }
    if (parsed.isExpired(now)) {
      _uiState.update {
        it.copy(
          lastError = SecurityError.CHALLENGE_EXPIRED,
          lastErrorDetail = "Generate a fresh authentication challenge in the Admin Panel.",
        )
      }
      return false
    }
    _uiState.update {
      it.copy(
        pendingBrowserChallenge = parsed,
        browserChallengeRemainingSeconds = parsed.remainingSeconds(now),
        lastBrowserApproval = null,
        lastError = null,
        lastErrorDetail = null,
        statusMessage = "Admin browser authentication request received.",
      )
    }
    if (navigateImmediately && _uiState.value.isInitialized && _uiState.value.deviceIdentity?.status == DeviceStatus.ACTIVE) {
      _navEvent.value = NavigationEvent.ToBrowserAuth
    }
    return true
  }

  fun clearPendingBrowserChallenge() {
    _uiState.update {
      it.copy(
        pendingBrowserChallenge = null,
        browserChallengeRemainingSeconds = 0L,
      )
    }
  }

  fun fetchPendingBrowserChallenge() {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoading = true,
          loadingMessage = "Checking Admin Panel for pending browser requests...",
          lastError = null,
          lastErrorDetail = null,
        )
      }
      when (val result = repository.fetchPendingBrowserChallenge()) {
        is SecurityResult.Success -> {
          val challenge = result.data
          val now = clock()
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              pendingBrowserChallenge = challenge,
              browserChallengeRemainingSeconds = challenge?.remainingSeconds(now) ?: 0L,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = result.latencyMs,
              statusMessage = if (challenge != null) {
                "Pending browser sign-in request loaded."
              } else {
                "No pending browser requests waiting."
              },
            )
          }
        }
        is SecurityResult.Failure -> {
          val offline = result.error == SecurityError.BACKEND_CONNECTION_FAILED ||
            result.error == SecurityError.INVALID_ENDPOINT_URL
          _uiState.update {
            it.copy(
              isLoading = false,
              loadingMessage = null,
              connectionState = if (offline) ConnectionState.OFFLINE else ConnectionState.ONLINE,
              lastError = result.error,
              lastErrorDetail = result.detail,
            )
          }
          if (result.error == SecurityError.DEVICE_REVOKED) {
            _navEvent.value = NavigationEvent.ToDeviceRevoked
          }
        }
      }
    }
  }

  fun approvePendingBrowserChallenge(biometricVerified: Boolean) {
    val challenge = _uiState.value.pendingBrowserChallenge ?: return
    if (_uiState.value.isApprovingBrowserAuth) return

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isApprovingBrowserAuth = true,
          loadingMessage = "Signing challenge with Android Keystore...",
          lastError = null,
          lastErrorDetail = null,
        )
      }
      when (val result = repository.approveBrowserChallenge(challenge, biometricVerified)) {
        is SecurityResult.Success -> {
          _uiState.update {
            it.copy(
              isApprovingBrowserAuth = false,
              loadingMessage = null,
              pendingBrowserChallenge = null,
              browserChallengeRemainingSeconds = 0L,
              lastBrowserApproval = result.data,
              deviceIdentity = repository.loadStoredIdentity() ?: it.deviceIdentity,
              connectionState = ConnectionState.ONLINE,
              lastLatencyMs = result.latencyMs,
              statusMessage = "Admin browser access approved.",
            )
          }
        }
        is SecurityResult.Failure -> {
          val offline = result.error == SecurityError.BACKEND_CONNECTION_FAILED ||
            result.error == SecurityError.INVALID_ENDPOINT_URL
          _uiState.update {
            it.copy(
              isApprovingBrowserAuth = false,
              loadingMessage = null,
              connectionState = if (offline) ConnectionState.OFFLINE else ConnectionState.ONLINE,
              lastError = result.error,
              lastErrorDetail = result.detail,
            )
          }
          if (result.error == SecurityError.DEVICE_REVOKED) {
            _navEvent.value = NavigationEvent.ToDeviceRevoked
          }
        }
      }
    }
  }

  fun tickNow(currentEpochMs: Long = clock()) {
    val challenge = _uiState.value.pendingBrowserChallenge
    val challengeRemaining = challenge?.remainingSeconds(currentEpochMs) ?: 0L
    val key = _uiState.value.currentKey
    if (key == null) {
      _uiState.update {
        it.copy(
          nowEpochMs = currentEpochMs,
          keyRemainingSeconds = 0L,
          keyProgressFraction = 0f,
          isKeyExpired = false,
          browserChallengeRemainingSeconds = challengeRemaining,
        )
      }
      return
    }
    val remaining = key.remainingSeconds(currentEpochMs)
    val progress = key.progressFraction(currentEpochMs)
    val expired = key.isExpired(currentEpochMs)
    _uiState.update {
      it.copy(
        nowEpochMs = currentEpochMs,
        keyRemainingSeconds = remaining,
        keyProgressFraction = progress,
        isKeyExpired = expired,
        browserChallengeRemainingSeconds = challengeRemaining,
      )
    }

    if (
      expired &&
      autoRenewAttemptedForKeyId != key.keyId &&
      _uiState.value.connectionState == ConnectionState.ONLINE &&
      _uiState.value.deviceIdentity?.status == DeviceStatus.ACTIVE
    ) {
      autoRenewAttemptedForKeyId = key.keyId
      issueOrRenewSecurityKey(isManualRefresh = false)
    }
  }

  private fun startCountdownTicker() {
    tickerJob?.cancel()
    tickerJob = viewModelScope.launch {
      while (true) {
        delay(1000L)
        tickNow(clock())
      }
    }
  }

  override fun onCleared() {
    tickerJob?.cancel()
    super.onCleared()
  }

  class Factory(
    private val repository: SecurityRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return SecurityViewModel(repository) as T
    }
  }
}
