package com.yunai.phototube.glass

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** System reduced-motion preference; springs fall back to snap() when true. */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * WWDC Fluid Interfaces spring physics translated to Compose stiffness via k = (2π / response)².
 */
object GlassSprings {
    private const val TWO_PI_SQUARED = 39.4784176f

    fun <T> apple(
        response: Float,
        dampingFraction: Float,
        visibilityThreshold: T? = null,
    ): SpringSpec<T> =
        spring(
            dampingRatio = dampingFraction,
            stiffness = TWO_PI_SQUARED / (response * response),
            visibilityThreshold = visibilityThreshold,
        )

    fun <T> snappy(visibilityThreshold: T? = null): SpringSpec<T> =
        apple(response = 0.28f, dampingFraction = 0.78f, visibilityThreshold = visibilityThreshold)

    fun <T> bouncy(visibilityThreshold: T? = null): SpringSpec<T> =
        apple(response = 0.42f, dampingFraction = 0.72f, visibilityThreshold = visibilityThreshold)

    fun <T> cinematic(visibilityThreshold: T? = null): SpringSpec<T> =
        apple(response = 0.46f, dampingFraction = 0.88f, visibilityThreshold = visibilityThreshold)

    fun <T> critical(visibilityThreshold: T? = null): SpringSpec<T> =
        apple(response = 0.34f, dampingFraction = 1f, visibilityThreshold = visibilityThreshold)

    fun <T> interactive(visibilityThreshold: T? = null): SpringSpec<T> =
        apple(response = 0.16f, dampingFraction = 0.86f, visibilityThreshold = visibilityThreshold)

    fun snappyScale(): SpringSpec<Float> = snappy(visibilityThreshold = 0.001f)
    fun bouncyScale(): SpringSpec<Float> = bouncy(visibilityThreshold = 0.001f)
    fun criticalScale(): SpringSpec<Float> = critical(visibilityThreshold = 0.001f)
    fun snappyDp(): SpringSpec<Dp> = snappy(visibilityThreshold = 0.5.dp)
    fun criticalDp(): SpringSpec<Dp> = critical(visibilityThreshold = 0.5.dp)
    fun snappyIntOffset(): SpringSpec<IntOffset> = snappy(visibilityThreshold = IntOffset.VisibilityThreshold)
    fun criticalIntSize(): SpringSpec<IntSize> = critical(visibilityThreshold = IntSize.VisibilityThreshold)
}

fun Modifier.glassPress(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.968f,
): Modifier = composed {
    val reduce = LocalReduceMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && !reduce) pressedScale else 1f,
        animationSpec = if (reduce) snap() else GlassSprings.snappyScale(),
        label = "glass-press",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.glassClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    pressedScale: Float = 0.968f,
    onClick: () -> Unit,
): Modifier = composed {
    val reduce = LocalReduceMotion.current
    val interactions = remember { MutableInteractionSource() }
    this.glassPress(interactions, enabled = enabled, pressedScale = pressedScale)
        .clickable(
            interactionSource = interactions,
            indication = if (reduce) LocalIndication.current else null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick,
        )
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.glassCombinedClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.968f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val reduce = LocalReduceMotion.current
    val interactions = remember { MutableInteractionSource() }
    this.glassPress(interactions, enabled = enabled, pressedScale = pressedScale)
        .combinedClickable(
            interactionSource = interactions,
            indication = if (reduce) LocalIndication.current else null,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
        )
}

/** Dual-theme adaptive shimmer skeleton replacing raw "正在加载" placeholders. */
@Composable
fun GlassShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(4.dp),
    dark: Boolean = LocalGlassPalette.current.isDark,
) {
    val base = if (dark) Color(0xFF141720) else Color(0xFFE9EBEF)
    val highlight = if (dark) Color(0xFF222735) else Color(0xFFF5F6F8)
    if (LocalReduceMotion.current) {
        Box(modifier.clip(shape).background(base))
        return
    }
    val shimmerColors = remember(base, highlight) { listOf(base, highlight, base) }
    val transition = rememberInfiniteTransition(label = "glass-shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer-shift",
    )
    Box(
        modifier.clip(shape).drawBehind {
            drawRect(base)
            val w = size.width
            if (w > 0f) {
                val band = (w * 0.55f).coerceAtLeast(120.dp.toPx())
                val startX = shift * (w + band) - band
                drawRect(
                    Brush.linearGradient(
                        colors = shimmerColors,
                        start = Offset(startX, 0f),
                        end = Offset(startX + band, size.height * 0.45f),
                    ),
                )
            }
        },
    )
}
