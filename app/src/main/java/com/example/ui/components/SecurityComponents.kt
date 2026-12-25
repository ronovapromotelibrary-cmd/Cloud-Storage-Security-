package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ConnectionState
import com.example.data.model.DeviceStatus
import com.example.data.model.SecurityError
import com.example.ui.theme.BrandShapes
import com.example.ui.theme.BrandTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BadgeTone {
  SUCCESS,
  WARNING,
  ERROR,
  INFO,
  NEUTRAL,
}

fun formatCountdownMmSs(seconds: Long): String {
  val safe = seconds.coerceAtLeast(0L)
  val mins = safe / 60L
  val secs = safe % 60L
  return String.format(Locale.US, "%02d:%02d", mins, secs)
}

fun formatTimestamp(epochMs: Long?): String {
  if (epochMs == null || epochMs <= 0L) return "Never"
  val formatter = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US)
  return formatter.format(Date(epochMs))
}

fun formatTimeOnly(epochMs: Long?): String {
  if (epochMs == null || epochMs <= 0L) return "--:--:--"
  val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
  return formatter.format(Date(epochMs))
}

@Composable
fun MonochromeCard(
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
  content: @Composable ColumnScope.() -> Unit,
) {
  val brand = BrandTheme.colors
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = BrandShapes.Card,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(
      width = if (highlighted) 1.5.dp else 1.dp,
      color = if (highlighted) brand.primaryActive else MaterialTheme.colorScheme.outline,
    ),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      content = content,
    )
  }
}

@Composable
fun SecurityTopBar(
  title: String,
  subtitle: String? = null,
  onBack: (() -> Unit)? = null,
  onToggleTheme: (() -> Unit)? = null,
  isDarkTheme: Boolean = false,
  actions: @Composable (() -> Unit)? = null,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (onBack != null) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.testTag("top_bar_back_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = stringResource(R.string.cd_navigate_back),
          tint = MaterialTheme.colorScheme.onBackground,
        )
      }
    } else {
      Spacer(modifier = Modifier.width(12.dp))
    }

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (onToggleTheme != null) {
      IconButton(
        onClick = onToggleTheme,
        modifier = Modifier.testTag("theme_toggle_button"),
      ) {
        Icon(
          imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
          contentDescription = stringResource(R.string.cd_toggle_theme),
          tint = BrandTheme.colors.linkText,
        )
      }
    }

    actions?.invoke()
  }
}

@Composable
fun VaultEmblemBadge(
  size: Dp = 56.dp,
  modifier: Modifier = Modifier,
) {
  val brand = BrandTheme.colors
  Surface(
    modifier = modifier.size(size),
    shape = RoundedCornerShape(size * 0.28f),
    color = Color.Transparent,
    border = BorderStroke(1.2.dp, brand.primaryActive),
  ) {
    Box(
      modifier = Modifier
        .background(
          Brush.linearGradient(
            colors = listOf(
              MaterialTheme.colorScheme.primary,
              brand.primaryHover,
            ),
          ),
        ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.Shield,
        contentDescription = stringResource(R.string.cd_app_emblem),
        tint = Color.White,
        modifier = Modifier.size(size * 0.6f),
      )
      Icon(
        imageVector = Icons.Rounded.VpnKey,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier
          .size(size * 0.28f)
          .padding(top = 1.dp),
      )
    }
  }
}

@Composable
fun StatusPill(
  label: String,
  active: Boolean,
  pulse: Boolean = false,
  tone: BadgeTone? = null,
  modifier: Modifier = Modifier,
) {
  val brand = BrandTheme.colors
  val resolvedTone = tone ?: if (active) BadgeTone.SUCCESS else BadgeTone.WARNING

  val (bgColor, fgColor, borderColor) = when (resolvedTone) {
    BadgeTone.SUCCESS -> Triple(brand.successBg, brand.success, brand.success.copy(alpha = 0.25f))
    BadgeTone.WARNING -> Triple(brand.warningBg, brand.warning, brand.inputBorder)
    BadgeTone.ERROR -> Triple(brand.errorBg, brand.error, brand.error.copy(alpha = 0.25f))
    BadgeTone.INFO -> Triple(brand.infoBg, brand.info, MaterialTheme.colorScheme.outline)
    BadgeTone.NEUTRAL -> Triple(brand.disabledBg.copy(alpha = 0.45f), MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.outline)
  }

  val infiniteTransition = rememberInfiniteTransition(label = "status_pulse")
  val pulseAlpha by infiniteTransition.animateFloat(
    initialValue = 1f,
    targetValue = if (pulse && active) 0.28f else 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1000, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "pulse_alpha",
  )

  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = bgColor,
    border = BorderStroke(width = 1.dp, color = borderColor),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier = Modifier
          .size(6.dp)
          .alpha(pulseAlpha)
          .background(color = fgColor, shape = CircleShape),
      )
      Text(
        text = label.uppercase(Locale.US),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = fgColor,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun ConnectionIndicatorRow(
  connectionState: ConnectionState,
  deviceStatus: DeviceStatus,
  latencyMs: Long?,
) {
  val deviceTone = when (deviceStatus) {
    DeviceStatus.ACTIVE -> BadgeTone.SUCCESS
    DeviceStatus.APPROVED, DeviceStatus.ACTIVATION_REQUIRED -> BadgeTone.INFO
    DeviceStatus.PENDING_APPROVAL -> BadgeTone.WARNING
    DeviceStatus.REJECTED, DeviceStatus.REVOKED, DeviceStatus.EXPIRED -> BadgeTone.ERROR
    DeviceStatus.UNREGISTERED -> BadgeTone.NEUTRAL
  }
  val connTone = when (connectionState) {
    ConnectionState.ONLINE -> BadgeTone.SUCCESS
    ConnectionState.SYNCING -> BadgeTone.INFO
    ConnectionState.OFFLINE -> BadgeTone.ERROR
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    StatusPill(
      label = deviceStatus.displayLabel,
      active = deviceStatus == DeviceStatus.ACTIVE,
      tone = deviceTone,
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (latencyMs != null && connectionState == ConnectionState.ONLINE) {
        Text(
          text = "${latencyMs}ms",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          softWrap = false,
        )
      }
      StatusPill(
        label = connectionState.displayLabel,
        active = connectionState == ConnectionState.ONLINE,
        pulse = connectionState == ConnectionState.ONLINE || connectionState == ConnectionState.SYNCING,
        tone = connTone,
      )
    }
  }
}

@Composable
fun CountdownProgressRing(
  progress: Float,
  remainingSeconds: Long,
  isExpired: Boolean,
  size: Dp = 70.dp,
  modifier: Modifier = Modifier,
) {
  val brand = BrandTheme.colors
  val animatedProgress by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 350, easing = LinearEasing),
    label = "countdown_progress",
  )
  val trackColor = MaterialTheme.colorScheme.outline
  val activeColor = when {
    isExpired -> brand.error
    remainingSeconds <= 30L -> brand.warning
    else -> MaterialTheme.colorScheme.primary
  }

  Box(
    modifier = modifier.size(size),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(size)) {
      val strokePx = 4.5.dp.toPx()
      val inset = strokePx / 2f
      val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )
      drawArc(
        color = activeColor,
        startAngle = -90f,
        sweepAngle = 360f * animatedProgress,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = if (isExpired) "00:00" else formatCountdownMmSs(remainingSeconds),
        style = MaterialTheme.typography.titleSmall.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
        ),
        color = if (isExpired) brand.error else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
      )
      Text(
        text = if (isExpired) "EXP" else "TTL",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun KeyValueRow(
  label: String,
  value: String,
  monospaceValue: Boolean = false,
  icon: ImageVector? = null,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.weight(0.44f),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = BrandTheme.colors.linkText,
          modifier = Modifier.size(16.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Text(
      text = value,
      style = if (monospaceValue) {
        MaterialTheme.typography.bodySmall.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.Medium,
        )
      } else {
        MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
      },
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(0.56f),
    )
  }
}

@Composable
fun SecurityFeedbackBanner(
  error: SecurityError?,
  errorDetail: String?,
  statusMessage: String?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val brand = BrandTheme.colors
  AnimatedVisibility(
    visible = error != null || !statusMessage.isNullOrBlank(),
    enter = fadeIn(tween(200)),
    exit = fadeOut(tween(150)),
    modifier = modifier,
  ) {
    val isError = error != null
    val isWarning = error == SecurityError.DEVICE_PENDING_APPROVAL ||
      error == SecurityError.SECURITY_KEY_EXPIRED ||
      error == SecurityError.EXPIRED_ACTIVATION_KEY ||
      error == SecurityError.RATE_LIMITED
    val (bg, fg, border) = when {
      isWarning -> Triple(brand.warningBg, brand.warning, brand.inputBorder)
      isError -> Triple(brand.errorBg, brand.error, brand.error.copy(alpha = 0.3f))
      else -> Triple(brand.successBg, brand.success, brand.success.copy(alpha = 0.3f))
    }

    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .testTag(if (isError) "error_banner" else "status_banner"),
      shape = BrandShapes.Card,
      color = bg,
      border = BorderStroke(width = 1.dp, color = border),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = fg,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (isError) error.userMessage else statusMessage.orEmpty(),
            style = MaterialTheme.typography.titleSmall,
            color = fg,
          )
          if (isError && !errorDetail.isNullOrBlank()) {
            Text(
              text = errorDetail,
              style = MaterialTheme.typography.bodySmall,
              color = fg.copy(alpha = 0.85f),
            )
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("dismiss_banner_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = "Dismiss message",
            tint = fg,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
fun PrimaryActionButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: ImageVector? = null,
) {
  val brand = BrandTheme.colors
  Button(
    onClick = onClick,
    enabled = enabled,
    shape = BrandShapes.Button,
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      disabledContainerColor = brand.disabledBg,
      disabledContentColor = brand.disabledText,
    ),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 50.dp),
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun SecondaryActionButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: ImageVector? = null,
) {
  val brand = BrandTheme.colors
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = BrandShapes.Button,
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
    border = BorderStroke(1.dp, if (enabled) brand.inputBorder else brand.disabledControl),
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onBackground,
      disabledContainerColor = brand.softSurfaceAlt,
      disabledContentColor = brand.disabledText,
    ),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp),
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (enabled) brand.linkText else brand.disabledText,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun UnregisterConfirmDialog(
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val brand = BrandTheme.colors
  AlertDialog(
    onDismissRequest = onDismiss,
    shape = BrandShapes.Dialog,
    containerColor = MaterialTheme.colorScheme.surface,
    tonalElevation = 0.dp,
    title = {
      Text(
        text = "Unregister This Device?",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    },
    text = {
      Text(
        text = "This will notify the backend, permanently delete this device's Android Keystore cryptographic identity, and clear all encrypted session data. A new activation key from the Admin Panel will be required to register again.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        shape = BrandShapes.Button,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = brand.error,
          contentColor = Color.White,
        ),
        modifier = Modifier
          .heightIn(min = 44.dp)
          .testTag("confirm_unregister_button"),
      ) {
        Text(
          text = stringResource(R.string.action_unregister),
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_unregister_button"),
      ) {
        Text(
          text = stringResource(R.string.action_cancel),
          color = brand.linkText,
          maxLines = 1,
          softWrap = false,
        )
      }
    },
  )
}

enum class MainNavDestination(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Rounded.Shield, Icons.Outlined.Shield),
  DEVICE_INFO("device_info", R.string.nav_device_info, Icons.Rounded.Devices, Icons.Outlined.Devices),
  SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings),
}

@Composable
fun SecurityBottomBar(
  currentRoute: String,
  onNavigate: (String) -> Unit,
) {
  val brand = BrandTheme.colors
  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    NavigationBar(
      containerColor = MaterialTheme.colorScheme.surface,
      tonalElevation = 0.dp,
    ) {
      MainNavDestination.entries.forEach { dest ->
        val selected = currentRoute == dest.route
        NavigationBarItem(
          selected = selected,
          onClick = { onNavigate(dest.route) },
          modifier = Modifier.testTag("bottom_nav_${dest.route}"),
          icon = {
            Icon(
              imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
              contentDescription = stringResource(dest.labelRes),
            )
          },
          label = {
            Text(
              text = stringResource(dest.labelRes),
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
              ),
              maxLines = 1,
              softWrap = false,
            )
          },
          colors = NavigationBarItemDefaults.colors(
            selectedIconColor = brand.linkHover,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = brand.activeChip,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        )
      }
    }
  }
}
