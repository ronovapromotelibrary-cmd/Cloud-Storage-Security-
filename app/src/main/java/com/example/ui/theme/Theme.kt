package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemePreference

@Immutable
data class BrandExtendedColors(
  val primaryHover: Color,
  val primaryActive: Color,
  val focusRing: Color,
  val softSurfaceAlt: Color,
  val activeChip: Color,
  val disabledBg: Color,
  val disabledText: Color,
  val disabledControl: Color,
  val linkText: Color,
  val linkHover: Color,
  val placeholder: Color,
  val inputBorder: Color,
  val divider: Color,
  val modalOverlay: Color,
  val success: Color,
  val successBg: Color,
  val warning: Color,
  val warningBg: Color,
  val error: Color,
  val errorBg: Color,
  val info: Color,
  val infoBg: Color,
  val gradientStart: Color,
  val gradientMid: Color,
  val gradientEnd: Color,
  val isDark: Boolean,
) {
  val backgroundGradient135: Brush
    get() = Brush.linearGradient(
      colors = listOf(gradientStart, gradientMid, gradientEnd),
      start = Offset.Zero,
      end = Offset(1200f, 1200f),
    )
}

private val LightExtendedColors = BrandExtendedColors(
  primaryHover = GoldHover,
  primaryActive = GoldActive,
  focusRing = GoldFocus,
  softSurfaceAlt = CreamSoftSurfaceAlt,
  activeChip = CreamActiveChip,
  disabledBg = CreamDisabledBg,
  disabledText = DisabledBronzeText,
  disabledControl = ControlDisabled,
  linkText = GoldLinkText,
  linkHover = GoldLinkHover,
  placeholder = PlaceholderBronze,
  inputBorder = BorderInputGold,
  divider = DividerGold,
  modalOverlay = ModalOverlayScrim,
  success = StatusSuccess,
  successBg = StatusSuccessBg,
  warning = StatusWarning,
  warningBg = StatusWarningBg,
  error = StatusError,
  errorBg = StatusErrorBg,
  info = StatusInfo,
  infoBg = StatusInfoBg,
  gradientStart = CreamBackground,
  gradientMid = CreamSoftSurface,
  gradientEnd = CreamActiveChip,
  isDark = false,
)

private val DarkExtendedColors = BrandExtendedColors(
  primaryHover = GoldHover,
  primaryActive = GoldActive,
  focusRing = GoldPrimary,
  softSurfaceAlt = DarkGoldSurfaceAlt,
  activeChip = DarkGoldSurfaceAlt,
  disabledBg = DarkGoldSurfaceSoft,
  disabledText = DarkGoldTextMuted,
  disabledControl = DarkGoldBorder,
  linkText = GoldPrimary,
  linkHover = GoldHover,
  placeholder = DarkGoldTextMuted,
  inputBorder = DarkGoldBorder,
  divider = DarkGoldDivider,
  modalOverlay = Color(0x99000000),
  success = DarkSuccess,
  successBg = DarkSuccessBg,
  warning = DarkWarning,
  warningBg = DarkWarningBg,
  error = DarkError,
  errorBg = DarkErrorBg,
  info = DarkInfo,
  infoBg = DarkInfoBg,
  gradientStart = DarkGoldBg,
  gradientMid = DarkGoldSurface,
  gradientEnd = DarkGoldSurfaceSoft,
  isDark = true,
)

val LocalBrandColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
  primary = GoldPrimary,
  onPrimary = GoldOnPrimary,
  primaryContainer = CreamActiveChip,
  onPrimaryContainer = EspressoInk,
  secondary = DarkUmberText,
  onSecondary = PureWhite,
  secondaryContainer = CreamSoftSurface,
  onSecondaryContainer = EspressoInk,
  tertiary = GoldLinkText,
  onTertiary = PureWhite,
  background = CreamBackground,
  onBackground = EspressoInk,
  surface = PureWhite,
  onSurface = EspressoInk,
  surfaceVariant = CreamSoftSurface,
  onSurfaceVariant = MutedBronzeText,
  surfaceContainerLowest = PureWhite,
  surfaceContainerLow = CreamBackgroundFallback,
  surfaceContainer = CreamSoftSurfaceAlt,
  surfaceContainerHigh = CreamSoftSurface,
  surfaceContainerHighest = CreamActiveChip,
  outline = BorderGold,
  outlineVariant = DividerGold,
  inverseSurface = EspressoInk,
  inverseOnSurface = PureWhite,
  error = StatusError,
  onError = PureWhite,
  errorContainer = StatusErrorBg,
  onErrorContainer = StatusError,
  scrim = ModalOverlayScrim,
)

private val DarkColorScheme = darkColorScheme(
  primary = GoldPrimary,
  onPrimary = EspressoInk,
  primaryContainer = DarkGoldSurfaceAlt,
  onPrimaryContainer = DarkGoldTextPrimary,
  secondary = DarkGoldTextSecondary,
  onSecondary = DarkGoldBg,
  secondaryContainer = DarkGoldSurfaceSoft,
  onSecondaryContainer = DarkGoldTextPrimary,
  tertiary = GoldHover,
  onTertiary = DarkGoldBg,
  background = DarkGoldBg,
  onBackground = DarkGoldTextPrimary,
  surface = DarkGoldSurface,
  onSurface = DarkGoldTextPrimary,
  surfaceVariant = DarkGoldSurfaceSoft,
  onSurfaceVariant = DarkGoldTextMuted,
  surfaceContainerLowest = DarkGoldBg,
  surfaceContainerLow = DarkGoldSurface,
  surfaceContainer = DarkGoldSurfaceSoft,
  surfaceContainerHigh = DarkGoldSurfaceAlt,
  surfaceContainerHighest = DarkGoldBorder,
  outline = DarkGoldBorder,
  outlineVariant = DarkGoldDivider,
  inverseSurface = CreamSoftSurface,
  inverseOnSurface = EspressoInk,
  error = DarkError,
  onError = DarkGoldBg,
  errorContainer = DarkErrorBg,
  onErrorContainer = DarkError,
  scrim = Color(0x99000000),
)

// Exact requested corner radii: Button/Input 10dp, Card 14dp, Modal/Dialog 16dp
val AppShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(16.dp),
  extraLarge = RoundedCornerShape(18.dp),
)

object BrandShapes {
  val Button = RoundedCornerShape(10.dp)
  val Input = RoundedCornerShape(10.dp)
  val Card = RoundedCornerShape(14.dp)
  val Dialog = RoundedCornerShape(16.dp)
}

@Composable
fun CloudStorageSecurityTheme(
  themePreference: ThemePreference = ThemePreference.LIGHT,
  content: @Composable () -> Unit,
) {
  val darkTheme = when (themePreference) {
    ThemePreference.SYSTEM -> isSystemInDarkTheme()
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
  }
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

  CompositionLocalProvider(LocalBrandColors provides extendedColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      shapes = AppShapes,
      content = content,
    )
  }
}

object BrandTheme {
  val colors: BrandExtendedColors
    @Composable get() = LocalBrandColors.current
}
