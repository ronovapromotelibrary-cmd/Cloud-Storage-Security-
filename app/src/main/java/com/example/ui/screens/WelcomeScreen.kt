package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Https
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.VaultEmblemBadge
import com.example.ui.theme.BrandShapes
import com.example.ui.theme.BrandTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun WelcomeScreen(
  isDarkTheme: Boolean,
  apiBaseUrl: String,
  onToggleTheme: () -> Unit,
  onRegisterDevice: () -> Unit,
  onOpenAdminPanel: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val brand = BrandTheme.colors
  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(brand.backgroundGradient135)
      .safeDrawingPadding(),
  ) {
    val isCompact = maxWidth < 380.dp
    val horizontalPadding = if (isCompact) 16.dp else 20.dp

    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .align(Alignment.TopCenter)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = horizontalPadding, vertical = 10.dp),
    ) {
      // Minimal warm header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          VaultEmblemBadge(size = 36.dp)
          Text(
            text = "RONOVA SECURITY",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            softWrap = false,
          )
        }
        Row {
          IconButton(
            onClick = onToggleTheme,
            modifier = Modifier.testTag("welcome_theme_toggle"),
          ) {
            Icon(
              imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
              contentDescription = stringResource(R.string.cd_toggle_theme),
              tint = brand.linkText,
            )
          }
          IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("welcome_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Settings,
              contentDescription = stringResource(R.string.cd_settings),
              tint = brand.linkText,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Warm Gold & Cream architectural hero card (zero black block!)
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .height(if (isCompact) 168.dp else 184.dp),
        shape = BrandShapes.Dialog,
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, brand.primaryActive.copy(alpha = 0.55f)),
      ) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.linearGradient(
                colors = if (brand.isDark) {
                  listOf(Color(0xFF2B220B), Color(0xFF3A2D0E), Color(0xFF241C09))
                } else {
                  listOf(Color(0xFFFFF8E0), Color(0xFFFFEEB3), Color(0xFFFFE07A))
                },
                start = Offset.Zero,
                end = Offset(900f, 600f),
              ),
            ),
        ) {
          // Subtle geometric security rings drawn cleanly with brand gold tones
          val ringColor = if (brand.isDark) {
            Color(0x33FFBF00)
          } else {
            Color(0x44B48300)
          }
          Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.86f, size.height * 0.36f)
            listOf(38.dp, 68.dp, 98.dp, 132.dp, 168.dp).forEachIndexed { idx, radius ->
              drawCircle(
                color = ringColor.copy(alpha = (0.35f - idx * 0.055f).coerceAtLeast(0.08f)),
                radius = radius.toPx(),
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
              )
            }
          }

          Column(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(horizontal = 20.dp, vertical = 18.dp),
          ) {
            Surface(
              shape = BrandShapes.Button,
              color = if (brand.isDark) Color(0x33FFBF00) else Color(0xCCFFFFFF),
              border = BorderStroke(1.dp, brand.inputBorder),
            ) {
              Text(
                text = "ADMIN AUTHENTICATOR • V1",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = brand.linkText,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                maxLines = 1,
                softWrap = false,
              )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "One-Time Security\nKey Generator",
              style = MaterialTheme.typography.displayMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Text(
        text = "Bind this Android device to the Cloud Storage Admin Panel using a hardware-backed identity and short-lived one-time security keys.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(18.dp))

      // Warm white feature card with gold/cream icon tiles
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = BrandShapes.Card,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
          WelcomeFeatureRow(
            icon = Icons.Outlined.Security,
            title = "Android Keystore Identity",
            subtitle = "EC P-256 private key never leaves secure hardware",
          )
          HorizontalDivider(color = brand.divider)
          WelcomeFeatureRow(
            icon = Icons.Outlined.Key,
            title = "5-Minute One-Time Keys",
            subtitle = "Signed HTTPS issuance with hash reuse prevention",
          )
          HorizontalDivider(color = brand.divider)
          WelcomeFeatureRow(
            icon = Icons.Outlined.Fingerprint,
            title = "On-Device Biometrics",
            subtitle = "Zero raw fingerprint data transmitted to servers",
          )
          HorizontalDivider(color = brand.divider)
          WelcomeFeatureRow(
            icon = Icons.Outlined.Https,
            title = "Strict TLS 1.2 / 1.3 Only",
            subtitle = apiBaseUrl,
            monospaceSubtitle = true,
          )
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      PrimaryActionButton(
        text = stringResource(R.string.action_register_device),
        icon = Icons.AutoMirrored.Rounded.ArrowForward,
        onClick = onRegisterDevice,
        modifier = Modifier.testTag("welcome_register_button"),
      )

      Spacer(modifier = Modifier.height(10.dp))

      SecondaryActionButton(
        text = stringResource(R.string.action_open_admin_panel),
        icon = Icons.AutoMirrored.Rounded.OpenInNew,
        onClick = onOpenAdminPanel,
        modifier = Modifier.testTag("welcome_open_admin_button"),
      )

      Spacer(modifier = Modifier.height(14.dp))

      Text(
        text = "Activation key required from ${AppSettings.ADMIN_PANEL_URL}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.CenterHorizontally),
      )

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun WelcomeFeatureRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  monospaceSubtitle: Boolean = false,
) {
  val brand = BrandTheme.colors
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      shape = BrandShapes.Button,
      color = brand.infoBg,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.size(38.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = brand.linkText,
          modifier = Modifier.size(19.dp),
        )
      }
    }
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = if (monospaceSubtitle) {
          MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
        } else {
          MaterialTheme.typography.bodySmall
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
