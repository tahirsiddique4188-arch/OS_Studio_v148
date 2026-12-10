package com.osstudio.tahir.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.osstudio.tahir.model.StudioThemeMode

data class OsPalette(
    val bg: Color,
    val surface: Color,
    val elevated: Color,
    val border: Color,
    val primary: Color,
    val secondary: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val editorGutter: Color,
    val syntaxKeyword: Color,
    val syntaxString: Color,
    val syntaxComment: Color,
    val syntaxType: Color,
    val syntaxNumber: Color,
    val syntaxAnnotation: Color
)

val BlackNeonPalette = OsPalette(
    bg = Color(0xFF070B12),
    surface = Color(0xFF0E1522),
    elevated = Color(0xFF141F33),
    border = Color(0xFF1C2A3E),
    primary = Color(0xFF06B6D4),
    secondary = Color(0xFF8B5CF6),
    success = Color(0xFF10B981),
    warning = Color(0xFFF59E0B),
    error = Color(0xFFF43F5E),
    textPrimary = Color(0xFFE2E8F0),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    editorGutter = Color(0xFF0A101B),
    syntaxKeyword = Color(0xFFC084FC),
    syntaxString = Color(0xFF34D399),
    syntaxComment = Color(0xFF64748B),
    syntaxType = Color(0xFF38BDF8),
    syntaxNumber = Color(0xFFFBBF24),
    syntaxAnnotation = Color(0xFFF472B6)
)

val WhiteColorfulPalette = OsPalette(
    bg = Color(0xFFF4F7FB),
    surface = Color(0xFFFFFFFF),
    elevated = Color(0xFFEEF4FF),
    border = Color(0xFFD5E1F2),
    primary = Color(0xFF2563EB),
    secondary = Color(0xFFEC4899),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    error = Color(0xFFE11D48),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    editorGutter = Color(0xFFE8EEF7),
    syntaxKeyword = Color(0xFF7C3AED),
    syntaxString = Color(0xFF059669),
    syntaxComment = Color(0xFF64748B),
    syntaxType = Color(0xFF0284C7),
    syntaxNumber = Color(0xFFD97706),
    syntaxAnnotation = Color(0xFFDB2777)
)

val LocalOsPalette = staticCompositionLocalOf { BlackNeonPalette }

@Composable
fun OsStudioTheme(
    mode: StudioThemeMode,
    content: @Composable () -> Unit
) {
    val palette = if (mode == StudioThemeMode.WHITE_COLORFUL) WhiteColorfulPalette else BlackNeonPalette
    val colorScheme = if (mode == StudioThemeMode.WHITE_COLORFUL) {
        lightColorScheme(
            primary = palette.primary,
            secondary = palette.secondary,
            background = palette.bg,
            surface = palette.surface,
            surfaceVariant = palette.elevated,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error
        )
    } else {
        darkColorScheme(
            primary = palette.primary,
            secondary = palette.secondary,
            background = palette.bg,
            surface = palette.surface,
            surfaceVariant = palette.elevated,
            onPrimary = Color(0xFF041118),
            onSecondary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error
        )
    }

    CompositionLocalProvider(LocalOsPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
