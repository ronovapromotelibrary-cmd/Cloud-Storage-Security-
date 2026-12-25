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
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Fingerprint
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
import com.example.ui.components.SecurityFeedbackBanner
import com.example.ui.components.SecurityTopBar

@Composable
fun BiometricSetupScreen(
  uiState: SecurityUiState,
  onTriggerBiometricEnrollmentTest: () -> Unit,
  onSkipBiometric: () -> Unit,
  onDismissBanner: () -> Unit,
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
        title = "Biometric Protection",
        subtitle = "STEP 3 OF 3 • HARDWARE VERIFICATION",
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        SecurityFeedbackBanner(
          error = uiState.lastError,
          errorDetail = uiState.lastErrorDetail,
          statusMessage = uiState.statusMessage,
          onDismiss = onDismissBanner,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
          modifier = Modifier.size(116.dp),
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Fingerprint,
              contentDescription = stringResource(R.string.cd_biometric_verify),
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(56.dp),
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "Protect Your Security Vault",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
          )
          Text(
            text = "Require fingerprint or biometric verification to unlock and copy one-time admin keys. Biometric templates never leave your device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        MonochromeCard {
          KeyValueRow(
            label = "Hardware Status",
            value = uiState.biometricStatusLabel,
            icon = Icons.Outlined.VerifiedUser,
          )
          KeyValueRow(
            label = "Data Privacy",
            value = "On-Device Only",
            icon = Icons.Outlined.Lock,
          )
          KeyValueRow(
            label = "Keystore Binding",
            value = "AES-256-GCM / EC",
            monospaceValue = true,
          )
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          PrimaryActionButton(
            text = stringResource(R.string.action_enable_biometric),
            icon = Icons.Rounded.Fingerprint,
            enabled = uiState.biometricAvailable,
            onClick = onTriggerBiometricEnrollmentTest,
            modifier = Modifier.testTag("enable_biometric_button"),
          )

          SecondaryActionButton(
            text = if (uiState.biometricAvailable) {
              stringResource(R.string.action_skip_for_now)
            } else {
              stringResource(R.string.action_continue)
            },
            onClick = onSkipBiometric,
            modifier = Modifier.testTag("skip_biometric_button"),
          )
        }

        Spacer(modifier = Modifier.height(8.dp))
      }
    }
  }
}
