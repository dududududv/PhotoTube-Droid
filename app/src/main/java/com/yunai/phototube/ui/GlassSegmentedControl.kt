package com.yunai.phototube.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yunai.phototube.glass.GlassSprings
import com.yunai.phototube.glass.LocalReduceMotion
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme

/** Crisp Apple / Findroid segmented capsule with spring-gliding active pill. */
@Composable
internal fun <T> GlassSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    require(options.isNotEmpty())
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    val reduce = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val position by animateFloatAsState(
        targetValue = index.toFloat(),
        animationSpec = if (reduce) snap() else GlassSprings.snappyScale(),
        label = "segment-selection",
    )
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val trackBg = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
    val thumbBg = if (dark) Color.White.copy(alpha = 0.16f) else Color.White
    val thumbBorder = if (dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.06f)

    Box(
        modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(trackBg)
            .border(0.5.dp, if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f), CircleShape)
            .padding(3.dp),
    ) {
        Box(
            Modifier.matchParentSize().graphicsLayer {
                translationX = (if (rtl) -position else position) * (size.width / options.size)
            },
        ) {
            Box(
                Modifier
                    .fillMaxWidth(1f / options.size)
                    .fillMaxHeight()
                    .then(
                        if (!dark) Modifier.shadow(2.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.12f))
                        else Modifier,
                    )
                    .clip(CircleShape)
                    .background(thumbBg)
                    .border(0.5.dp, thumbBorder, CircleShape),
            )
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEach { (value, label) ->
                val active = value == selected
                Box(
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .selectable(active, enabled = enabled, role = Role.RadioButton) {
                            if (!active) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(value)
                            }
                        }
                        .heightIn(min = 38.dp)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (active) colors.text else colors.secondary,
                        fontSize = 14.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
