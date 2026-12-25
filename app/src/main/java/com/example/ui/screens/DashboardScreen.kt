package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Https
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.ConnectionState
import com.example.data.model.DeviceStatus
import com.example.data.model.SecurityKeyRecord
import com.example.data.model.SecurityUiState
import com.example.data.security.CryptoUtils
import com.example.ui.components.ConnectionIndicatorRow
import com.example.ui.components.CountdownProgressRing
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonochromeCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecurityFeedbackBanner
import com.example.ui.components.SecurityTopBar
import com.example.ui.components.UnregisterConfirmDialog
import com.example.ui.components.formatTimeOnly
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun DashboardScreen(
  uiState: SecurityUiState,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onCopyKey: (SecurityKeyRecord) -> Unit,
  onToggleRevealKey: () -> Unit,
  onManualRefreshKey: () -> Unit,
  onAuthenticateBiometric: () -> Unit,
  onOpenBrowserAuth: () -> Unit,
  onScanBrowserQr: () -> Unit,
  onRenewDevice: () -> Unit,
  onOpenAdminPanel: () -> Unit,
  onUnregisterDevice: () -> Unit,
  onDismissBanner: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showUnregisterDialog by remember { mutableStateOf(false) }
  val identity = uiState.deviceIdentity
  val currentKey = uiState.currentKey
  val isOffline = uiState.connectionState == ConnectionState.OFFLINE
  val requiresBiometricGate = uiState.settings.biometricEnabled &&
    uiState.settings.requireBiometricToReveal &&
    !uiState.biometricVerifiedThisSession

  if (showUnregisterDialog) {
    UnregisterConfirmDialog(
      onConfirm = {
        showUnregisterDialog = false
        onUnregisterDevice()
      },
      onDismiss = { showUnregisterDialog = false },
    )
  }

  val brand = com.example.ui.theme.BrandTheme.colors
  Column(
    modifier = modifier
      .fillMaxSize()
      .background(brand.backgroundGradient135),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp),
    ) {
      SecurityTopBar(
        title = "Security Vault",
        subtitle = "ADMIN KEY GENERATOR",
        isDarkTheme = isDarkTheme,
        onToggleTheme = onToggleTheme,
        actions = {
          IconButton(
            onClick = onManualRefreshKey,
            enabled = !uiState.isLoading,
            modifier = Modifier.testTag("dashboard_refresh_icon_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = stringResource(R.string.cd_refresh_key),
              tint = MaterialTheme.colorScheme.onBackground,
            )
          }
        },
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        ConnectionIndicatorRow(
          connectionState = uiState.connectionState,
          deviceStatus = identity?.status ?: DeviceStatus.UNREGISTERED,
          latencyMs = uiState.lastLatencyMs,
        )

        SecurityFeedbackBanner(
          error = uiState.lastError,
          errorDetail = uiState.lastErrorDetail,
          statusMessage = uiState.statusMessage,
          onDismiss = onDismissBanner,
        )

        // Primary One-Time Security Key Card
        MonochromeCard(highlighted = true) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "CURRENT SECURITY API KEY",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = when {
                  currentKey == null -> "No active key issued"
                  uiState.isKeyExpired -> "Key expired — renew required"
                  else -> "One-time use • Valid until ${formatTimeOnly(currentKey.expiresAtEpochMs)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            CountdownProgressRing(
              progress = if (currentKey != null) uiState.keyProgressFraction else 0f,
              remainingSeconds = uiState.keyRemainingSeconds,
              isExpired = currentKey == null || uiState.isKeyExpired,
            )
          }

          Spacer(modifier = Modifier.height(18.dp))

          // Key display surface
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("security_key_display"),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(
              width = 1.dp,
              color = if (currentKey != null && !uiState.isKeyExpired) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
              } else {
                MaterialTheme.colorScheme.outline
              },
            ),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              AnimatedContent(
                targetState = Triple(currentKey, uiState.isKeyRevealed, requiresBiometricGate),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "key_reveal_transition",
              ) { (key, revealed, gated) ->
                val displayText = when {
                  key == null -> "RNV-SEC-••••-••••-••••"
                  gated -> "LOCKED • VERIFY BIOMETRIC"
                  revealed -> key.keyValue
                  else -> CryptoUtils.maskSecurityKey(key.keyValue)
                }
                Text(
                  text = displayText,
                  style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (key != null && !gated && revealed) 16.sp else 14.sp,
                    letterSpacing = 1.1.sp,
                  ),
                  color = if (key == null || uiState.isKeyExpired) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  } else {
                    MaterialTheme.colorScheme.onBackground
                  },
                  textAlign = TextAlign.Start,
                )
              }

              IconButton(
                onClick = {
                  if (requiresBiometricGate) {
                    onAuthenticateBiometric()
                  } else {
                    onToggleRevealKey()
                  }
                },
                enabled = currentKey != null,
                modifier = Modifier.testTag("toggle_key_visibility_button"),
              ) {
                Icon(
                  imageVector = when {
                    requiresBiometricGate -> Icons.Rounded.Fingerprint
                    uiState.isKeyRevealed -> Icons.Rounded.VisibilityOff
                    else -> Icons.Rounded.Visibility
                  },
                  contentDescription = stringResource(R.string.cd_toggle_key_visibility),
                  tint = MaterialTheme.colorScheme.onBackground,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          // Primary Copy & Renew buttons
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = {
                when {
                  requiresBiometricGate -> onAuthenticateBiometric()
                  currentKey != null -> onCopyKey(currentKey)
                }
              },
              enabled = currentKey != null && !uiState.isKeyExpired && !uiState.isLoading,
              shape = com.example.ui.theme.BrandShapes.Button,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = brand.disabledBg,
                disabledContentColor = brand.disabledText,
              ),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("copy_key_button"),
            ) {
              Icon(
                imageVector = if (requiresBiometricGate) Icons.Rounded.Fingerprint else Icons.Rounded.ContentCopy,
                contentDescription = stringResource(R.string.cd_copy_key),
                modifier = Modifier.size(17.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (requiresBiometricGate) "Unlock" else stringResource(R.string.action_copy_key),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }

            OutlinedButton(
              onClick = onManualRefreshKey,
              enabled = !uiState.isLoading,
              shape = com.example.ui.theme.BrandShapes.Button,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
              border = BorderStroke(
                1.dp,
                if (!uiState.isLoading) brand.inputBorder else brand.disabledControl,
              ),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onBackground,
                disabledContainerColor = brand.softSurfaceAlt,
                disabledContentColor = brand.disabledText,
              ),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("renew_key_button"),
            ) {
              if (uiState.isLoading) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.primary,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = null,
                  modifier = Modifier.size(17.dp),
                )
              }
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (currentKey == null) "Issue Key" else stringResource(R.string.action_renew_key),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          if (currentKey != null) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "SHA-256: ${CryptoUtils.shortFingerprint(currentKey.keyHashSha256)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "USED: ${uiState.usedKeyCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          if (isOffline) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.WifiOff,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "Backend offline — new security keys cannot be issued until HTTPS connection is restored.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        // Admin Panel Browser Authentication Card
        MonochromeCard(highlighted = uiState.pendingBrowserChallenge != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.weight(1f),
            ) {
              Surface(
                shape = com.example.ui.theme.BrandShapes.Button,
                color = brand.infoBg,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.size(42.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = null,
                    tint = brand.linkText,
                  )
                }
              }
              Column {
                Text(
                  text = "Authenticate Admin Browser",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = if (uiState.pendingBrowserChallenge != null) {
                    "Pending login request ready to sign"
                  } else {
                    "Approve browser sign-in via App Link or QR"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = onOpenBrowserAuth,
              shape = com.example.ui.theme.BrandShapes.Button,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("dashboard_browser_auth_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Language,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (uiState.pendingBrowserChallenge != null) "Review" else "Authenticate",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }
            OutlinedButton(
              onClick = onScanBrowserQr,
              shape = com.example.ui.theme.BrandShapes.Button,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
              border = BorderStroke(1.dp, brand.inputBorder),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onBackground,
              ),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("dashboard_scan_qr_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.QrCodeScanner,
                contentDescription = "Scan QR challenge",
                tint = brand.linkText,
                modifier = Modifier.size(17.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Scan QR",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }

        // Biometric Authentication Action Card
        MonochromeCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.weight(1f),
            ) {
              Surface(
                shape = com.example.ui.theme.BrandShapes.Button,
                color = brand.infoBg,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.size(42.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    tint = brand.linkText,
                  )
                }
              }
              Column {
                Text(
                  text = "Fingerprint Authentication",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = if (uiState.biometricVerifiedThisSession) {
                    "Verified for this session"
                  } else {
                    uiState.biometricStatusLabel
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedButton(
              onClick = onAuthenticateBiometric,
              enabled = uiState.biometricAvailable,
              shape = com.example.ui.theme.BrandShapes.Button,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
              border = BorderStroke(
                1.dp,
                if (uiState.biometricAvailable) brand.inputBorder else brand.disabledControl,
              ),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onBackground,
                disabledContainerColor = brand.softSurfaceAlt,
                disabledContentColor = brand.disabledText,
              ),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("dashboard_biometric_button"),
            ) {
              Text(
                text = if (uiState.biometricVerifiedThisSession) "Re-Verify" else "Verify",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }

        // Device Telemetry Card
        MonochromeCard {
          Text(
            text = "PERSISTENT DEVICE IDENTITY",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Keystore registration persists across browser cache clears, cookie deletes, and app restarts.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          KeyValueRow(
            label = "Device ID",
            value = identity?.deviceId ?: "Unregistered",
            monospaceValue = true,
            icon = Icons.Outlined.Devices,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Key Expiry Time",
            value = formatTimestamp(currentKey?.expiresAtEpochMs),
            monospaceValue = true,
            icon = Icons.Outlined.Schedule,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Last Verified",
            value = formatTimestamp(identity?.lastVerifiedAtEpochMs),
            monospaceValue = true,
            icon = Icons.Outlined.VerifiedUser,
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          KeyValueRow(
            label = "Admin Panel",
            value = AppSettings.ADMIN_PANEL_URL.removePrefix("https://"),
            monospaceValue = true,
            icon = Icons.Outlined.Https,
          )
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedButton(
            onClick = onRenewDevice,
            enabled = !uiState.isLoading && identity?.status == DeviceStatus.ACTIVE,
            shape = com.example.ui.theme.BrandShapes.Button,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            border = BorderStroke(
              1.dp,
              if (!uiState.isLoading && identity?.status == DeviceStatus.ACTIVE) brand.inputBorder else brand.disabledControl,
            ),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onBackground,
              disabledContainerColor = brand.softSurfaceAlt,
              disabledContentColor = brand.disabledText,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("dashboard_renew_device_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Renew Device",
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              softWrap = false,
            )
          }
        }

        PrimaryActionButton(
          text = stringResource(R.string.action_open_admin_panel),
          icon = Icons.AutoMirrored.Rounded.OpenInNew,
          onClick = onOpenAdminPanel,
          modifier = Modifier.testTag("dashboard_open_admin_button"),
        )

        TextButton(
          onClick = { showUnregisterDialog = true },
          modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .height(48.dp)
            .testTag("dashboard_unregister_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Logout,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Logout / Unregister Device",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Spacer(modifier = Modifier.height(8.dp))
      }
    }
  }
}
