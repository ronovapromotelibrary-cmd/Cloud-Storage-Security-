package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Https
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.DeviceStatus
import com.example.data.model.SecurityUiState
import com.example.data.security.CryptoUtils
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonochromeCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SecurityFeedbackBanner
import com.example.ui.components.SecurityTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun DeviceInfoScreen(
  uiState: SecurityUiState,
  onCheckStatus: () -> Unit,
  onRenewDeviceBinding: () -> Unit,
  onRunRootCheck: () -> Unit,
  onDismissBanner: () -> Unit,
  onBack: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val identity = uiState.deviceIdentity
  val rootResult = uiState.rootCheckResult

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(com.example.ui.theme.BrandTheme.colors.backgroundGradient135)
      .then(if (onBack != null) Modifier.safeDrawingPadding() else Modifier),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp),
    ) {
      SecurityTopBar(
        title = "Device Identity",
        subtitle = "CRYPTOGRAPHIC HARDWARE PROFILE",
        onBack = onBack,
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        SecurityFeedbackBanner(
          error = uiState.lastError,
          errorDetail = uiState.lastErrorDetail,
          statusMessage = uiState.statusMessage,
          onDismiss = onDismissBanner,
        )

        MonochromeCard(highlighted = true) {
          StatusPill(
            label = identity?.status?.displayLabel ?: DeviceStatus.UNREGISTERED.displayLabel,
            active = identity?.status == DeviceStatus.ACTIVE,
          )
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "REGISTERED DEVICE ID",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = identity?.deviceId ?: "Not Registered",
            style = MaterialTheme.typography.headlineMedium.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
          )
          if (identity != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = identity.deviceName,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        MonochromeCard {
          Text(
            text = "HARDWARE & KEYSTORE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          KeyValueRow(
            label = "Keystore Backing",
            value = identity?.keystoreBacking ?: "Pending Registration",
            icon = Icons.Outlined.Security,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Key Algorithm",
            value = identity?.algorithm ?: "EC P-256 / SHA256withECDSA",
            monospaceValue = true,
            icon = Icons.Outlined.Memory,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Public Fingerprint",
            value = identity?.publicKeyFingerprint?.let(CryptoUtils::shortFingerprint) ?: "N/A",
            monospaceValue = true,
            icon = Icons.Outlined.VerifiedUser,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Biometric Sensor",
            value = uiState.biometricStatusLabel,
            icon = Icons.Outlined.Fingerprint,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Operating System",
            value = identity?.let { "${it.androidVersion} (API ${it.apiLevel})" } ?: "Android 8+",
            icon = Icons.Outlined.Devices,
          )
        }

        MonochromeCard {
          Text(
            text = "INTEGRITY & SYNC STATUS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          KeyValueRow(
            label = "Root / Integrity",
            value = when {
              !uiState.settings.rootDetectionEnabled -> "Check Disabled"
              rootResult == null -> "Not Checked"
              rootResult.isRooted -> "Indicators Found"
              else -> "Clean"
            },
            icon = Icons.Rounded.Shield,
          )
          if (rootResult?.isRooted == true && rootResult.indicators.isNotEmpty()) {
            Text(
              text = rootResult.indicators.joinToString("\n• ", prefix = "• "),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Registered On",
            value = formatTimestamp(identity?.registeredAtEpochMs),
            monospaceValue = true,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Last Verified",
            value = formatTimestamp(identity?.lastVerifiedAtEpochMs),
            monospaceValue = true,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Last Backend Sync",
            value = formatTimestamp(identity?.lastSyncAtEpochMs),
            monospaceValue = true,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Admin Panel",
            value = AppSettings.ADMIN_PANEL_URL.removePrefix("https://"),
            monospaceValue = true,
            icon = Icons.Outlined.Https,
          )
        }

        if (identity != null) {
          PrimaryActionButton(
            text = stringResource(R.string.action_check_status),
            icon = Icons.Rounded.Refresh,
            enabled = !uiState.isLoading,
            onClick = onCheckStatus,
            modifier = Modifier.testTag("device_info_check_status_button"),
          )

          SecondaryActionButton(
            text = stringResource(R.string.action_renew_device),
            enabled = !uiState.isLoading && identity.status == DeviceStatus.ACTIVE,
            onClick = onRenewDeviceBinding,
            modifier = Modifier.testTag("device_info_renew_binding_button"),
          )
        }

        SecondaryActionButton(
          text = "Run Integrity Scan",
          onClick = onRunRootCheck,
          modifier = Modifier.testTag("device_info_integrity_scan_button"),
        )

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}
