package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Https
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.data.model.SecurityError
import com.example.data.model.SecurityUiState
import com.example.data.security.CryptoUtils
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonochromeCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SecurityFeedbackBanner
import com.example.ui.components.SecurityTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun RegistrationScreen(
  uiState: SecurityUiState,
  onBack: () -> Unit,
  onSubmit: (activationKey: String, deviceLabel: String) -> Unit,
  onCheckExistingRegistration: () -> Unit,
  onDismissBanner: () -> Unit,
) {
  var activationKey by rememberSaveable { mutableStateOf("") }
  var deviceLabel by rememberSaveable {
    mutableStateOf(
      "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim().ifBlank { "Android Admin Device" },
    )
  }
  val normalizedKey = remember(activationKey) { CryptoUtils.normalizeActivationKey(activationKey) }
  val isKeyFormatValid = remember(normalizedKey) { CryptoUtils.isValidActivationKeyFormat(normalizedKey) }
  val showKeyFormatHint = activationKey.isNotBlank() && !isKeyFormatValid

  val brand = com.example.ui.theme.BrandTheme.colors
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(brand.backgroundGradient135)
      .safeDrawingPadding()
      .imePadding(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .align(Alignment.TopCenter),
    ) {
      SecurityTopBar(
        title = "Device Registration",
        subtitle = "STEP 1 OF 3 • ACTIVATION KEY",
        onBack = onBack,
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        SecurityFeedbackBanner(
          error = uiState.lastError,
          errorDetail = uiState.lastErrorDetail,
          statusMessage = uiState.statusMessage,
          onDismiss = onDismissBanner,
        )

        if (uiState.lastError == SecurityError.ACTIVATION_KEY_ALREADY_USED) {
          SecondaryActionButton(
            text = "Check If Already Registered",
            icon = Icons.Rounded.Sync,
            enabled = !uiState.isLoading,
            onClick = onCheckExistingRegistration,
            modifier = Modifier.testTag("check_existing_registration_button"),
          )
        } else if (uiState.lastError == SecurityError.BACKEND_CONNECTION_FAILED) {
          SecondaryActionButton(
            text = "Retry Registration",
            icon = Icons.Rounded.Refresh,
            enabled = isKeyFormatValid && !uiState.isLoading,
            onClick = { onSubmit(normalizedKey, deviceLabel) },
            modifier = Modifier.testTag("retry_registration_button"),
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Authorize This Device",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "Enter the single-use, expiring activation key generated inside the Cloud Storage Admin Panel. Registration will generate a unique EC P-256 identity inside Android Keystore.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        MonochromeCard {
          Text(
            text = "DEVICE ACTIVATION KEY",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedTextField(
            value = activationKey,
            onValueChange = { input -> activationKey = input.uppercase().take(48) },
            placeholder = {
              Text(
                text = "RNV-ACT-XXXX-XXXX",
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
              )
            },
            leadingIcon = {
              Icon(imageVector = Icons.Outlined.Key, contentDescription = null)
            },
            singleLine = true,
            isError = showKeyFormatHint,
            supportingText = if (showKeyFormatHint) {
              {
                Text(
                  text = "Enter the full single-use key (letters, numbers, and hyphens).",
                  style = MaterialTheme.typography.labelSmall,
                  color = brand.error,
                )
              }
            } else null,
            textStyle = MaterialTheme.typography.titleMedium.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.SemiBold,
            ),
            keyboardOptions = KeyboardOptions(
              capitalization = KeyboardCapitalization.Characters,
              imeAction = ImeAction.Next,
            ),
            shape = com.example.ui.theme.BrandShapes.Input,
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = brand.focusRing,
              unfocusedBorderColor = brand.inputBorder,
              focusedTextColor = MaterialTheme.colorScheme.onSurface,
              unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
              focusedPlaceholderColor = brand.placeholder,
              unfocusedPlaceholderColor = brand.placeholder,
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("activation_key_input"),
          )

          Spacer(modifier = Modifier.height(18.dp))

          Text(
            text = "DEVICE LABEL",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedTextField(
            value = deviceLabel,
            onValueChange = { deviceLabel = it.take(40) },
            placeholder = { Text("e.g. Pixel 9 Pro — Admin") },
            leadingIcon = {
              Icon(imageVector = Icons.Outlined.Devices, contentDescription = null)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
              onDone = {
                if (isKeyFormatValid && !uiState.isLoading) {
                  onSubmit(normalizedKey, deviceLabel)
                }
              },
            ),
            shape = com.example.ui.theme.BrandShapes.Input,
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = brand.focusRing,
              unfocusedBorderColor = brand.inputBorder,
              focusedTextColor = MaterialTheme.colorScheme.onSurface,
              unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
              focusedPlaceholderColor = brand.placeholder,
              unfocusedPlaceholderColor = brand.placeholder,
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("device_label_input"),
          )
        }

        MonochromeCard {
          Text(
            text = "REGISTRATION HANDSHAKE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(8.dp))
          KeyValueRow(
            label = "Endpoint",
            value = uiState.settings.apiBaseUrl.removePrefix("https://").trimEnd('/'),
            monospaceValue = true,
            icon = Icons.Outlined.Https,
          )
          KeyValueRow(
            label = "Key Algorithm",
            value = "EC P-256 / SHA256",
            monospaceValue = true,
          )
          KeyValueRow(
            label = "Integrity Check",
            value = if (uiState.settings.rootDetectionEnabled) {
              if (uiState.rootCheckResult?.isRooted == true) "Warning" else "Verified"
            } else {
              "Disabled"
            },
            monospaceValue = true,
          )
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
            Spacer(modifier = Modifier.size(10.dp))
            Text(
              text = uiState.loadingMessage ?: "Contacting backend...",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        PrimaryActionButton(
          text = if (uiState.isLoading) "Registering..." else "Verify & Register Device",
          icon = Icons.Rounded.VerifiedUser,
          enabled = isKeyFormatValid && !uiState.isLoading,
          onClick = { onSubmit(normalizedKey, deviceLabel) },
          modifier = Modifier.testTag("submit_registration_button"),
        )

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}
