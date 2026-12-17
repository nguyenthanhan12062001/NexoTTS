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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.tts.core.model.AppThemeMode

data class NexoExtendedColors(
  val success: Color,
  val warning: Color,
  val subtleDivider: Color,
)

val LocalNexoColors = staticCompositionLocalOf {
  NexoExtendedColors(
    success = Color(0xFF43845C),
    warning = Color(0xFFC58A36),
    subtleDivider = Color(0xFFE6E8E2),
  )
}

private val LightColorScheme = lightColorScheme(
  primary = Color(0xFF527A62),
  onPrimary = Color(0xFFFFFFFF),
  primaryContainer = Color(0xFFDFEBE2),
  onPrimaryContainer = Color(0xFF213B2B),
  secondary = Color(0xFF3F624D),
  onSecondary = Color(0xFFFFFFFF),
  secondaryContainer = Color(0xFFE7EDE7),
  onSecondaryContainer = Color(0xFF252925),
  background = Color(0xFFFAFAF7),
  onBackground = Color(0xFF252925),
  surface = Color(0xFFFFFFFF),
  onSurface = Color(0xFF252925),
  surfaceVariant = Color(0xFFF2F4EE),
  surfaceContainerLowest = Color(0xFFFFFFFF),
  surfaceContainerLow = Color(0xFFF7F8F3),
  surfaceContainer = Color(0xFFF1F3EC),
  surfaceContainerHigh = Color(0xFFEAECE4),
  onSurfaceVariant = Color(0xFF777D77),
  outline = Color(0xFFD5D9D0),
  outlineVariant = Color(0xFFE6E8E2),
  error = Color(0xFFC6534B),
  onError = Color(0xFFFFFFFF),
)

private val DarkColorScheme = darkColorScheme(
  primary = Color(0xFF7BA98C),
  onPrimary = Color(0xFF102418),
  primaryContainer = Color(0xFF294333),
  onPrimaryContainer = Color(0xFFCDE5D4),
  secondary = Color(0xFF91B99F),
  onSecondary = Color(0xFF13261B),
  secondaryContainer = Color(0xFF232B25),
  onSecondaryContainer = Color(0xFFD8E2D9),
  background = Color(0xFF121513),
  onBackground = Color(0xFFE6EAE4),
  surface = Color(0xFF181C19),
  onSurface = Color(0xFFE6EAE4),
  surfaceVariant = Color(0xFF212622),
  surfaceContainerLowest = Color(0xFF121513),
  surfaceContainerLow = Color(0xFF181C19),
  surfaceContainer = Color(0xFF1E231F),
  surfaceContainerHigh = Color(0xFF252B27),
  onSurfaceVariant = Color(0xFFA1A8A0),
  outline = Color(0xFF3A423B),
  outlineVariant = Color(0xFF2B312C),
  error = Color(0xFFE07A72),
  onError = Color(0xFF3B120F),
)

val NexoTypography = Typography(
  headlineSmall = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 22.sp,
    lineHeight = 28.sp,
  ),
  titleMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 17.sp,
    lineHeight = 24.sp,
  ),
  titleSmall = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 15.sp,
    lineHeight = 20.sp,
  ),
  bodyLarge = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
  ),
  bodyMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
  ),
  bodySmall = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 16.sp,
  ),
  labelLarge = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 20.sp,
  ),
  labelMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
  ),
)

val NexoShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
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
      success = Color(0xFF69AE82),
      warning = Color(0xFFE0A956),
      subtleDivider = Color(0xFF2B312C),
    )
  } else {
    NexoExtendedColors(
      success = Color(0xFF43845C),
      warning = Color(0xFFC58A36),
      subtleDivider = Color(0xFFE6E8E2),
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
