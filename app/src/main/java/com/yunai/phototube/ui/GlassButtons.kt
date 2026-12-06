package com.yunai.phototube.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yunai.phototube.glass.LocalReduceMotion
import com.yunai.phototube.glass.capsulePress
import com.yunai.phototube.glass.glassClickable
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme

/** Translucent jewel-glass surface for primary accent CTA pills (Findroid Style-C). */
internal fun Modifier.accentGlassSurface(
    accentColor: Color,
    shape: Shape = CircleShape,
    enabled: Boolean = true,
): Modifier {
    val fillAlpha = if (enabled) 0.84f else 0.36f
    val borderBrush = Brush.linearGradient(
        0.0f to Color.White.copy(alpha = if (enabled) 0.42f else 0.16f),
        0.5f to Color.White.copy(alpha = if (enabled) 0.12f else 0.06f),
        1.0f to Color.White.copy(alpha = if (enabled) 0.28f else 0.12f),
    )
    val topGlaze = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (enabled) 0.18f else 0.05f),
        0.52f to Color.Transparent,
    )
    return clip(shape).background(accentColor.copy(alpha = fillAlpha)).background(topGlaze).border(0.75.dp, borderBrush, shape)
}

@Composable
internal fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    destructive: Boolean = false,
) {
    val colors = AppTheme.colors
    val haptics = LocalHapticFeedback.current
    val fill = if (destructive) colors.destructive else colors.accent
    val ink = if (destructive) Color.White else colors.onAccent
    Row(
        modifier = modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .capsulePress(enabled = enabled, allowDrift = false)
            .shadow(
                elevation = if (enabled) 8.dp else 0.dp,
                shape = CircleShape,
                ambientColor = fill.copy(alpha = 0.28f),
                spotColor = fill.copy(alpha = 0.36f),
            )
            .accentGlassSurface(fill, CircleShape, enabled)
            .clickable(enabled = enabled, interactionSource = null, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = ink)
        Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun GlassSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 44.dp,
    destructive: Boolean = false,
    media: Boolean = false,
) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current || media
    val haptics = LocalHapticFeedback.current
    val bg = when {
        destructive -> colors.destructive.copy(alpha = if (dark) 0.16f else 0.10f)
        dark -> Color.White.copy(alpha = if (enabled) 0.10f else 0.05f)
        else -> Color.Black.copy(alpha = if (enabled) 0.06f else 0.03f)
    }
    val border = when {
        destructive -> colors.destructive.copy(alpha = 0.30f)
        dark -> Color.White.copy(alpha = 0.14f)
        else -> Color.Black.copy(alpha = 0.08f)
    }
    val ink = when {
        destructive -> if (media) com.yunai.phototube.ui.theme.MediaColors.destructive else colors.destructive
        media -> Color.White.copy(alpha = if (enabled) 0.96f else 0.45f)
        else -> if (enabled) colors.text else colors.tertiary
    }
    Row(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(bg)
            .border(0.5.dp, border, CircleShape)
            .glassClickable(enabled = enabled, role = Role.Button, pressedScale = 0.97f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(17.dp), tint = ink)
        Text(text, color = ink, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Restrained OLED/light pill tab matching Findroid's GlassPillTab. */
@Composable
internal fun GlassPillTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    compact: Boolean = true,
    enabled: Boolean = true,
) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    val reduce = LocalReduceMotion.current
    val spec = if (reduce) snap<Color>() else tween(160, easing = FastOutSlowInEasing)
    val selectedBg = if (dark) colors.accent.copy(alpha = 0.20f) else colors.accent.copy(alpha = 0.12f)
    val idleBg = if (dark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.05f)
    val bg by animateColorAsState(if (selected) selectedBg else idleBg, spec, label = "pill-bg")
    val fg by animateColorAsState(if (selected) colors.accentSoft else colors.secondary, spec, label = "pill-fg")
    val border by animateColorAsState(if (selected) colors.accent.copy(alpha = 0.42f) else Color.Transparent, spec, label = "pill-bd")
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.42f)
            .height(if (compact) 34.dp else 38.dp)
            .clip(CircleShape)
            .background(bg)
            .border(0.6.dp, border, CircleShape)
            .glassClickable(enabled = enabled, pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = if (compact) 12.dp else 15.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) Icon(leadingIcon, null, Modifier.size(14.dp), tint = fg)
        Text(text, color = fg, fontSize = if (compact) 13.sp else 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailingIcon != null) Icon(trailingIcon, null, Modifier.size(14.dp), tint = fg.copy(alpha = 0.8f))
    }
}
