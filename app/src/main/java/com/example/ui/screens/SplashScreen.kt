package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.VaultEmblemBadge
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
  onInitialize: () -> Unit,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "splash_breathe")
  val emblemAlpha by infiniteTransition.animateFloat(
    initialValue = 0.78f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "emblem_alpha",
  )

  LaunchedEffect(Unit) {
    delay(650L)
    onInitialize()
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(com.example.ui.theme.BrandTheme.colors.backgroundGradient135)
      .safeDrawingPadding()
      .padding(horizontal = 32.dp),
  ) {
    Column(
      modifier = Modifier.align(Alignment.Center),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      VaultEmblemBadge(
        size = 84.dp,
        modifier = Modifier.alpha(emblemAlpha),
      )
      Spacer(modifier = Modifier.height(28.dp))
      Text(
        text = "CLOUD STORAGE SECURITY",
        style = MaterialTheme.typography.titleMedium.copy(
          letterSpacing = 2.4.sp,
          fontWeight = FontWeight.Bold,
        ),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "HARDWARE AUTHENTICATOR",
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }

    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .padding(bottom = 36.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      LinearProgressIndicator(
        modifier = Modifier
          .width(128.dp)
          .height(2.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.outline,
        strokeCap = StrokeCap.Round,
      )
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = "Verifying Android Keystore & HTTPS transport",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
