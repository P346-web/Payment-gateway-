package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.model.AppThemePreset

private fun lightSchemeForPreset(preset: AppThemePreset) =
  when (preset) {
    AppThemePreset.BLUE ->
      lightColorScheme(
        primary = Color(0xFF007BFF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD6E9FF),
        onPrimaryContainer = Color(0xFF00326B),
        secondary = Color(0xFF0056B3),
        onSecondary = Color.White,
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF333333),
        surface = Color(0xFFF0F0F0),
        onSurface = Color(0xFF333333),
        onSurfaceVariant = Color(0xFF666666),
        error = ErrorRed,
        onError = Color.White,
      )
    AppThemePreset.GREEN ->
      lightColorScheme(
        primary = Color(0xFF28A745),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD4F4DC),
        onPrimaryContainer = Color(0xFF0D4D1E),
        secondary = Color(0xFF1E7E34),
        onSecondary = Color.White,
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF3E2723),
        surface = Color(0xFFF5EBE0),
        onSurface = Color(0xFF3E2723),
        onSurfaceVariant = Color(0xFF6D4C41),
        error = ErrorRed,
        onError = Color.White,
      )
    AppThemePreset.RED ->
      lightColorScheme(
        primary = Color(0xFFDC3545),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFDADE),
        onPrimaryContainer = Color(0xFF6A000E),
        secondary = Color(0xFFB02A37),
        onSecondary = Color.White,
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF222222),
        surface = Color(0xFFF8F9FA),
        onSurface = Color(0xFF222222),
        onSurfaceVariant = Color(0xFF666666),
        error = ErrorRed,
        onError = Color.White,
      )
    AppThemePreset.ORANGE ->
      lightColorScheme(
        primary = BrandOrange,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE6C7),
        onPrimaryContainer = Color(0xFF5A2D00),
        secondary = BrandOrangeDark,
        onSecondary = Color.White,
        background = SurfaceLight,
        onBackground = TextPrimaryLight,
        surface = SurfaceCardLight,
        onSurface = TextPrimaryLight,
        onSurfaceVariant = TextSecondaryLight,
        error = ErrorRed,
        onError = Color.White,
      )
  }

@Composable
fun MyApplicationTheme(
  themePreset: AppThemePreset = AppThemePreset.ORANGE,
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = lightSchemeForPreset(themePreset),
    typography = Typography,
    content = content,
  )
}
