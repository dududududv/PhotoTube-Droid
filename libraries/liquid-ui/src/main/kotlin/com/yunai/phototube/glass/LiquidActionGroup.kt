package com.yunai.phototube.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.isRenderEffectSupported

/** Multi-action unified Liquid Glass capsule with independent child touch targets. */
@Composable
fun LiquidActionGroup(
    backdrop: Backdrop?,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    material: GlassMaterial = GlassMaterial.Regular,
    tiltEnabled: Boolean = true,
    small: Boolean = true,
    highlightIntensity: Float = 0.88f,
    blurOverrideDp: Float? = null,
    refractionHeightOverrideDp: Float? = null,
    refractionAmountOverrideDp: Float? = null,
    dispersionScale: Float = 1f,
    pressState: CrystalPressState? = null,
    darkOverride: Boolean? = null,
    fallbackSurfaceColor: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val appearance = LocalGlassAppearance.current
    val palette = LocalGlassPalette.current
    val dark = darkOverride ?: palette.isDark
    val reduce = LocalReduceMotion.current

    if (backdrop == null || reduce || !isRenderEffectSupported()) {
        val fill = fallbackSurfaceColor
            ?: if (dark) Color(0xFF141416).copy(alpha = 0.82f) else Color(0xFFF6F7FA).copy(alpha = 0.92f)
        val border = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
        Row(
            modifier.clip(shape).background(fill).border(0.55.dp, border, shape),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        return
    }

    val tilt = LocalGlassTilt.current
    val activePress = if (reduce) null else pressState

    Box(modifier, contentAlignment = Alignment.Center, propagateMinConstraints = true) {
        Box(
            Modifier.matchParentSize().drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    crystalGlassEffects(
                        material = material,
                        appearanceBlur = blurOverrideDp ?: appearance.blur,
                        refractionHeightDp = refractionHeightOverrideDp ?: appearance.refractionHeight,
                        refractionAmountDp = refractionAmountOverrideDp ?: appearance.refractionAmount,
                        dispersionStrength = (appearance.effectiveDispersion * dispersionScale).coerceIn(0f, 1f),
                        lightAngleDeg = if (tiltEnabled) tilt.angle else 45f,
                    )
                },
                highlight = {
                    val p = activePress?.pressProgress ?: 0f
                    val base = if (tiltEnabled) tilt.angle else 45f
                    crystalHighlight(
                        dark = dark,
                        angleDeg = activePress?.steeredAngle(base) ?: base,
                        intensity = highlightIntensity,
                        small = small,
                        pressProgress = p,
                    )
                },
                shadow = null,
                layerBlock = {
                    val p = activePress?.pressProgress ?: 0f
                    this.shape = shape
                    shadowElevation = lerp(if (small) 4f else 7f, if (small) 7f else 11f, p).dp.toPx()
                    val shadowTint = Color.Black.copy(alpha = if (dark) 0.42f else 0.14f)
                    ambientShadowColor = shadowTint
                    spotShadowColor = shadowTint
                    if (activePress != null) {
                        applyCrystalPressTransform(activePress, maxDriftDp = 5.5f, maxScaleXCap = 0.095f, maxScaleYCap = 0.095f)
                    }
                },
                onDrawSurface = { drawCrystalGlassSurface(surfaceColor, dark = dark, material = material) },
            ),
        )
        Row(
            Modifier.deformOnPress(activePress, maxDriftDp = 5.5f, maxScaleXCap = 0.095f, maxScaleYCap = 0.095f),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}
