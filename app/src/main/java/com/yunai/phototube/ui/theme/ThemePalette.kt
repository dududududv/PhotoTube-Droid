package com.yunai.phototube.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.yunai.phototube.glass.GlassPalette

internal data class ThemePalette(
    val colors: AppColors,
    val scheme: ColorScheme,
    val glass: GlassPalette,
)

internal fun AppColors.cardBorderBrush(): Brush = Brush.verticalGradient(
    0f to cardBorderTop,
    0.35f to cardBorderMid,
    1f to cardBorderBottom,
)

// Keep wide Color argument construction outside Compose-generated restart code
// to avoid startup VerifyError on Android.
internal fun createThemePalette(dark: Boolean, themeAccent: ThemeAccent): ThemePalette {
    val accent = if (dark) themeAccent.dark else themeAccent.light
    val colors = createAppColors(dark, accent)
    return ThemePalette(colors, createMaterialScheme(dark, colors), createGlassPalette(dark, colors))
}

private fun createAppColors(dark: Boolean, accent: Color): AppColors {
    val onAccent = if (accent.luminance() > 0.58f) Color(0xFF0C0E12) else Color.White
    val accentSoft = if (dark) lerp(accent, Color.White, 0.28f) else lerp(accent, Color.Black, 0.14f)
    return if (dark) AppColors(
        background = Color(0xFF07080C),
        groupedBackground = Color(0xFF07080C),
        group = Color(0xFF141416),
        text = Color.White.copy(alpha = 0.96f),
        secondary = Color.White.copy(alpha = 0.66f),
        glass = Color(0xFF14161D),
        separator = Color.White.copy(alpha = 0.065f),
        accent = accent,
        selected = accent.copy(alpha = 0.22f),
        subtle = Color.White.copy(alpha = 0.075f),
        destructive = Color(0xFFFF453A),
        warning = Color(0xFFF5B942),
        tertiary = Color.White.copy(alpha = 0.44f),
        onAccent = onAccent,
        accentSoft = accentSoft,
        cardBorderTop = Color.White.copy(alpha = 0.095f),
        cardBorderMid = Color.White.copy(alpha = 0.055f),
        cardBorderBottom = Color.White.copy(alpha = 0.04f),
        rowPress = Color.White.copy(alpha = 0.055f),
    ) else AppColors(
        background = Color(0xFFF9F9FB),
        groupedBackground = Color(0xFFF2F2F7),
        group = Color.White,
        text = Color(0xFF14161B),
        secondary = Color(0xFF5C606A),
        glass = Color(0xFFF5F6FA),
        separator = Color.Black.copy(alpha = 0.07f),
        accent = accent,
        selected = accent.copy(alpha = 0.12f),
        subtle = Color.Black.copy(alpha = 0.048f),
        destructive = Color(0xFFD92D20),
        warning = Color(0xFFB56A00),
        tertiary = Color(0xFF8E929C),
        onAccent = onAccent,
        accentSoft = accentSoft,
        cardBorderTop = Color.Black.copy(alpha = 0.055f),
        cardBorderMid = Color.Black.copy(alpha = 0.055f),
        cardBorderBottom = Color.Black.copy(alpha = 0.075f),
        rowPress = Color.Black.copy(alpha = 0.04f),
    )
}

private fun createGlassPalette(dark: Boolean, colors: AppColors): GlassPalette {
    val accent = colors.accent
    return GlassPalette(
        isDark = dark,
        accent = accent,
        surface = colors.glass,
        track = if (dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.14f),
        selection = if (dark) Color.White.copy(alpha = 0.105f) else Color.Black.copy(alpha = 0.065f),
        navigationContent = colors.text,
        navigationAccent = if (dark) lerp(accent, Color.White, 0.12f) else lerp(accent, Color.Black, 0.12f),
        fallbackSurface = if (dark) Color(0xFF161923).copy(alpha = 0.88f) else Color(0xFFF6F7FA).copy(alpha = 0.92f),
        borderSubtle = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
    )
}

private fun createMaterialScheme(dark: Boolean, colors: AppColors): ColorScheme {
    val accent = colors.accent
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        primary = accent,
        onPrimary = colors.onAccent,
        secondary = colors.accentSoft,
        onSecondary = colors.onAccent,
        tertiary = accent,
        onTertiary = colors.onAccent,
        primaryContainer = colors.selected,
        onPrimaryContainer = colors.text,
        secondaryContainer = colors.selected,
        onSecondaryContainer = colors.text,
        tertiaryContainer = colors.selected,
        onTertiaryContainer = colors.text,
        background = colors.background,
        onBackground = colors.text,
        surface = colors.group,
        onSurface = colors.text,
        surfaceVariant = colors.groupedBackground,
        onSurfaceVariant = colors.secondary,
        surfaceContainerLowest = if (dark) Color(0xFF050608) else colors.background,
        surfaceContainerLow = if (dark) Color(0xFF0E1016) else colors.group,
        surfaceContainer = colors.group,
        surfaceContainerHigh = if (dark) Color(0xFF1B1E26) else colors.group,
        surfaceContainerHighest = if (dark) Color(0xFF232733) else colors.groupedBackground,
        surfaceBright = colors.group,
        surfaceDim = colors.groupedBackground,
        surfaceTint = accent,
        outline = colors.secondary,
        outlineVariant = colors.separator,
        error = colors.destructive,
    )
}
