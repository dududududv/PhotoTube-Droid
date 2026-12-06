package com.yunai.phototube.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.isRenderEffectSupported
import com.yunai.phototube.glass.GlassMaterial
import com.yunai.phototube.glass.GlassSprings
import com.yunai.phototube.glass.LocalGlassAppearance
import com.yunai.phototube.glass.LocalGlassTilt
import com.yunai.phototube.glass.LocalReduceMotion
import com.yunai.phototube.glass.crystalGlassEffects
import com.yunai.phototube.glass.crystalHighlight
import com.yunai.phototube.glass.drawCrystalGlassSurface
import com.yunai.phototube.glass.glassClickable
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.MediaColors

internal data class GlassMenuAction(
    val label: String,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val section: String? = null,
    val icon: ImageVector? = null,
    val selected: Boolean = icon == Icons.Rounded.Check,
    val onClick: () -> Unit,
)

internal data class GlassMenuPlacement(val offset: IntOffset, val origin: TransformOrigin)

/** Keep the menu on screen and grow from the closest point to its trigger. */
internal fun glassMenuPlacement(anchor: IntRect, window: IntSize, direction: LayoutDirection, size: IntSize, margin: Int = 0): GlassMenuPlacement {
    val preferredX = if (direction == LayoutDirection.Ltr) anchor.right - size.width else anchor.left
    val x = preferredX.coerceIn(margin, (window.width - size.width - margin).coerceAtLeast(margin))
    val preferredY = when {
        anchor.bottom + size.height <= window.height - margin -> anchor.bottom
        anchor.top >= size.height + margin -> anchor.top - size.height
        else -> anchor.bottom
    }
    val y = preferredY.coerceIn(margin, (window.height - size.height - margin).coerceAtLeast(margin))
    val pivotX = ((anchor.center.x - x).toFloat() / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
    val pivotY = ((anchor.center.y - y).toFloat() / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
    return GlassMenuPlacement(IntOffset(x, y), TransformOrigin(pivotX, pivotY))
}

/** Findroid-aligned iOS 26 Liquid Glass anchored popover menu with AGSL refraction. */
@Composable
internal fun GlassActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    backdrop: Backdrop,
    actions: List<GlassMenuAction>,
    media: Boolean = false,
    controls: (@Composable (enabled: Boolean) -> Unit)? = null,
) {
    if (!expanded) return
    val reduce = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    var closing by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    val dismiss by rememberUpdatedState(onDismiss)
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current || media
    val glass = LocalGlassAppearance.current
    val tilt = LocalGlassTilt.current
    val foreground = if (media) MediaColors.text else colors.text
    val subColor = if (media) MediaColors.tertiary else colors.tertiary
    val maxHeight = (LocalConfiguration.current.screenHeightDp - 100).coerceAtLeast(120).dp

    LaunchedEffect(closing) {
        if (!closing) {
            if (!reduce) progress.animateTo(1f, GlassSprings.apple(0.24f, 0.78f))
        } else {
            if (!reduce) progress.animateTo(0f, tween(130, easing = FastOutSlowInEasing))
            dismiss()
            pendingAction?.invoke()
        }
    }

    val edgeMargin = with(LocalDensity.current) { 8.dp.roundToPx() }
    val position = remember(edgeMargin) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val placement = glassMenuPlacement(anchorBounds, windowSize, layoutDirection, popupContentSize)
                origin = TransformOrigin(
                    ((anchorBounds.center.x - placement.offset.x - edgeMargin).toFloat() / (popupContentSize.width - 2 * edgeMargin).coerceAtLeast(1)).coerceIn(0f, 1f),
                    ((anchorBounds.center.y - placement.offset.y - edgeMargin).toFloat() / (popupContentSize.height - 2 * edgeMargin).coerceAtLeast(1)).coerceIn(0f, 1f),
                )
                return placement.offset
            }
        }
    }

    val shape = RoundedCornerShape(20.dp)
    val useGlass = !reduce && isRenderEffectSupported()
    val surfaceColor = if (dark) Color(0xFF14151A).copy(alpha = 0.72f) else Color(0xFFFAFAFC).copy(alpha = 0.86f)
    val surfaceModifier = if (useGlass) {
        Modifier.drawBackdrop(
            backdrop = backdrop, shape = { shape },
            effects = {
                crystalGlassEffects(
                    GlassMaterial.Regular, appearanceBlur = maxOf(18f, glass.blur),
                    refractionHeightDp = 14f, refractionAmountDp = 26f,
                    dispersionStrength = glass.effectiveDispersion * 0.62f, lightAngleDeg = tilt.angle,
                )
            },
            highlight = { crystalHighlight(dark, tilt.angle, intensity = if (dark) 0.64f else 0.84f, small = true) },
            shadow = null,
            layerBlock = {
                this.shape = shape
                shadowElevation = 22.dp.toPx()
                val st = Color.Black.copy(alpha = if (dark) 0.56f else 0.18f)
                ambientShadowColor = st; spotShadowColor = st
            },
            onDrawSurface = { drawCrystalGlassSurface(surfaceColor, dark = dark) },
        )
    } else {
        Modifier.clip(shape)
            .background(if (dark) Color(0xFF161820).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.98f))
            .border(0.6.dp, if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f), shape)
    }

    Popup(popupPositionProvider = position, onDismissRequest = { closing = true }, properties = PopupProperties(focusable = true)) {
        Box(Modifier.testTag("glass-menu-safe-frame").padding(8.dp)) {
            Column(
                Modifier
                    .widthIn(min = 216.dp, max = 264.dp)
                    .width(248.dp)
                    .heightIn(max = maxHeight)
                    .graphicsLayer {
                        val p = progress.value
                        alpha = p.coerceIn(0f, 1f)
                        val s = 0.90f + 0.10f * p
                        scaleX = s; scaleY = s
                        transformOrigin = origin
                    }
                    .then(surfaceModifier)
                    .testTag("glass-action-menu")
                    .verticalScroll(rememberScrollState())
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                controls?.invoke(!closing)
                actions.forEachIndexed { index, item ->
                    if (item.section != null && (index == 0 || item.section != actions[index - 1].section)) {
                        if (index > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).height(0.5.dp).background(if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)))
                        Text(item.section, color = subColor, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.35.sp,
                            modifier = Modifier.padding(start = 12.dp, top = if (index == 0) 5.dp else 4.dp, bottom = 3.dp))
                    }
                    val active = item.selected
                    val textTint = (when {
                        item.destructive -> if (media) MediaColors.destructive else colors.destructive
                        active -> foreground
                        else -> foreground.copy(alpha = 0.90f)
                    }).copy(alpha = if (item.enabled) 1f else 0.40f)
                    val iconTint = (when {
                        item.destructive -> if (media) MediaColors.destructive else colors.destructive
                        item.icon == Icons.Rounded.Check -> colors.accent
                        else -> foreground.copy(alpha = 0.72f)
                    }).copy(alpha = if (item.enabled) 1f else 0.38f)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (active) (if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.055f)) else Color.Transparent)
                            .glassClickable(enabled = item.enabled && !closing, role = Role.Button, pressedScale = 0.97f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                pendingAction = item.onClick
                                closing = true
                            }
                            .heightIn(min = 44.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(item.label, color = textTint, fontSize = 14.5.sp, lineHeight = 19.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        item.icon?.let { Icon(it, null, Modifier.size(18.dp), tint = iconTint) }
                    }
                }
            }
        }
    }
}
