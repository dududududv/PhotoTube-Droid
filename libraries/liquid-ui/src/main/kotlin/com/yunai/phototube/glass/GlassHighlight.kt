package com.yunai.phototube.glass

import com.kyant.backdrop.highlight.Highlight

/** Shared optical rim powered by dual-frequency AGSL specular bevel shader. */
fun glassHighlight(
    dark: Boolean,
    intensity: Float = 1f,
    angleDeg: Float = 45f,
    small: Boolean = false,
    pressProgress: Float = 0f,
): Highlight = crystalHighlight(
    dark = dark,
    angleDeg = angleDeg,
    intensity = intensity,
    small = small,
    pressProgress = pressProgress,
)
