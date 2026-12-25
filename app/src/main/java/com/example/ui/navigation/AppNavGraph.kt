package com.example.ui.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.ChallengeSource
import com.example.data.model.SecurityKeyRecord
import com.example.data.model.SecurityUiState
import com.example.data.model.ThemePreference
import com.example.ui.components.MainNavDestination
import com.example.ui.components.SecurityBottomBar
import com.example.ui.screens.ActivationScreen
import com.example.ui.screens.BiometricSetupScreen
import com.example.ui.screens.BrowserAuthScreen
import com.example.ui.screens.ConnectionErrorScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceInfoScreen
import com.example.ui.screens.DeviceRevokedScreen
import com.example.ui.screens.RegistrationScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.state.NavigationEvent

object AppRoutes {
  const val SPLASH = "splash"
  const val WELCOME = "welcome"
  const val REGISTRATION = "registration"
  const val ACTIVATION = "activation"
  const val BIOMETRIC_SETUP = "biometric_setup"
  const val DASHBOARD = "dashboard"
  const val BROWSER_AUTH = "browser_auth"
  const val DEVICE_INFO = "device_info"
  const val SETTINGS = "settings"
  const val CONNECTION_ERROR = "connection_error"
  const val DEVICE_REVOKED = "device_revoked"
  const val STANDALONE_SETTINGS = "standalone_settings"
}

@Composable
fun AppNavGraph(
  uiState: SecurityUiState,
  isDarkTheme: Boolean,
  navEvent: NavigationEvent?,
  onConsumeNavEvent: () -> Unit,
  onInitializeApp: () -> Unit,
  onToggleTheme: () -> Unit,
  onSelectTheme: (ThemePreference) -> Unit,
  onRegisterDevice: (String, String) -> Unit,
  onCheckExistingRegistration: () -> Unit,
  onCheckApprovalStatus: () -> Unit,
  onActivateDevice: () -> Unit,
  onContinueAfterActivation: () -> Unit,
  onCompleteBiometricSetup: (Boolean, Boolean) -> Unit,
  onRequestBiometric: (onSuccess: () -> Unit) -> Unit,
  onCopyKey: (SecurityKeyRecord) -> Unit,
  onToggleRevealKey: () -> Unit,
  onManualRefreshKey: () -> Unit,
  onCheckStatus: () -> Unit,
  onRenewDeviceBinding: () -> Unit,
  onRunRootCheck: () -> Unit,
  onRetryConnection: () -> Unit,
  onUnregisterDevice: () -> Unit,
  onToggleBiometric: (Boolean) -> Unit,
  onToggleRequireBiometricReveal: (Boolean) -> Unit,
  onToggleScreenCaptureProtection: (Boolean) -> Unit,
  onToggleAutoClearClipboard: (Boolean) -> Unit,
  onToggleRootDetection: (Boolean) -> Unit,
  onSaveApiBaseUrl: (String) -> Boolean,
  onScanBrowserQr: () -> Unit,
  onFetchPendingBrowserChallenge: () -> Unit,
  onPasteChallengePayload: (String, ChallengeSource) -> Boolean,
  onApproveBrowserChallenge: () -> Unit,
  onDenyBrowserChallenge: () -> Unit,
  onOpenAdminPanel: () -> Unit,
  onDismissBanner: () -> Unit,
) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: AppRoutes.SPLASH

  LaunchedEffect(navEvent) {
    val event = navEvent ?: return@LaunchedEffect
    val target = when (event) {
      NavigationEvent.ToWelcome -> AppRoutes.WELCOME
      NavigationEvent.ToActivation -> AppRoutes.ACTIVATION
      NavigationEvent.ToBiometricSetup -> AppRoutes.BIOMETRIC_SETUP
      NavigationEvent.ToDashboard -> AppRoutes.DASHBOARD
      NavigationEvent.ToBrowserAuth -> AppRoutes.BROWSER_AUTH
      NavigationEvent.ToConnectionError -> AppRoutes.CONNECTION_ERROR
      NavigationEvent.ToDeviceRevoked -> AppRoutes.DEVICE_REVOKED
    }
    if (currentRoute != target) {
      if (target == AppRoutes.BROWSER_AUTH && currentRoute == AppRoutes.DASHBOARD) {
        navController.navigate(target) { launchSingleTop = true }
      } else {
        navController.navigate(target) {
          popUpTo(0) { inclusive = true }
          launchSingleTop = true
        }
      }
    }
    onConsumeNavEvent()
  }

  val showMainChrome = currentRoute in setOf(
    AppRoutes.DASHBOARD,
    AppRoutes.DEVICE_INFO,
    AppRoutes.SETTINGS,
  )

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = showMainChrome && maxWidth >= 600.dp

    val navigateMainTab: (String) -> Unit = { route ->
      navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
          saveState = true
        }
        launchSingleTop = true
        restoreState = true
      }
    }

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = if (showMainChrome) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (showMainChrome && !useNavRail) {
          SecurityBottomBar(
            currentRoute = currentRoute,
            onNavigate = navigateMainTab,
          )
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useNavRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            MainNavDestination.entries.forEach { dest ->
              val selected = currentRoute == dest.route
              NavigationRailItem(
                selected = selected,
                onClick = { navigateMainTab(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = stringResource(dest.labelRes),
                  )
                },
                label = { Text(stringResource(dest.labelRes)) },
                colors = NavigationRailItemDefaults.colors(
                  selectedIconColor = com.example.ui.theme.BrandTheme.colors.linkHover,
                  selectedTextColor = MaterialTheme.colorScheme.onSurface,
                  indicatorColor = com.example.ui.theme.BrandTheme.colors.activeChip,
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = AppRoutes.SPLASH,
          modifier = Modifier.weight(1f),
        ) {
          composable(AppRoutes.SPLASH) {
            SplashScreen(onInitialize = onInitializeApp)
          }

          composable(AppRoutes.WELCOME) {
            WelcomeScreen(
              isDarkTheme = isDarkTheme,
              apiBaseUrl = uiState.settings.apiBaseUrl,
              onToggleTheme = onToggleTheme,
              onRegisterDevice = {
                onDismissBanner()
                navController.navigate(AppRoutes.REGISTRATION)
              },
              onOpenAdminPanel = onOpenAdminPanel,
              onOpenSettings = {
                onDismissBanner()
                navController.navigate(AppRoutes.STANDALONE_SETTINGS)
              },
            )
          }

          composable(AppRoutes.REGISTRATION) {
            RegistrationScreen(
              uiState = uiState,
              onBack = { navController.popBackStack() },
              onSubmit = onRegisterDevice,
              onCheckExistingRegistration = onCheckExistingRegistration,
              onDismissBanner = onDismissBanner,
            )
          }

          composable(AppRoutes.ACTIVATION) {
            ActivationScreen(
              uiState = uiState,
              onCheckApprovalStatus = onCheckApprovalStatus,
              onActivateDevice = onActivateDevice,
              onContinueAfterActivation = onContinueAfterActivation,
              onOpenAdminPanel = onOpenAdminPanel,
              onResetRegistration = onUnregisterDevice,
              onDismissBanner = onDismissBanner,
            )
          }

          composable(AppRoutes.BIOMETRIC_SETUP) {
            BiometricSetupScreen(
              uiState = uiState,
              onTriggerBiometricEnrollmentTest = {
                onRequestBiometric {
                  onCompleteBiometricSetup(true, true)
                }
              },
              onSkipBiometric = {
                onCompleteBiometricSetup(false, false)
              },
              onDismissBanner = onDismissBanner,
            )
          }

          composable(AppRoutes.DASHBOARD) {
            DashboardScreen(
              uiState = uiState,
              isDarkTheme = isDarkTheme,
              onToggleTheme = onToggleTheme,
              onCopyKey = onCopyKey,
              onToggleRevealKey = onToggleRevealKey,
              onManualRefreshKey = onManualRefreshKey,
              onAuthenticateBiometric = {
                onRequestBiometric {}
              },
              onOpenBrowserAuth = {
                onDismissBanner()
                navController.navigate(AppRoutes.BROWSER_AUTH)
              },
              onScanBrowserQr = onScanBrowserQr,
              onRenewDevice = onRenewDeviceBinding,
              onOpenAdminPanel = onOpenAdminPanel,
              onUnregisterDevice = onUnregisterDevice,
              onDismissBanner = onDismissBanner,
            )
          }

          composable(AppRoutes.BROWSER_AUTH) {
            BrowserAuthScreen(
              uiState = uiState,
              onBack = {
                if (!navController.popBackStack()) {
                  navController.navigate(AppRoutes.DASHBOARD) {
                    popUpTo(0) { inclusive = true }
                  }
                }
              },
              onScanQrChallenge = onScanBrowserQr,
              onFetchPendingRequest = onFetchPendingBrowserChallenge,
              onPasteChallengePayload = { raw ->
                onPasteChallengePayload(raw, ChallengeSource.MANUAL_ENTRY)
              },
              onApproveChallenge = onApproveBrowserChallenge,
              onDenyChallenge = onDenyBrowserChallenge,
              onDismissBanner = onDismissBanner,
            )
          }

          composable(AppRoutes.DEVICE_INFO) {
            DeviceInfoScreen(
              uiState = uiState,
              onCheckStatus = onCheckStatus,
              onRenewDeviceBinding = onRenewDeviceBinding,
              onRunRootCheck = onRunRootCheck,
              onDismissBanner = onDismissBanner,
              onBack = if (uiState.deviceIdentity == null) {
                { navController.popBackStack() }
              } else null,
            )
          }

          composable(AppRoutes.SETTINGS) {
            SettingsScreen(
              uiState = uiState,
              onSelectTheme = onSelectTheme,
              onToggleBiometric = onToggleBiometric,
              onReauthenticateBiometric = { onRequestBiometric {} },
              onToggleRequireBiometricReveal = onToggleRequireBiometricReveal,
              onToggleScreenCaptureProtection = onToggleScreenCaptureProtection,
              onToggleAutoClearClipboard = onToggleAutoClearClipboard,
              onToggleRootDetection = onToggleRootDetection,
              onSaveApiBaseUrl = onSaveApiBaseUrl,
              onOpenAdminPanel = onOpenAdminPanel,
              onUnregisterDevice = onUnregisterDevice,
              onDismissBanner = onDismissBanner,
            )
          }

          composable(AppRoutes.STANDALONE_SETTINGS) {
            SettingsScreen(
              uiState = uiState,
              onSelectTheme = onSelectTheme,
              onToggleBiometric = onToggleBiometric,
              onReauthenticateBiometric = { onRequestBiometric {} },
              onToggleRequireBiometricReveal = onToggleRequireBiometricReveal,
              onToggleScreenCaptureProtection = onToggleScreenCaptureProtection,
              onToggleAutoClearClipboard = onToggleAutoClearClipboard,
              onToggleRootDetection = onToggleRootDetection,
              onSaveApiBaseUrl = onSaveApiBaseUrl,
              onOpenAdminPanel = onOpenAdminPanel,
              onUnregisterDevice = onUnregisterDevice,
              onDismissBanner = onDismissBanner,
              onBack = { navController.popBackStack() },
              isStandalone = true,
            )
          }

          composable(AppRoutes.CONNECTION_ERROR) {
            ConnectionErrorScreen(
              uiState = uiState,
              onRetry = onRetryConnection,
              onOpenSettings = {
                onDismissBanner()
                navController.navigate(AppRoutes.STANDALONE_SETTINGS)
              },
              onOpenDeviceInfo = {
                onDismissBanner()
                navController.navigate(AppRoutes.DEVICE_INFO)
              },
            )
          }

          composable(AppRoutes.DEVICE_REVOKED) {
            DeviceRevokedScreen(
              uiState = uiState,
              onCheckStatus = onCheckStatus,
              onResetAndReregister = onUnregisterDevice,
            )
          }
        }
      }
    }
  }
}
