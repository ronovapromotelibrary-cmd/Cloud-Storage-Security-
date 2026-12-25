package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.SecurityUiState
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonochromeCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SecurityTopBar

@Composable
fun ConnectionErrorScreen(
  uiState: SecurityUiState,
  onRetry: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenDeviceInfo: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(com.example.ui.theme.BrandTheme.colors.backgroundGradient135)
      .safeDrawingPadding(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .align(Alignment.TopCenter),
    ) {
      SecurityTopBar(
        title = "Connection Status",
        subtitle = "HTTPS SECURITY TRANSPORT",
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        Spacer(modifier = Modifier.height(12.dp))

        Surface(
          modifier = Modifier.size(96.dp),
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.WifiOff,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(44.dp),
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = stringResource(R.string.error_backend_connection_failed),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
          )
          Text(
            text = uiState.lastErrorDetail
              ?: "Security keys cannot be generated offline. Restore an active HTTPS connection to the Admin Panel backend.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        MonochromeCard {
          KeyValueRow(
            label = "Device Registration",
            value = if (uiState.deviceIdentity != null) "Preserved (${uiState.deviceIdentity.status.displayLabel})" else "Not Registered",
          )
          KeyValueRow(
            label = "Configured Host",
            value = uiState.settings.apiBaseUrl.removePrefix("https://").substringBefore("/"),
            monospaceValue = true,
          )
          KeyValueRow(
            label = "Transport Security",
            value = "TLS 1.2 / 1.3 Required",
            monospaceValue = true,
          )
          KeyValueRow(
            label = "Offline Key Policy",
            value = "Blocked (Fail-Closed)",
          )
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          PrimaryActionButton(
            text = if (uiState.isLoading) "Reconnecting..." else stringResource(R.string.action_retry),
            icon = Icons.Rounded.Refresh,
            enabled = !uiState.isLoading,
            onClick = onRetry,
            modifier = Modifier.testTag("connection_retry_button"),
          )
          SecondaryActionButton(
            text = "Open Endpoint Settings",
            icon = Icons.Outlined.Settings,
            onClick = onOpenSettings,
            modifier = Modifier.testTag("connection_settings_button"),
          )
          if (uiState.deviceIdentity != null) {
            SecondaryActionButton(
              text = "View Device Identity",
              onClick = onOpenDeviceInfo,
              modifier = Modifier.testTag("connection_device_info_button"),
            )
          }
        }
      }
    }
  }
}
