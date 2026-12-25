package com.example.data.repository

import com.example.data.model.AppSettings
import com.example.data.model.BrowserAuthApproval
import com.example.data.model.BrowserAuthChallenge
import com.example.data.model.DeviceIdentity
import com.example.data.model.DeviceStatus
import com.example.data.model.RootCheckResult
import com.example.data.model.SecurityKeyRecord
import com.example.data.model.SecurityResult
import kotlinx.coroutines.flow.Flow

interface SecurityRepository {
  fun observeSettings(): Flow<AppSettings>
  suspend fun getSettings(): AppSettings
  suspend fun updateSettings(transform: (AppSettings) -> AppSettings)

  fun loadStoredIdentity(): DeviceIdentity?
  fun loadStoredKey(): SecurityKeyRecord?
  fun getUsedKeyCount(): Int
  fun evaluateRootIntegrity(): RootCheckResult

  suspend fun registerDevice(
    activationKey: String,
    deviceLabel: String,
  ): SecurityResult<DeviceIdentity>

  suspend fun syncExistingRegistration(): SecurityResult<DeviceIdentity>

  suspend fun activateDevice(): SecurityResult<DeviceIdentity>

  suspend fun checkDeviceStatus(): SecurityResult<DeviceIdentity>

  suspend fun checkDeviceRevocation(): SecurityResult<Boolean>

  suspend fun issueSecurityKey(
    biometricVerified: Boolean,
  ): SecurityResult<SecurityKeyRecord>

  suspend fun renewSecurityKey(
    biometricVerified: Boolean,
  ): SecurityResult<SecurityKeyRecord>

  suspend fun authenticateDevice(
    biometricVerified: Boolean,
  ): SecurityResult<DeviceIdentity>

  suspend fun renewDevice(): SecurityResult<DeviceIdentity>

  suspend fun unregisterDevice(): SecurityResult<Unit>

  suspend fun fetchPendingBrowserChallenge(): SecurityResult<BrowserAuthChallenge?>

  suspend fun approveBrowserChallenge(
    challenge: BrowserAuthChallenge,
    biometricVerified: Boolean,
  ): SecurityResult<BrowserAuthApproval>

  suspend fun clearLocalRegistration()

  fun markKeyConsumed(key: SecurityKeyRecord)
}
