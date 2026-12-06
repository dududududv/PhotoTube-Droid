package com.yunai.phototube.glass

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Host supplied colors for dark & light Liquid Glass surfaces. */
@Immutable
data class GlassPalette(
    val isDark: Boolean,
    val accent: Color,
    val surface: Color,
    val track: Color,
    val selection: Color,
    val navigationContent: Color,
    val navigationAccent: Color,
    val fallbackSurface: Color = if (isDark) Color(0xFF161923).copy(alpha = 0.88f) else Color(0xFFF6F7FA).copy(alpha = 0.92f),
    val borderSubtle: Color = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
)

val LocalGlassPalette = staticCompositionLocalOf<GlassPalette> {
    error("Provide GlassPalette at the application theme boundary")
}
