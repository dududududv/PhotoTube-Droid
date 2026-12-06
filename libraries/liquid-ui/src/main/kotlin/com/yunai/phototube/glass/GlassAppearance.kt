package com.yunai.phototube.glass

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.kyant.backdrop.Backdrop

/** Liquid crystal optical parameters shared across every glass control. */
@Immutable
data class GlassAppearance(
    val blur: Float = 2.4f,
    val refractionHeight: Float = 16f,
    val refractionAmount: Float = 34f,
    val dispersion: Boolean = true,
    val dispersionStrength: Float = 0.85f,
) {
    val effectiveDispersion: Float
        get() = if (dispersion) dispersionStrength.coerceIn(0f, 1f) else 0f

    companion object {
        /** Crystal-clear iOS 26 Liquid Glass with spherical dome refraction & prism fire. */
        val Crystal = GlassAppearance(
            blur = 2.4f,
            refractionHeight = 16f,
            refractionAmount = 34f,
            dispersion = true,
            dispersionStrength = 0.85f,
        )

        /** Softer legibility preset for dense artwork backdrops. */
        val Frosted = GlassAppearance(
            blur = 6.0f,
            refractionHeight = 14f,
            refractionAmount = 26f,
            dispersion = true,
            dispersionStrength = 0.35f,
        )

        val Default = Crystal
    }
}

enum class GlassPreset(
    val label: String,
    val opacity: Float,
    val appearance: GlassAppearance,
) {
    CRYSTAL("晶透", 0.22f, GlassAppearance.Crystal),
    FROSTED("磨砂", 0.34f, GlassAppearance.Frosted),
}

/** Optical preset separating floating navigation crystal from media-overlay HUD glass. */
enum class GlassMaterial(
    val minBlurDp: Float,
    val saturation: Float,
    val contrast: Float,
    val dispersionScale: Float,
    val depthStrength: Float,
) {
    Regular(minBlurDp = 0f, saturation = 1.36f, contrast = 1.04f, dispersionScale = 1.0f, depthStrength = 0.72f),
    Clear(minBlurDp = 2.2f, saturation = 1.24f, contrast = 1.0f, dispersionScale = 0.72f, depthStrength = 0.60f),
}

val LocalGlassAppearance = compositionLocalOf { GlassAppearance.Default }

/** Whole-page [Backdrop] exported by the app shell for floating dock, popups & sheets. */
val LocalPageBackdrop = staticCompositionLocalOf<Backdrop?> { null }
