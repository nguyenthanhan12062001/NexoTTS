package com.nexo.tts.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.tts.core.model.AppThemeMode
import com.nexo.tts.core.ui.R

val SpaceGroteskFontFamily = FontFamily(
  Font(R.font.space_grotesk, FontWeight.Normal),
)

val PlusJakartaSansFontFamily = FontFamily(
  Font(R.font.plus_jakarta_sans, FontWeight.Normal),
)

val JetBrainsMonoFontFamily = FontFamily(
  Font(R.font.jetbrains_mono, FontWeight.Normal),
)

val NexoMonoTextStyle = TextStyle(
  fontFamily = JetBrainsMonoFontFamily,
  fontWeight = FontWeight.Normal,
  fontSize = 12.sp,
  lineHeight = 16.sp,
  fontFeatureSettings = "tnum",
)

data class NexoExtendedColors(
  val card: Color,
  val cardElevated: Color,
  val amberLight: Color,
  val mutedText: Color,
  val success: Color,
  val warning: Color,
  val subtleDivider: Color,
  val waveActive: Color,
  val waveInactive: Color,
)

val LocalNexoColors = staticCompositionLocalOf {
  NexoExtendedColors(
    card = Color(0xFF24262D),
    cardElevated = Color(0xFF2C2F37),
    amberLight = Color(0xFFFFB66F),
    mutedText = Color(0xFF858995),
    success = Color(0xFF55C58A),
    warning = Color(0xFFFFB66F),
    subtleDivider = Color(0xFF343740),
    waveActive = Color(0xFFFF9D42),
    waveInactive = Color(0xFF3C404B),
  )
}

private val LightColorScheme = lightColorScheme(
  primary = Color(0xFFDE6E0D),
  onPrimary = Color(0xFFFFFFFF),
  primaryContainer = Color(0xFFFFE6CE),
  onPrimaryContainer = Color(0xFF472000),
  secondary = Color(0xFFBF5A05),
  onSecondary = Color(0xFFFFFFFF),
  secondaryContainer = Color(0xFFEBECEF),
  onSecondaryContainer = Color(0xFF17181D),
  background = Color(0xFFF6F6F3),
  onBackground = Color(0xFF15161B),
  surface = Color(0xFFFFFFFF),
  onSurface = Color(0xFF15161B),
  surfaceVariant = Color(0xFFECECE8),
  surfaceContainerLowest = Color(0xFFFFFFFF),
  surfaceContainerLow = Color(0xFFF2F2EE),
  surfaceContainer = Color(0xFFE9EAEE),
  surfaceContainerHigh = Color(0xFFE0E2E8),
  surfaceContainerHighest = Color(0xFFD6D8E0),
  onSurfaceVariant = Color(0xFF5B5F6B),
  outline = Color(0xFFC8CCD6),
  outlineVariant = Color(0xFFE1E3EA),
  error = Color(0xFFD63B3B),
  onError = Color(0xFFFFFFFF),
)

private val DarkColorScheme = darkColorScheme(
  primary = Color(0xFFFF9D42),
  onPrimary = Color(0xFF101114),
  primaryContainer = Color(0xFF362516),
  onPrimaryContainer = Color(0xFFFFB66F),
  secondary = Color(0xFFFFB66F),
  onSecondary = Color(0xFF19120B),
  secondaryContainer = Color(0xFF24262D),
  onSecondaryContainer = Color(0xFFF4F3EF),
  background = Color(0xFF101114),
  onBackground = Color(0xFFF4F3EF),
  surface = Color(0xFF191B20),
  onSurface = Color(0xFFF4F3EF),
  surfaceVariant = Color(0xFF24262D),
  surfaceContainerLowest = Color(0xFF101114),
  surfaceContainerLow = Color(0xFF191B20),
  surfaceContainer = Color(0xFF24262D),
  surfaceContainerHigh = Color(0xFF2C2F37),
  surfaceContainerHighest = Color(0xFF343740),
  onSurfaceVariant = Color(0xFFB5B7C0),
  outline = Color(0xFF454954),
  outlineVariant = Color(0xFF343740),
  error = Color(0xFFFF6464),
  onError = Color(0xFF260909),
)

val NexoTypography = Typography(
  displaySmall = TextStyle(
    fontFamily = SpaceGroteskFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 30.sp,
    lineHeight = 36.sp,
    letterSpacing = (-0.3).sp,
  ),
  headlineMedium = TextStyle(
    fontFamily = SpaceGroteskFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 26.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.25).sp,
  ),
  headlineSmall = TextStyle(
    fontFamily = SpaceGroteskFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 22.sp,
    lineHeight = 28.sp,
    letterSpacing = (-0.15).sp,
  ),
  titleLarge = TextStyle(
    fontFamily = SpaceGroteskFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 19.sp,
    lineHeight = 26.sp,
  ),
  titleMedium = TextStyle(
    fontFamily = SpaceGroteskFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 17.sp,
    lineHeight = 24.sp,
  ),
  titleSmall = TextStyle(
    fontFamily = SpaceGroteskFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 15.sp,
    lineHeight = 20.sp,
  ),
  bodyLarge = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 23.sp,
  ),
  bodyMedium = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
  ),
  bodySmall = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 16.sp,
  ),
  labelLarge = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 20.sp,
  ),
  labelMedium = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
  ),
  labelSmall = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    lineHeight = 14.sp,
  ),
)

val NexoShapes = Shapes(
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(20.dp),
)

@Composable
fun NexoTtsTheme(
  themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  content: @Composable () -> Unit,
) {
  val isDark = when (themeMode) {
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
  }
  val extended = if (isDark) {
    NexoExtendedColors(
      card = Color(0xFF24262D),
      cardElevated = Color(0xFF2C2F37),
      amberLight = Color(0xFFFFB66F),
      mutedText = Color(0xFF858995),
      success = Color(0xFF55C58A),
      warning = Color(0xFFFFB66F),
      subtleDivider = Color(0xFF343740),
      waveActive = Color(0xFFFF9D42),
      waveInactive = Color(0xFF3A3D48),
    )
  } else {
    NexoExtendedColors(
      card = Color(0xFFFFFFFF),
      cardElevated = Color(0xFFF2F2EE),
      amberLight = Color(0xFFF0913D),
      mutedText = Color(0xFF6B707C),
      success = Color(0xFF2E8B57),
      warning = Color(0xFFD17315),
      subtleDivider = Color(0xFFE1E3EA),
      waveActive = Color(0xFFDE6E0D),
      waveInactive = Color(0xFFD4D7E0),
    )
  }

  CompositionLocalProvider(LocalNexoColors provides extended) {
    MaterialTheme(
      colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
      typography = NexoTypography,
      shapes = NexoShapes,
      content = content,
    )
  }
}
