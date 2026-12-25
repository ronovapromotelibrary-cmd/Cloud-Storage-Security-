package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Https
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.model.SecurityUiState
import com.example.data.security.CryptoUtils
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonochromeCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SecurityFeedbackBanner
import com.example.ui.components.SecurityTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCountdownMmSs
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun BrowserAuthScreen(
  uiState: SecurityUiState,
  onBack: () -> Unit,
  onScanQrChallenge: () -> Unit,
  onFetchPendingRequest: () -> Unit,
  onPasteChallengePayload: (String) -> Boolean,
  onApproveChallenge: () -> Unit,
  onDenyChallenge: () -> Unit,
  onDismissBanner: () -> Unit,
) {
  var pastedPayload by rememberSaveable { mutableStateOf("") }
  val challenge = uiState.pendingBrowserChallenge
  val approval = uiState.lastBrowserApproval
  val identity = uiState.deviceIdentity
  val isChallengeExpired = challenge != null && uiState.browserChallengeRemainingSeconds <= 0L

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
        title = "Authenticate Browser",
        subtitle = "ADMIN PANEL LOGIN APPROVAL",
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

        // Active pending challenge card
        if (challenge != null) {
          MonochromeCard(highlighted = true) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              StatusPill(
                label = challenge.source.displayLabel,
                active = !isChallengeExpired,
                pulse = !isChallengeExpired,
              )
              Text(
                text = if (isChallengeExpired) "EXPIRED" else "EXP ${formatCountdownMmSs(uiState.browserChallengeRemainingSeconds)}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isChallengeExpired) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
              )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
              text = "Approve Admin Browser Sign-In",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Signing this challenge with your Android Keystore EC P-256 private key will authorize the browser session below. Your private key never leaves this device.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(6.dp))

            KeyValueRow(
              label = "Origin",
              value = challenge.origin,
              monospaceValue = true,
              icon = Icons.Outlined.Https,
            )
            KeyValueRow(
              label = "Browser",
              value = challenge.browserLabel,
              icon = Icons.Outlined.Language,
            )
            KeyValueRow(
              label = "Challenge ID",
              value = challenge.challengeId.take(24),
              monospaceValue = true,
              icon = Icons.Outlined.Security,
            )
            KeyValueRow(
              label = "Nonce Hash",
              value = CryptoUtils.shortFingerprint(CryptoUtils.sha256Hex(challenge.nonce)),
              monospaceValue = true,
            )
            KeyValueRow(
              label = "Biometric Gate",
              value = if (uiState.settings.biometricEnabled) "Required" else "Disabled",
              icon = Icons.Rounded.Fingerprint,
            )

            Spacer(modifier = Modifier.height(16.dp))

            PrimaryActionButton(
              text = when {
                uiState.isApprovingBrowserAuth -> "Signing & Verifying..."
                uiState.settings.biometricEnabled -> "Verify Biometric & Approve"
                else -> "Sign & Approve Browser"
              },
              icon = if (uiState.settings.biometricEnabled) Icons.Rounded.Fingerprint else Icons.Rounded.VerifiedUser,
              enabled = !isChallengeExpired && !uiState.isApprovingBrowserAuth,
              onClick = onApproveChallenge,
              modifier = Modifier.testTag("approve_browser_auth_button"),
            )

            Spacer(modifier = Modifier.height(8.dp))

            SecondaryActionButton(
              text = "Deny Request",
              icon = Icons.Rounded.Close,
              enabled = !uiState.isApprovingBrowserAuth,
              onClick = onDenyChallenge,
              modifier = Modifier.testTag("deny_browser_auth_button"),
            )
          }
        }

        // Last approved confirmation card
        if (approval != null && challenge == null) {
          MonochromeCard(highlighted = true) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
              )
              Column {
                Text(
                  text = "Browser Access Approved",
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Signed challenge verified by backend",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(6.dp))
            KeyValueRow(label = "Browser", value = approval.browserLabel, icon = Icons.Outlined.Language)
            KeyValueRow(label = "Origin", value = approval.origin, monospaceValue = true, icon = Icons.Outlined.Https)
            KeyValueRow(label = "Approved At", value = formatTimestamp(approval.approvedAtEpochMs), monospaceValue = true, icon = Icons.Outlined.Schedule)
            if (!approval.sessionId.isNullOrBlank()) {
              KeyValueRow(label = "Session ID", value = approval.sessionId.take(20), monospaceValue = true)
            }
          }
        }

        // Acquire challenge methods (QR scan / Backend poll / Paste deep link or JSON)
        MonochromeCard {
          Text(
            text = "CONNECT TO ADMIN BROWSER",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Open an authentication link from ${AppSettings.ADMIN_PANEL_URL}, scan the browser QR challenge, or check for a pending sign-in request.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(14.dp))

          PrimaryActionButton(
            text = "Scan QR Challenge",
            icon = Icons.Outlined.QrCodeScanner,
            enabled = !uiState.isLoading && !uiState.isApprovingBrowserAuth,
            onClick = onScanQrChallenge,
            modifier = Modifier.testTag("scan_qr_challenge_button"),
          )

          Spacer(modifier = Modifier.height(10.dp))

          SecondaryActionButton(
            text = if (uiState.isLoading) "Checking..." else "Check Pending Request",
            icon = Icons.Rounded.Refresh,
            enabled = !uiState.isLoading && !uiState.isApprovingBrowserAuth,
            onClick = onFetchPendingRequest,
            modifier = Modifier.testTag("fetch_pending_challenge_button"),
          )

          if (uiState.isLoading || uiState.isApprovingBrowserAuth) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = uiState.loadingMessage ?: "Processing...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        // Manual deep link / QR payload input
        MonochromeCard {
          Text(
            text = "DEEP LINK / QR PAYLOAD",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = pastedPayload,
            onValueChange = { pastedPayload = it },
            placeholder = {
              Text(
                text = "${AppSettings.ADMIN_PANEL_URL}/auth?...",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
              )
            },
            maxLines = 4,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
            shape = com.example.ui.theme.BrandShapes.Input,
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = com.example.ui.theme.BrandTheme.colors.focusRing,
              unfocusedBorderColor = com.example.ui.theme.BrandTheme.colors.inputBorder,
              focusedPlaceholderColor = com.example.ui.theme.BrandTheme.colors.placeholder,
              unfocusedPlaceholderColor = com.example.ui.theme.BrandTheme.colors.placeholder,
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("paste_challenge_input"),
          )
          Spacer(modifier = Modifier.height(10.dp))
          SecondaryActionButton(
            text = "Verify & Load Request",
            enabled = pastedPayload.isNotBlank() && !uiState.isApprovingBrowserAuth,
            onClick = {
              if (onPasteChallengePayload(pastedPayload)) {
                pastedPayload = ""
              }
            },
            modifier = Modifier.testTag("load_challenge_payload_button"),
          )
        }

        // Device signing identity summary
        if (identity != null) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
              KeyValueRow(
                label = "Signing Device",
                value = identity.deviceId,
                monospaceValue = true,
                icon = Icons.Outlined.Devices,
              )
              KeyValueRow(
                label = "Key Protection",
                value = identity.keystoreBacking,
                icon = Icons.Outlined.Security,
              )
              KeyValueRow(
                label = "Replay Guard",
                value = "Encrypted Nonce Log Active",
              )
            }
          }
        }

        TextButton(
          onClick = onBack,
          modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .height(48.dp)
            .testTag("browser_auth_back_to_vault"),
        ) {
          Text(
            text = "Return to Security Vault",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
  }
}
