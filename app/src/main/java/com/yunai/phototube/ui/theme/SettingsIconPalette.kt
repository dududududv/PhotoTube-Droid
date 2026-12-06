package com.yunai.phototube.ui.theme

import androidx.compose.ui.graphics.Color

/** Bare monochrome optical glyph identifiers for Settings rows (zero rainbow box). */
enum class SettingsSymbol {
    FAVORITES, CALENDAR, HAPTICS, APPEARANCE, VIDEO, ABOUT, SERVER, AI,
}

@Deprecated("Monochrome glyphs read AppTheme.colors directly")
object SettingsIllustrationColors {
    val ink = Color.White
}
