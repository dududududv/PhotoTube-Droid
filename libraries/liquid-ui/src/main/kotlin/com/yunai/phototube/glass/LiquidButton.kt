package com.yunai.phototube.glass

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.isRenderEffectSupported

/**
 * iOS 26 Liquid Glass button with single-pass AGSL dome refraction, spectral prism dispersion,
 * gravity-tilt specular bevel, finger caustic sheen, and 2D area-preserving elastic press.
 */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    shape: Shape = CircleShape,
    horizontalPadding: Dp = 16.dp,
    enabled: Boolean = true,
    verticalPadding: Dp = 0.dp,
    material: GlassMaterial = GlassMaterial.Regular,
    tiltEnabled: Boolean = true,
    haptic: Boolean = true,
    minHeight: Dp = 44.dp,
    small: Boolean = false,
    highlightIntensity: Float = 0.92f,
    blurOverrideDp: Float? = null,
    darkOverride: Boolean? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val appearance = LocalGlassAppearance.current
    val palette = LocalGlassPalette.current
    val dark = darkOverride ?: palette.isDark
    val reduce = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val resolvedSurface = if (surfaceColor.isSpecified) surfaceColor else {
        if (dark) Color(0xFF14161D).copy(alpha = 0.28f) else Color(0xFFF6F7FA).copy(alpha = 0.56f)
    }

    if (backdrop == null || reduce || !isRenderEffectSupported()) {
        val fallbackFill = if (tint.isSpecified) tint.copy(alpha = 0.82f)
        else if (dark) Color(0xFF161923).copy(alpha = 0.86f) else Color(0xFFF6F7FA).copy(alpha = 0.92f)
        val fallbackBorder = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
        Row(
            modifier
                .heightIn(min = minHeight)
                .clip(shape)
                .background(fallbackFill)
                .border(0.5.dp, fallbackBorder, shape)
                .clickable(enabled = enabled, role = Role.Button) {
                    if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        return
    }

    val effectiveInteractive = isInteractive && enabled
    val tilt = LocalGlassTilt.current
    val scope = rememberCoroutineScope()
    val press = remember(scope) { CrystalPressState(scope) }

    fun activePress(): Float = if (effectiveInteractive) press.pressProgress else 0f
    fun activeAngle(): Float {
        val base = if (tiltEnabled) tilt.angle else 45f
        return if (effectiveInteractive) press.steeredAngle(base) else base
    }

    Row(
        modifier
            .then(if (effectiveInteractive) press.gestureModifier else Modifier)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    crystalGlassEffects(
                        material = material,
                        appearanceBlur = blurOverrideDp ?: appearance.blur,
                        refractionHeightDp = appearance.refractionHeight,
                        refractionAmountDp = appearance.refractionAmount,
                        dispersionStrength = appearance.effectiveDispersion,
                        lightAngleDeg = activeAngle(),
                    )
                },
                highlight = {
                    crystalHighlight(
                        dark = dark,
                        angleDeg = activeAngle(),
                        intensity = highlightIntensity,
                        small = small,
                        pressProgress = activePress(),
                    )
                },
                shadow = null,
                layerBlock = {
                    val p = activePress()
                    this.shape = shape
                    shadowElevation = lerp(if (small) 4f else 7f, if (small) 7f else 11f, p).dp.toPx()
                    val shadowTint = Color.Black.copy(alpha = if (dark) 0.42f else 0.14f)
                    ambientShadowColor = shadowTint
                    spotShadowColor = shadowTint
                    if (effectiveInteractive) applyCrystalPressTransform(press)
                },
                onDrawSurface = {
                    if (tint.isSpecified) {
                        drawRect(tint, blendMode = BlendMode.Hue)
                        drawRect(tint.copy(alpha = 0.72f))
                    }
                    drawCrystalGlassSurface(resolvedSurface, dark = dark, material = material)
                },
            )
            .clickable(
                enabled = enabled,
                interactionSource = null,
                indication = if (effectiveInteractive) null else LocalIndication.current,
                role = Role.Button,
                onClick = {
                    if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .then(if (effectiveInteractive) press.sheenModifier(dark = dark) else Modifier)
            .heightIn(min = minHeight)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
