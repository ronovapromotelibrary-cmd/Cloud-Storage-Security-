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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.SecurityUiState
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonochromeCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SecurityTopBar
import com.example.ui.components.UnregisterConfirmDialog

@Composable
fun DeviceRevokedScreen(
  uiState: SecurityUiState,
  onCheckStatus: () -> Unit,
  onResetAndReregister: () -> Unit,
) {
  var showResetDialog by remember { mutableStateOf(false) }

  if (showResetDialog) {
    UnregisterConfirmDialog(
      onConfirm = {
        showResetDialog = false
        onResetAndReregister()
      },
      onDismiss = { showResetDialog = false },
    )
  }

  val brand = com.example.ui.theme.BrandTheme.colors
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(brand.backgroundGradient135)
      .safeDrawingPadding(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .align(Alignment.TopCenter),
    ) {
      SecurityTopBar(
        title = "Access Locked",
        subtitle = "ADMINISTRATOR REVOCATION",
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
          color = brand.errorBg,
          border = BorderStroke(1.5.dp, brand.error.copy(alpha = 0.4f)),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Block,
              contentDescription = null,
              tint = brand.error,
              modifier = Modifier.size(44.dp),
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = stringResource(R.string.error_device_revoked),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
          )
          Text(
            text = uiState.lastErrorDetail
              ?: "This device's authorization has been revoked from the Admin Panel. Security key generation and Vault access are permanently disabled until re-authorized.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        MonochromeCard {
          KeyValueRow(
            label = "Device ID",
            value = uiState.deviceIdentity?.deviceId ?: "Unknown",
            monospaceValue = true,
          )
          KeyValueRow(
            label = "Status",
            value = "REVOKED",
            monospaceValue = true,
          )
          KeyValueRow(
            label = "Admin Panel",
            value = AppSettings.ADMIN_PANEL_URL.removePrefix("https://"),
            monospaceValue = true,
          )
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          PrimaryActionButton(
            text = stringResource(R.string.action_reset_device),
            onClick = { showResetDialog = true },
            modifier = Modifier.testTag("revoked_reset_button"),
          )
          SecondaryActionButton(
            text = stringResource(R.string.action_check_status),
            icon = Icons.Rounded.Refresh,
            enabled = !uiState.isLoading,
            onClick = onCheckStatus,
            modifier = Modifier.testTag("revoked_check_status_button"),
          )
        }
      }
    }
  }
}
