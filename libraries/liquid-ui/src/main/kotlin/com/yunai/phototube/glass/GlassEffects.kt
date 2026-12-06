package com.yunai.phototube.glass

import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.RuntimeShaderCache
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlin.math.PI

private val DarkGlazeBrush = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.048f),
    0.45f to Color.Transparent,
)
private val LightGlazeBrush = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.24f),
    0.45f to Color.Transparent,
)

@Immutable
internal data class CrystalSpecularHighlight(
    val dark: Boolean = true,
    val angleDeg: Float = 45f,
    val keyBoost: Float = 1f,
) : HighlightStyle {
    override val color: Color = Color.White
    override val blendMode: BlendMode = BlendMode.SrcOver

    override fun DrawScope.createShader(
        shape: Shape,
        runtimeShaderCache: RuntimeShaderCache,
    ): RuntimeShader? {
        if (!isRuntimeShaderSupported()) return null
        return runtimeShaderCache
            .obtainRuntimeShader("CrystalSpecularV2", SPECULAR_BEVEL_SHADER)
            .apply {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("cornerRadii", cornerRadiiFor(shape, size, this@createShader, layoutDirection))
                setFloatUniform("angle", angleDeg * (PI / 180.0).toFloat())
                setFloatUniform("keyBoost", keyBoost)
                setFloatUniform("isDark", if (dark) 1f else 0f)
            }
    }
}

fun crystalHighlight(
    dark: Boolean = true,
    angleDeg: Float = 45f,
    intensity: Float = 1f,
    small: Boolean = false,
    pressProgress: Float = 0f,
): Highlight = Highlight(
    width = if (small) 0.67.dp else 1.0.dp,
    blurRadius = 0.dp,
    alpha = ((if (dark) 0.72f else 0.88f) * intensity).coerceIn(0f, 1f),
    style = CrystalSpecularHighlight(
        dark = dark,
        angleDeg = angleDeg,
        keyBoost = lerp(1f, 1.32f, pressProgress.coerceIn(0f, 1f)),
    ),
)

fun BackdropEffectScope.crystalGlassEffects(
    material: GlassMaterial = GlassMaterial.Regular,
    appearanceBlur: Float = 2.4f,
    refractionHeightDp: Float = 16f,
    refractionAmountDp: Float = 34f,
    dispersionStrength: Float = 0.85f,
    pressProgress: Float = 0f,
    lightAngleDeg: Float = 45f,
) {
    val effectiveBlur = maxOf(material.minBlurDp, appearanceBlur)
    if (effectiveBlur > 0.05f) blur(effectiveBlur.dp.toPx())
    if (!isRuntimeShaderSupported()) return
    val radii = cornerRadiiFor(shape, size, this, layoutDirection)
    val hasLens = refractionAmountDp > 0f && refractionHeightDp > 0f
    val refH = if (hasLens) refractionHeightDp.dp.toPx() else 0f
    val refA = if (hasLens) (refractionAmountDp * lerp(1f, 1.28f, pressProgress.coerceIn(0f, 1f))).dp.toPx() else 0f
    val activeDispersion = if (refA > 0f) (dispersionStrength * material.dispersionScale).coerceIn(0f, 1f) else 0f
    val padPx = padding.toInt().toFloat()
    runtimeShaderEffect("CrystalLensV4", CRYSTAL_LENS_SHADER, "content") {
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("offset", -padPx, -padPx)
        setFloatUniform("cornerRadii", radii)
        setFloatUniform("refractionHeight", refH)
        setFloatUniform("refractionAmount", refA)
        setFloatUniform("depthStrength", material.depthStrength)
        setFloatUniform("dispersion", activeDispersion)
        setFloatUniform("saturation", material.saturation)
        setFloatUniform("contrast", material.contrast)
        setFloatUniform("lightAngle", lightAngleDeg * (PI / 180.0).toFloat())
    }
}

fun DrawScope.drawCrystalGlassSurface(
    surfaceColor: Color,
    dark: Boolean = true,
    material: GlassMaterial = GlassMaterial.Regular,
) {
    if (surfaceColor.isSpecified) drawRect(surfaceColor)
    if (material == GlassMaterial.Regular) {
        drawRect(if (dark) DarkGlazeBrush else LightGlazeBrush)
    }
}

private fun cornerRadiiFor(
    shape: Shape,
    size: androidx.compose.ui.geometry.Size,
    density: Density,
    layoutDirection: LayoutDirection,
): FloatArray {
    val maxR = size.minDimension / 2f
    return when (shape) {
        is AbsoluteRoundedCornerShape -> floatArrayOf(
            shape.topStart.toPx(size, density).fastCoerceAtMost(maxR),
            shape.topEnd.toPx(size, density).fastCoerceAtMost(maxR),
            shape.bottomEnd.toPx(size, density).fastCoerceAtMost(maxR),
            shape.bottomStart.toPx(size, density).fastCoerceAtMost(maxR),
        )
        is CornerBasedShape -> {
            val ltr = layoutDirection == LayoutDirection.Ltr
            floatArrayOf(
                (if (ltr) shape.topStart else shape.topEnd).toPx(size, density).fastCoerceAtMost(maxR),
                (if (ltr) shape.topEnd else shape.topStart).toPx(size, density).fastCoerceAtMost(maxR),
                (if (ltr) shape.bottomEnd else shape.bottomStart).toPx(size, density).fastCoerceAtMost(maxR),
                (if (ltr) shape.bottomStart else shape.bottomEnd).toPx(size, density).fastCoerceAtMost(maxR),
            )
        }
        else -> FloatArray(4) { maxR }
    }
}
