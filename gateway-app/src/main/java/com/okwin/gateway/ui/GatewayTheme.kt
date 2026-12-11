package com.okwin.gateway.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GatewayBg = Color(0xFF0B1020)
val GatewayCard = Color(0xFF131B32)
val GatewayCardAlt = Color(0xFF1A2442)
val GatewayGreen = Color(0xFF10B981)
val GatewayOrange = Color(0xFFFF7A00)
val GatewayRed = Color(0xFFEF4444)
val GatewayAmber = Color(0xFFF59E0B)
val GatewayBlue = Color(0xFF38BDF8)

private val GatewayColorScheme =
  darkColorScheme(
    primary = GatewayOrange,
    onPrimary = Color.White,
    secondary = GatewayGreen,
    onSecondary = Color(0xFF052E16),
    background = GatewayBg,
    onBackground = Color(0xFFF3F6FF),
    surface = GatewayCard,
    onSurface = Color(0xFFF3F6FF),
    surfaceVariant = GatewayCardAlt,
    onSurfaceVariant = Color(0xFF94A3B8),
    error = GatewayRed,
    onError = Color.White,
  )

@Composable
fun OkwinGatewayTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = GatewayColorScheme,
    content = content,
  )
}
