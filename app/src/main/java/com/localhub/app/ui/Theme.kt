package com.localhub.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.localhub.app.core.AppSettings
import com.localhub.app.core.ThemeMode

fun Color.onColor(): Color = if (luminance() > 0.55f) Color(0xFF101216) else Color.White

@Composable
fun HubTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val primary = Color(settings.primaryColor)
    val accent = Color(settings.accentColor)
    val scheme = when (settings.themeMode) {
        ThemeMode.LIGHT -> lightColorScheme(
            primary = primary,
            onPrimary = primary.onColor(),
            primaryContainer = primary.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFF17202E),
            secondary = accent,
            onSecondary = accent.onColor(),
            background = Color(0xFFF2EFE9),
            onBackground = Color(0xFF1A1C20),
            surface = Color(0xFFFDFBF7),
            onSurface = Color(0xFF1A1C20),
            surfaceVariant = Color(0xFFE8E3DA),
            onSurfaceVariant = Color(0xFF565149),
            outline = Color(0xFF8C857A),
            error = Color(0xFFB3261E),
        )
        ThemeMode.BLACK -> darkColorScheme(
            primary = primary,
            onPrimary = primary.onColor(),
            primaryContainer = primary.copy(alpha = 0.24f),
            onPrimaryContainer = Color.White,
            secondary = accent,
            onSecondary = accent.onColor(),
            background = Color.Black,
            onBackground = Color(0xFFEDEDED),
            surface = Color(0xFF0B0B0D),
            onSurface = Color(0xFFEDEDED),
            surfaceVariant = Color(0xFF17171A),
            onSurfaceVariant = Color(0xFFB9B9C0),
            outline = Color(0xFF4A4A50),
            error = Color(0xFFFF6B6B),
        )
        ThemeMode.DARK -> darkColorScheme(
            primary = primary,
            onPrimary = primary.onColor(),
            primaryContainer = primary.copy(alpha = 0.24f),
            onPrimaryContainer = Color.White,
            secondary = accent,
            onSecondary = accent.onColor(),
            background = Color(0xFF101216),
            onBackground = Color(0xFFF1F3F7),
            surface = Color(0xFF1A1D23),
            onSurface = Color(0xFFF1F3F7),
            surfaceVariant = Color(0xFF262A31),
            onSurfaceVariant = Color(0xFFC4C8D2),
            outline = Color(0xFF5C616B),
            error = Color(0xFFFF7A7A),
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = MaterialTheme.typography.copy(
            titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
            titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
            bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 23.sp, letterSpacing = 0.1.sp),
            bodyMedium = TextStyle(fontSize = 13.5.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
            labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
        ),
        content = content,
    )
}
