package com.regain.focus.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val RegainBackground = Color(0xFF080C15)
val RegainSurface = Color(0xFF111827)
val RegainSurfaceElevated = Color(0xFF182238)
val RegainSurfaceBorder = Color(0x1CFFFFFF)

val RegainIndigo = Color(0xFF6366F1)
val RegainIndigoSoft = Color(0xFFA5B4FC)
val RegainIndigoContainer = Color(0xFF1E1B4B)

val RegainEmerald = Color(0xFF10B981)
val RegainEmeraldSoft = Color(0xFF6EE7B7)
val RegainEmeraldContainer = Color(0xFF064E3B)

val RegainAmber = Color(0xFFF59E0B)
val RegainAmberSoft = Color(0xFFFCD34D)
val RegainRose = Color(0xFFF43F5E)

val RegainTextPrimary = Color(0xFFF8FAFC)
val RegainTextSecondary = Color(0xFF94A3B8)
val RegainTextMuted = Color(0xFF64748B)

private val RegainDarkColorScheme = darkColorScheme(
    primary = RegainIndigo,
    onPrimary = Color.White,
    primaryContainer = RegainIndigoContainer,
    onPrimaryContainer = RegainIndigoSoft,
    secondary = RegainEmerald,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = RegainEmeraldContainer,
    onSecondaryContainer = RegainEmeraldSoft,
    tertiary = RegainAmber,
    onTertiary = Color(0xFF451A03),
    background = RegainBackground,
    onBackground = RegainTextPrimary,
    surface = RegainSurface,
    onSurface = RegainTextPrimary,
    surfaceVariant = RegainSurfaceElevated,
    onSurfaceVariant = RegainTextSecondary,
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E293B),
    error = RegainRose,
    onError = Color.White
)

@Composable
fun RegainFocusTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = RegainBackground.toArgb()
            window.navigationBarColor = Color(0xFF0B101D).toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = RegainDarkColorScheme,
        typography = RegainTypography,
        content = content
    )
}
