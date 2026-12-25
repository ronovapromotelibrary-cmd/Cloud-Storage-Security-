package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Https
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.SecurityUiState
import com.example.data.model.ThemePreference
import com.example.ui.components.MonochromeCard
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SecurityFeedbackBanner
import com.example.ui.components.SecurityTopBar
import com.example.ui.components.UnregisterConfirmDialog
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SettingsScreen(
  uiState: SecurityUiState,
  onSelectTheme: (ThemePreference) -> Unit,
  onToggleBiometric: (Boolean) -> Unit,
  onReauthenticateBiometric: () -> Unit,
  onToggleRequireBiometricReveal: (Boolean) -> Unit,
  onToggleScreenCaptureProtection: (Boolean) -> Unit,
  onToggleAutoClearClipboard: (Boolean) -> Unit,
  onToggleRootDetection: (Boolean) -> Unit,
  onSaveApiBaseUrl: (String) -> Boolean,
  onOpenAdminPanel: () -> Unit,
  onUnregisterDevice: () -> Unit,
  onDismissBanner: () -> Unit,
  onBack: (() -> Unit)? = null,
  isStandalone: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val brand = com.example.ui.theme.BrandTheme.colors
  val settings = uiState.settings
  var apiUrlInput by rememberSaveable(settings.apiBaseUrl) { mutableStateOf(settings.apiBaseUrl) }
  var showUnregisterDialog by remember { mutableStateOf(false) }

  if (showUnregisterDialog) {
    UnregisterConfirmDialog(
      onConfirm = {
        showUnregisterDialog = false
        onUnregisterDevice()
      },
      onDismiss = { showUnregisterDialog = false },
    )
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(brand.backgroundGradient135)
      .then(if (isStandalone) Modifier.safeDrawingPadding() else Modifier)
      .imePadding(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp),
    ) {
      SecurityTopBar(
        title = "Settings",
        subtitle = "SECURITY & PREFERENCES",
        onBack = onBack,
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        SecurityFeedbackBanner(
          error = uiState.lastError,
          errorDetail = uiState.lastErrorDetail,
          statusMessage = uiState.statusMessage,
          onDismiss = onDismissBanner,
        )

        // Appearance
        MonochromeCard {
          Text(
            text = "APPEARANCE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ThemePreference.entries.forEachIndexed { index, pref ->
              SegmentedButton(
                selected = settings.themePreference == pref,
                onClick = { onSelectTheme(pref) },
                shape = SegmentedButtonDefaults.itemShape(
                  index = index,
                  count = ThemePreference.entries.size,
                ),
                colors = SegmentedButtonDefaults.colors(
                  activeContainerColor = brand.activeChip,
                  activeContentColor = MaterialTheme.colorScheme.onSurface,
                  inactiveContainerColor = MaterialTheme.colorScheme.surface,
                  inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  activeBorderColor = brand.primaryActive,
                  inactiveBorderColor = brand.inputBorder,
                ),
                modifier = Modifier.testTag("theme_option_${pref.name.lowercase()}"),
              ) {
                Text(
                  text = pref.label,
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        // Biometrics
        MonochromeCard {
          Text(
            text = "BIOMETRIC AUTHENTICATION",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          SettingSwitchRow(
            title = "Enable Fingerprint / Biometric",
            subtitle = uiState.biometricStatusLabel,
            checked = settings.biometricEnabled,
            enabled = uiState.biometricAvailable || settings.biometricEnabled,
            onCheckedChange = onToggleBiometric,
            testTag = "setting_biometric_switch",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          SettingSwitchRow(
            title = "Require Biometric to Reveal & Copy",
            subtitle = "Masks key until verified with device sensor",
            checked = settings.requireBiometricToReveal,
            enabled = settings.biometricEnabled,
            onCheckedChange = onToggleRequireBiometricReveal,
            testTag = "setting_biometric_reveal_switch",
          )
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedButton(
            onClick = onReauthenticateBiometric,
            enabled = uiState.biometricAvailable,
            shape = com.example.ui.theme.BrandShapes.Button,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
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
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("setting_reauthenticate_button"),
          ) {
            androidx.compose.material3.Icon(
              imageVector = Icons.Rounded.Fingerprint,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Biometric Re-Authentication",
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // Device Hardening
        MonochromeCard {
          Text(
            text = "DEVICE SECURITY",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          SettingSwitchRow(
            title = "Screenshot & Recents Protection",
            subtitle = "Blocks screenshots & screen mirroring via FLAG_SECURE",
            checked = settings.screenCaptureProtection,
            enabled = true,
            onCheckedChange = onToggleScreenCaptureProtection,
            testTag = "setting_flag_secure_switch",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          SettingSwitchRow(
            title = "Auto-Clear Clipboard (30s)",
            subtitle = "Marks copied keys sensitive and clears automatically",
            checked = settings.autoClearClipboard,
            enabled = true,
            onCheckedChange = onToggleAutoClearClipboard,
            testTag = "setting_clipboard_switch",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          SettingSwitchRow(
            title = "Rooted Device Detection",
            subtitle = "Reports integrity status during verification",
            checked = settings.rootDetectionEnabled,
            enabled = true,
            onCheckedChange = onToggleRootDetection,
            testTag = "setting_root_detection_switch",
          )
        }

        // Backend Endpoint
        MonochromeCard {
          Text(
            text = "BACKEND HTTPS ENDPOINT",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Default matches ${AppSettings.ADMIN_PANEL_URL}. Only HTTPS URLs are permitted.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedTextField(
            value = apiUrlInput,
            onValueChange = { apiUrlInput = it },
            leadingIcon = {
              androidx.compose.material3.Icon(
                imageVector = Icons.Outlined.Https,
                contentDescription = null,
              )
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(
              fontFamily = JetBrainsMonoFontFamily,
            ),
            shape = com.example.ui.theme.BrandShapes.Input,
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = com.example.ui.theme.BrandTheme.colors.focusRing,
              unfocusedBorderColor = com.example.ui.theme.BrandTheme.colors.inputBorder,
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_api_url_input"),
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = { onSaveApiBaseUrl(apiUrlInput) },
              colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
              shape = com.example.ui.theme.BrandShapes.Button,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("settings_save_url_button"),
            ) {
              Text(
                text = stringResource(R.string.action_save),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }
            OutlinedButton(
              onClick = {
                apiUrlInput = AppSettings.DEFAULT_API_BASE_URL
                onSaveApiBaseUrl(AppSettings.DEFAULT_API_BASE_URL)
              },
              shape = com.example.ui.theme.BrandShapes.Button,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
              border = BorderStroke(1.dp, brand.inputBorder),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onBackground,
              ),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("settings_reset_url_button"),
            ) {
              Text(
                text = "Reset Default",
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        SecondaryActionButton(
          text = stringResource(R.string.action_open_admin_panel),
          icon = Icons.AutoMirrored.Rounded.OpenInNew,
          onClick = onOpenAdminPanel,
          modifier = Modifier.testTag("settings_open_admin_button"),
        )

        if (uiState.deviceIdentity != null) {
          SecondaryActionButton(
            text = stringResource(R.string.action_unregister),
            onClick = { showUnregisterDialog = true },
            modifier = Modifier.testTag("settings_unregister_button"),
          )
        }

        Spacer(modifier = Modifier.height(20.dp))
      }
    }
  }
}

@Composable
private fun SettingSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  enabled: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  val brand = com.example.ui.theme.BrandTheme.colors
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = enabled,
      colors = SwitchDefaults.colors(
        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
        checkedTrackColor = MaterialTheme.colorScheme.primary,
        uncheckedThumbColor = brand.disabledControl,
        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
        uncheckedBorderColor = brand.inputBorder,
        disabledCheckedThumbColor = brand.disabledBg,
        disabledCheckedTrackColor = brand.disabledControl,
        disabledUncheckedThumbColor = brand.disabledText.copy(alpha = 0.7f),
        disabledUncheckedTrackColor = brand.disabledBg.copy(alpha = 0.5f),
        disabledUncheckedBorderColor = brand.divider,
      ),
      modifier = Modifier.testTag(testTag),
    )
  }
}
