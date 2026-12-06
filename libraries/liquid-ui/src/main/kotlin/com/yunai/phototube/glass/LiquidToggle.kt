package com.yunai.phototube.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop

/**
 * Silky iOS 26 Liquid Glass toggle switch matching Findroid's CinemaGlassSwitch:
 * spring-gliding glossy white thumb that stretches on press, subtle track sheen, dual-theme track.
 */
@Composable
fun LiquidToggle(
    selected: () -> Boolean,
    onSelect: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalGlassPalette.current
    val dark = palette.isDark
    val reduce = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val checked = selected()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val uncheckedTrack = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.14f)
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.accent else uncheckedTrack,
        animationSpec = if (reduce) snap() else tween(durationMillis = 190),
        label = "liquid_toggle_track",
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (pressed && enabled && !reduce) 25.dp else 22.dp,
        animationSpec = if (reduce) snap() else GlassSprings.apple(0.22f, 0.80f),
        label = "liquid_toggle_thumb_w",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) (48.dp - 3.dp - thumbWidth) else 3.dp,
        animationSpec = if (reduce) snap() else GlassSprings.apple(0.28f, 0.78f),
        label = "liquid_toggle_thumb_x",
    )
    val borderColor = when {
        checked && dark -> Color.White.copy(alpha = 0.22f)
        checked -> Color.Black.copy(alpha = 0.08f)
        dark -> Color.White.copy(alpha = 0.12f)
        else -> Color.Black.copy(alpha = 0.10f)
    }

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.42f)
            .toggleable(
                value = checked,
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onValueChange = { next ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelect(next)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(28.dp)
                .clip(CircleShape)
                .background(trackColor)
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (checked) 0.16f else if (dark) 0.06f else 0.10f),
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = if (dark) 0.12f else 0.06f),
                    ),
                )
                .border(0.5.dp, borderColor, CircleShape),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .width(thumbWidth)
                    .height(22.dp)
                    .shadow(
                        elevation = 3.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = if (dark) 0.48f else 0.22f),
                        spotColor = Color.Black.copy(alpha = if (dark) 0.48f else 0.22f),
                    )
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}
