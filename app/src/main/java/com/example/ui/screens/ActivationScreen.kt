package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.DeviceStatus
import com.example.data.model.SecurityError
import com.example.data.model.SecurityUiState
import com.example.data.security.CryptoUtils
import com.example.ui.components.BadgeTone
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonochromeCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SecurityFeedbackBanner
import com.example.ui.components.SecurityTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.UnregisterConfirmDialog
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ActivationScreen(
  uiState: SecurityUiState,
  onCheckApprovalStatus: () -> Unit,
  onActivateDevice: () -> Unit,
  onContinueAfterActivation: () -> Unit,
  onOpenAdminPanel: () -> Unit,
  onResetRegistration: () -> Unit,
  onDismissBanner: () -> Unit,
) {
  var showResetDialog by remember { mutableStateOf(false) }
  val identity = uiState.deviceIdentity
  val status = identity?.status ?: DeviceStatus.PENDING_APPROVAL
  val isActivated = status == DeviceStatus.ACTIVE && identity?.activationHandshakeCompleted == true
  val isAdminApproved = status == DeviceStatus.APPROVED ||
    status == DeviceStatus.ACTIVATION_REQUIRED ||
    status == DeviceStatus.ACTIVE
  val canActivate = status == DeviceStatus.APPROVED ||
    status == DeviceStatus.ACTIVATION_REQUIRED ||
    (status == DeviceStatus.ACTIVE && !isActivated)
  val showRetryConnection = uiState.lastError == SecurityError.BACKEND_CONNECTION_FAILED ||
    uiState.lastError == SecurityError.ENDPOINT_NOT_FOUND ||
    uiState.lastError == SecurityError.SERVER_ERROR ||
    uiState.lastError == SecurityError.RATE_LIMITED

  val statusTone = when {
    isActivated -> BadgeTone.SUCCESS
    canActivate -> BadgeTone.INFO
    status == DeviceStatus.REJECTED || status == DeviceStatus.REVOKED || status == DeviceStatus.EXPIRED -> BadgeTone.ERROR
    else -> BadgeTone.WARNING
  }
  val statusIcon = when {
    isActivated -> Icons.Rounded.CheckCircle
    canActivate -> Icons.Rounded.VerifiedUser
    status == DeviceStatus.REJECTED || status == DeviceStatus.REVOKED -> Icons.Rounded.Block
    else -> Icons.Outlined.HourglassTop
  }
  val statusTitle = when {
    isActivated -> "Device Activated"
    canActivate -> if (status == DeviceStatus.ACTIVATION_REQUIRED) {
      "Activation Handshake Required"
    } else {
      "Approved — Ready to Activate"
    }
    status == DeviceStatus.REJECTED -> "Device Approval Rejected"
    status == DeviceStatus.REVOKED -> "Device Access Revoked"
    status == DeviceStatus.EXPIRED -> "Registration Expired"
    else -> "Awaiting Admin Approval"
  }
  val statusBody = when {
    isActivated ->
      "Admin approval and cryptographic EC P-256 handshake are complete. Continue to finish securing this device."
    canActivate ->
      "Your Device ID has been approved in the Admin Panel. Tap Activate Device to complete the signed EC P-256 challenge-response handshake."
    status == DeviceStatus.REJECTED ->
      "An administrator denied approval for this Device ID. Contact your administrator or re-check status after updating approval."
    status == DeviceStatus.REVOKED ->
      "This device has been revoked in the Admin Panel. Activation is blocked until re-authorized."
    status == DeviceStatus.EXPIRED ->
      "This registration has expired. Check status or reset and register with a fresh activation key."
    else ->
      "Sign in to ${AppSettings.ADMIN_PANEL_URL} and approve the Device ID below. Once approved, tap Check Approval Status to unlock activation."
  }

  if (showResetDialog) {
    UnregisterConfirmDialog(
      onConfirm = {
        showResetDialog = false
        onResetRegistration()
      },
      onDismiss = { showResetDialog = false },
    )
  }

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
        title = "Device Activation",
        subtitle = if (isActivated) "STEP 2 OF 3 • ACTIVATED" else "STEP 2 OF 3 • ADMIN APPROVAL",
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        SecurityFeedbackBanner(
          error = uiState.lastError,
          errorDetail = uiState.lastErrorDetail,
          statusMessage = uiState.statusMessage,
          onDismiss = onDismissBanner,
        )

        MonochromeCard(highlighted = true) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.size(44.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = statusIcon,
                  contentDescription = statusTitle,
                  tint = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
            StatusPill(
              label = if (isActivated) "Activated" else status.displayLabel,
              active = isActivated || canActivate,
              pulse = status == DeviceStatus.PENDING_APPROVAL || canActivate,
              tone = statusTone,
            )
          }

          Spacer(modifier = Modifier.height(16.dp))

          Text(
            text = statusTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = statusBody,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Spacer(modifier = Modifier.height(18.dp))

          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.background,
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Text(
                text = "REGISTERED DEVICE ID",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = identity?.deviceId ?: "UNASSIGNED",
                style = MaterialTheme.typography.titleMedium.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onBackground,
              )
            }
          }
        }

        MonochromeCard {
          Text(
            text = "VERIFICATION CHECKLIST",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))
          ChecklistItem("Activation Key Verified", completed = identity != null)
          ChecklistItem(
            "Hardware Keystore Identity Created",
            completed = identity != null && identity.publicKeyFingerprint.isNotBlank(),
          )
          ChecklistItem("Registered With Backend", completed = identity != null)
          ChecklistItem(
            "Admin Panel Approval",
            completed = isAdminApproved,
          )
          ChecklistItem(
            "Device Activation Handshake",
            completed = isActivated,
          )
        }

        if (identity != null) {
          MonochromeCard {
            KeyValueRow(
              label = "Key Fingerprint",
              value = CryptoUtils.shortFingerprint(identity.publicKeyFingerprint),
              monospaceValue = true,
            )
            KeyValueRow(
              label = "Keystore Backing",
              value = identity.keystoreBacking,
            )
            KeyValueRow(
              label = "Registered",
              value = formatTimestamp(identity.registeredAtEpochMs),
              monospaceValue = true,
            )
          }
        }

        if (uiState.isLoading) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = uiState.loadingMessage ?: "Checking status...",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        when {
          canActivate -> {
            PrimaryActionButton(
              text = "Activate Device",
              icon = Icons.Rounded.VerifiedUser,
              enabled = !uiState.isLoading,
              onClick = onActivateDevice,
              modifier = Modifier.testTag("activate_device_button"),
            )
            SecondaryActionButton(
              text = "Check Approval Status",
              icon = Icons.Rounded.Refresh,
              enabled = !uiState.isLoading,
              onClick = onCheckApprovalStatus,
              modifier = Modifier.testTag("check_approval_button"),
            )
          }
          isActivated -> {
            PrimaryActionButton(
              text = stringResource(R.string.action_continue),
              icon = Icons.AutoMirrored.Rounded.ArrowForward,
              enabled = !uiState.isLoading,
              onClick = onContinueAfterActivation,
              modifier = Modifier.testTag("continue_after_activation_button"),
            )
            SecondaryActionButton(
              text = "Check Approval Status",
              icon = Icons.Rounded.Refresh,
              enabled = !uiState.isLoading,
              onClick = onCheckApprovalStatus,
              modifier = Modifier.testTag("check_approval_button"),
            )
          }
          showRetryConnection -> {
            PrimaryActionButton(
              text = stringResource(R.string.action_retry),
              icon = Icons.Rounded.Refresh,
              enabled = !uiState.isLoading,
              onClick = onCheckApprovalStatus,
              modifier = Modifier.testTag("activation_retry_connection_button"),
            )
            SecondaryActionButton(
              text = "Check Approval Status",
              icon = Icons.Rounded.Refresh,
              enabled = !uiState.isLoading,
              onClick = onCheckApprovalStatus,
              modifier = Modifier.testTag("check_approval_button"),
            )
          }
          else -> {
            PrimaryActionButton(
              text = "Check Approval Status",
              icon = Icons.Rounded.Refresh,
              enabled = !uiState.isLoading,
              onClick = onCheckApprovalStatus,
              modifier = Modifier.testTag("check_approval_button"),
            )
          }
        }

        SecondaryActionButton(
          text = stringResource(R.string.action_open_admin_panel),
          icon = Icons.AutoMirrored.Rounded.OpenInNew,
          onClick = onOpenAdminPanel,
          modifier = Modifier.testTag("activation_open_admin_button"),
        )

        TextButton(
          onClick = { showResetDialog = true },
          modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .testTag("activation_reset_button"),
        ) {
          Text(
            text = stringResource(R.string.action_reset_device),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
          )
        }

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}

@Composable
private fun ChecklistItem(
  label: String,
  completed: Boolean,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = if (completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
      contentDescription = null,
      tint = if (completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = if (completed) FontWeight.Medium else FontWeight.Normal,
      ),
      color = if (completed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
