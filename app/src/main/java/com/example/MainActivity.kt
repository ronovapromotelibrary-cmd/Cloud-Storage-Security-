package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.data.model.AppSettings
import com.example.data.model.ChallengeSource
import com.example.data.model.SecurityError
import com.example.data.model.ThemePreference
import com.example.data.repository.RealSecurityRepository
import com.example.data.security.AndroidSecureStorage
import com.example.data.security.BiometricHelper
import com.example.data.security.ClipboardSecurityManager
import com.example.data.security.KeystoreManager
import com.example.ui.navigation.AppNavGraph
import com.example.ui.state.SecurityViewModel
import com.example.ui.theme.CloudStorageSecurityTheme
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

class MainActivity : FragmentActivity() {

  private lateinit var keystoreManager: KeystoreManager
  private lateinit var clipboardSecurityManager: ClipboardSecurityManager
  private lateinit var viewModel: SecurityViewModel

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    keystoreManager = KeystoreManager(
      hasStrongBox = KeystoreManager.detectStrongBox(packageManager),
    )
    clipboardSecurityManager = ClipboardSecurityManager(applicationContext)
    val secureStorage = AndroidSecureStorage(applicationContext, keystoreManager)
    val repository = RealSecurityRepository(
      keyIdentityProvider = keystoreManager,
      secureStorage = secureStorage,
      appVersion = BuildConfig.VERSION_NAME,
    )
    viewModel = ViewModelProvider(this, SecurityViewModel.Factory(repository))[SecurityViewModel::class.java]

    val capability = BiometricHelper.checkCapability(this)
    viewModel.updateBiometricCapability(capability.isAvailable, capability.label)

    // Handle incoming App Link or custom deep link on cold launch.
    handleIncomingAuthIntent(intent)

    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val navEvent by viewModel.navEvent.collectAsStateWithLifecycle()
      val isDarkTheme = when (uiState.settings.themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
      }

      LaunchedEffect(isDarkTheme) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isDarkTheme
        controller.isAppearanceLightNavigationBars = !isDarkTheme
      }

      LaunchedEffect(uiState.settings.screenCaptureProtection) {
        if (uiState.settings.screenCaptureProtection) {
          window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
      }

      CloudStorageSecurityTheme(themePreference = uiState.settings.themePreference) {
        AppNavGraph(
          uiState = uiState,
          isDarkTheme = isDarkTheme,
          navEvent = navEvent,
          onConsumeNavEvent = viewModel::consumeNavEvent,
          onInitializeApp = viewModel::initializeApp,
          onToggleTheme = viewModel::cycleThemePreference,
          onSelectTheme = viewModel::updateThemePreference,
          onRegisterDevice = viewModel::registerDevice,
          onCheckExistingRegistration = viewModel::verifyExistingRegistration,
          onCheckApprovalStatus = viewModel::checkApprovalStatus,
          onActivateDevice = viewModel::activateDevice,
          onContinueAfterActivation = viewModel::continueAfterActivation,
          onCompleteBiometricSetup = viewModel::completeBiometricSetup,
          onRequestBiometric = { onVerified ->
            BiometricHelper.authenticate(
              activity = this@MainActivity,
              title = "Cloud Storage Security",
              subtitle = "Verify your identity",
              description = "Biometric verification stays on this device and unlocks your Admin security key.",
              keystoreManager = keystoreManager,
              onSuccess = {
                viewModel.onBiometricVerificationSucceeded()
                onVerified()
              },
              onError = { reason ->
                viewModel.onBiometricVerificationFailed(reason)
              },
            )
          },
          onCopyKey = { key ->
            clipboardSecurityManager.copySensitiveValue(
              label = "Admin Security Key",
              value = key.keyValue,
              autoClearEnabled = uiState.settings.autoClearClipboard,
              clearDelayMs = AppSettings.CLIPBOARD_CLEAR_DELAY_MS,
              scope = lifecycleScope,
            )
            viewModel.onKeyCopied(key)
          },
          onToggleRevealKey = viewModel::toggleKeyVisibility,
          onManualRefreshKey = { viewModel.issueOrRenewSecurityKey(isManualRefresh = true) },
          onCheckStatus = viewModel::checkRevocationNow,
          onRenewDeviceBinding = viewModel::renewDeviceBinding,
          onRunRootCheck = viewModel::runRootCheck,
          onRetryConnection = viewModel::retryBackendConnection,
          onUnregisterDevice = viewModel::unregisterDevice,
          onToggleBiometric = viewModel::setBiometricEnabled,
          onToggleRequireBiometricReveal = viewModel::setRequireBiometricToReveal,
          onToggleScreenCaptureProtection = viewModel::setScreenCaptureProtection,
          onToggleAutoClearClipboard = viewModel::setAutoClearClipboard,
          onToggleRootDetection = viewModel::setRootDetectionEnabled,
          onSaveApiBaseUrl = viewModel::updateApiBaseUrl,
          onScanBrowserQr = ::launchZeroPermissionQrScanner,
          onFetchPendingBrowserChallenge = viewModel::fetchPendingBrowserChallenge,
          onPasteChallengePayload = { raw, source ->
            viewModel.ingestBrowserChallengePayload(raw, source, navigateImmediately = false)
          },
          onApproveBrowserChallenge = {
            if (uiState.settings.biometricEnabled) {
              BiometricHelper.authenticate(
                activity = this@MainActivity,
                title = "Approve Admin Browser",
                subtitle = "Biometric confirmation required",
                description = "Confirm your fingerprint to sign the browser login challenge with Android Keystore.",
                keystoreManager = keystoreManager,
                onSuccess = {
                  viewModel.onBiometricVerificationSucceeded()
                  viewModel.approvePendingBrowserChallenge(biometricVerified = true)
                },
                onError = { reason ->
                  viewModel.onBiometricVerificationFailed(reason)
                },
              )
            } else {
              viewModel.approvePendingBrowserChallenge(biometricVerified = false)
            }
          },
          onDenyBrowserChallenge = {
            viewModel.clearPendingBrowserChallenge()
            viewModel.setStatusMessage("Browser authentication request denied.")
          },
          onOpenAdminPanel = ::openAdminPanelSafely,
          onDismissBanner = viewModel::clearMessages,
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingAuthIntent(intent)
  }

  override fun onResume() {
    super.onResume()
    val capability = BiometricHelper.checkCapability(this)
    viewModel.updateBiometricCapability(capability.isAvailable, capability.label)
  }

  private fun handleIncomingAuthIntent(intent: Intent?) {
    val data = intent?.data ?: return
    if (intent.action != Intent.ACTION_VIEW) return
    val scheme = data.scheme?.lowercase() ?: return
    if (scheme == "https" || scheme == "ronovasec") {
      viewModel.ingestBrowserChallengePayload(
        rawPayload = data.toString(),
        source = ChallengeSource.APP_LINK,
        navigateImmediately = true,
      )
    }
  }

  private fun launchZeroPermissionQrScanner() {
    val options = GmsBarcodeScannerOptions.Builder()
      .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
      .enableAutoZoom()
      .build()
    val scanner = GmsBarcodeScanning.getClient(this, options)
    scanner.startScan()
      .addOnSuccessListener { barcode ->
        val rawValue = barcode.rawValue
        if (!rawValue.isNullOrBlank()) {
          viewModel.ingestBrowserChallengePayload(
            rawPayload = rawValue,
            source = ChallengeSource.QR_CODE,
            navigateImmediately = true,
          )
        } else {
          viewModel.setError(
            SecurityError.INVALID_BROWSER_CHALLENGE,
            "QR code contained no readable authentication payload.",
          )
        }
      }
      .addOnFailureListener {
        viewModel.setError(
          SecurityError.INVALID_BROWSER_CHALLENGE,
          "QR scanner unavailable on this device. Paste the challenge link or open via App Link.",
        )
      }
  }

  private fun openAdminPanelSafely() {
    val uri = Uri.parse(AppSettings.ADMIN_PANEL_URL)
    if (uri.scheme.equals("https", ignoreCase = true)) {
      runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, uri))
      }
    }
  }
}
