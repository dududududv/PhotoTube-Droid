package com.yunai.phototube.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.isRenderEffectSupported
import com.yunai.phototube.glass.CrystalPressState
import com.yunai.phototube.glass.GlassMaterial
import com.yunai.phototube.glass.GlassSprings
import com.yunai.phototube.glass.LiquidBottomTab
import com.yunai.phototube.glass.LiquidBottomTabs
import com.yunai.phototube.glass.LocalGlassAppearance
import com.yunai.phototube.glass.LocalGlassPalette
import com.yunai.phototube.glass.LocalGlassTilt
import com.yunai.phototube.glass.LocalReduceMotion
import com.yunai.phototube.glass.crystalGlassEffects
import com.yunai.phototube.glass.crystalHighlight
import com.yunai.phototube.glass.drawCrystalGlassSurface
import com.yunai.phototube.ui.icons.Photo
import com.yunai.phototube.ui.icons.PhotoAlbum
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Stable
internal class BrowseChromeState {
    var compact by mutableStateOf(false)
    var scrollToTopTick by mutableIntStateOf(0)

    fun requestScrollToTop() {
        compact = false
        scrollToTopTick++
    }
}

internal val LocalBrowseChrome = staticCompositionLocalOf<BrowseChromeState?> { null }

@Composable
internal fun rememberBrowseScrollModifier(chrome: BrowseChromeState): Modifier {
    val threshold = with(LocalDensity.current) { 36.dp.toPx() }
    val reduce = LocalReduceMotion.current
    val connection = remember(chrome, threshold, reduce) {
        object : NestedScrollConnection {
            var accumulated = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!reduce && source == NestedScrollSource.UserInput && available.y != 0f) {
                    if (accumulated * available.y < 0f) accumulated = 0f
                    accumulated += available.y
                    if (abs(accumulated) > threshold) {
                        chrome.compact = accumulated < 0f
                        accumulated = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }
    return Modifier.nestedScroll(connection)
}

private fun dockSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0).fastCoerceAtLeast(0.0001f)).fastCoerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Findroid-inspired iOS 26 floating Liquid Glass dock:
 * unified centered crystal capsule at rest that smoothly parts into Tab bar + Search orb
 * with a surface-tension pinch wave while scrolling down, recombining magnetically on scroll up.
 */
@Composable
internal fun LiquidBrowseDock(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onReselectTab: () -> Unit,
    onSearchClick: () -> Unit,
    searchLabel: String,
    compact: Boolean,
    backdrop: Backdrop,
    insets: CornerInsets,
    opacity: Float,
    modifier: Modifier = Modifier,
) {
    val reduce = LocalReduceMotion.current
    val palette = LocalGlassPalette.current
    val splitTarget = if (compact && !reduce) 1f else 0f
    val splitSpring = remember { GlassSprings.apple<Float>(0.42f, 0.84f, 0.0008f) }
    val mergeSpring = remember { GlassSprings.apple<Float>(0.36f, 0.82f, 0.0008f) }
    val splitRaw by animateFloatAsState(
        targetValue = splitTarget,
        animationSpec = when { reduce -> snap(); splitTarget > 0.5f -> splitSpring; else -> mergeSpring },
        label = "dock-split",
    )
    val t = splitRaw.fastCoerceIn(0f, 1f)
    val motionT = splitRaw.fastCoerceIn(-0.025f, 1.025f)
    val labelAlpha = (1f - dockSmoothstep(0f, 0.55f, t)).fastCoerceIn(0f, 1f)
    val selectedState = rememberUpdatedState(selectedTab)
    val readSelection = remember { { selectedState.value } }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().padding(start = insets.left, end = insets.right, bottom = insets.bottom),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val innerW = maxWidth.coerceAtLeast(160.dp)
        val inset = 4.dp
        val tabSlotW = lerp(74f, 58f, t).dp.coerceAtMost(((innerW - 60.dp) / 2f).coerceAtLeast(44.dp))
        val navW = tabSlotW * 2 + inset * 2
        val searchSlotW = 54.dp
        val barH = lerp(56f, 46f, t).dp
        val orbSize = barH
        val dropYPx = with(density) { (2f * t).dp.roundToPx() }

        val wavePhase = (t / 0.62f).fastCoerceIn(0f, 1f)
        val pinchWave = sin(wavePhase * PI.toFloat()) * (1f - wavePhase * 0.45f)
        val tailFactor = 1f - dockSmoothstep(0.02f, 0.36f, t)
        val trailingExt = searchSlotW * tailFactor
        val orbShellAlpha = dockSmoothstep(0.06f, 0.30f, t)
        val trayStretchX = 1f + pinchWave * 0.024f
        val trayStretchY = 1f - pinchWave * 0.016f
        val orbStretchX = lerp(0.92f, 1f, orbShellAlpha) + pinchWave * 0.11f
        val orbStretchY = lerp(0.96f, 1f, orbShellAlpha) - pinchWave * 0.06f

        val unifiedW = navW + searchSlotW
        val unifiedStart = ((innerW - unifiedW) * 0.5f).coerceAtLeast(0.dp)
        val navStartPx = with(density) { (unifiedStart.value * (1f - motionT)).dp.toPx().roundToInt() }
        val iconSize = lerp(21f, 20f, t).dp

        Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.CenterStart) {
            val direction = LocalLayoutDirection.current
            key(direction) {
                LiquidBottomTabs(
                    selectedTabIndex = readSelection,
                    onTabSelected = onSelectTab,
                    onTabReselected = onReselectTab,
                    backdrop = backdrop,
                    tabsCount = 2,
                    navWidth = navW,
                    surfaceOpacity = opacity,
                    barHeight = barH,
                    trayStretchX = trayStretchX,
                    trayStretchY = trayStretchY,
                    modifier = Modifier.offset { IntOffset(navStartPx, dropYPx) }.width(navW + trailingExt).height(barH).testTag("bottom-tabs"),
                ) {
                    val items = listOf(Triple(0, "图库", Icons.Rounded.Photo), Triple(1, "相册", Icons.Rounded.PhotoAlbum))
                    items.forEach { (idx, title, icon) ->
                        LiquidBottomTab(
                            onClick = { if (idx == selectedTab) onReselectTab() else onSelectTab(idx) },
                            modifier = Modifier.semantics { selected = selectedTab == idx; contentDescription = "${title}标签" },
                        ) {
                            Icon(icon, null, Modifier.size(iconSize), tint = palette.navigationContent)
                            Text(
                                title,
                                modifier = Modifier.height(13.dp * labelAlpha).clipToBounds().graphicsLayer { alpha = labelAlpha },
                                textAlign = TextAlign.Center,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                maxLines = 1,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.navigationContent,
                            )
                        }
                    }
                }
            }

            val searchCenterUnified = unifiedStart + navW + searchSlotW * 0.5f - inset
            val searchCenterSplit = innerW - orbSize * 0.5f
            val searchCenterDp = lerp(searchCenterUnified.value, searchCenterSplit.value, motionT).dp
            val touchW = lerp(searchSlotW.value, orbSize.value, t).dp
            val searchStartPx = with(density) { (searchCenterDp - touchW * 0.5f).toPx().roundToInt() }

            DetachedSearchOrb(
                onClick = onSearchClick,
                label = searchLabel,
                backdrop = backdrop,
                orbSize = orbSize,
                opacity = opacity,
                splitProgress = t,
                shellAlpha = orbShellAlpha,
                pinchWave = pinchWave,
                stretchX = orbStretchX,
                stretchY = orbStretchY,
                modifier = Modifier.offset { IntOffset(searchStartPx, dropYPx) }.width(touchW).height(barH),
            )
        }
    }
}

@Composable
private fun DetachedSearchOrb(
    onClick: () -> Unit, label: String, backdrop: Backdrop, orbSize: Dp, opacity: Float,
    splitProgress: Float, shellAlpha: Float, pinchWave: Float, stretchX: Float, stretchY: Float, modifier: Modifier,
) {
    val appearance = LocalGlassAppearance.current
    val palette = LocalGlassPalette.current
    val dark = palette.isDark
    val tilt = LocalGlassTilt.current
    val reduce = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val press = remember(scope, reduce) { if (reduce) null else CrystalPressState(scope, allowDrift = false) }
    val surfaceColor = if (dark) Color(0xFF3E424D).copy(alpha = (opacity + 0.08f).coerceIn(0.24f, 0.56f))
    else Color(0xFFF6F7FA).copy(alpha = (opacity + 0.34f).coerceIn(0.48f, 0.78f))

    Box(
        modifier
            .testTag("search-button")
            .semantics { contentDescription = label }
            .then(if (press != null) press.gestureModifier else Modifier)
            .clickable(interactionSource = null, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (shellAlpha > 0.004f) {
            if (reduce || !isRenderEffectSupported()) {
                Box(Modifier.size(orbSize).graphicsLayer { alpha = shellAlpha; scaleX = stretchX; scaleY = stretchY }
                    .clip(CircleShape).background(palette.fallbackSurface).border(0.5.dp, palette.borderSubtle, CircleShape))
            } else {
                Box(
                    Modifier.size(orbSize).drawBackdrop(
                        backdrop = backdrop, shape = { CircleShape },
                        effects = { crystalGlassEffects(GlassMaterial.Regular, appearance.blur, appearance.refractionHeight, appearance.refractionAmount, appearance.effectiveDispersion, lightAngleDeg = tilt.angle) },
                        highlight = { crystalHighlight(dark, press?.steeredAngle(tilt.angle) ?: tilt.angle, (if (dark) 0.66f else 0.84f) * shellAlpha, small = true, pressProgress = press?.pressProgress ?: 0f) },
                        shadow = null,
                        layerBlock = {
                            val p = press?.pressProgress ?: 0f
                            shape = CircleShape; alpha = shellAlpha
                            shadowElevation = (lerp(7f, 11f, p) * shellAlpha).dp.toPx()
                            val st = Color.Black.copy(alpha = (if (dark) 0.44f else 0.16f) * shellAlpha)
                            ambientShadowColor = st; spotShadowColor = st
                            val tap = 1f + 0.065f * (press?.scaleProgress ?: 0f)
                            scaleX = stretchX * tap; scaleY = stretchY * tap
                        },
                        onDrawSurface = { drawCrystalGlassSurface(surfaceColor, dark = dark) },
                    ).then(if (press != null) press.sheenModifier(dark) else Modifier),
                )
            }
        } else if (press != null) {
            Box(Modifier.padding(5.dp).fillMaxSize().graphicsLayer { alpha = press.pressProgress * (1f - shellAlpha) }
                .clip(CircleShape).background(if (dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.065f)))
        }
        val iconAlpha = lerp(0.78f, 0.96f, dockSmoothstep(0.15f, 0.85f, splitProgress))
        Icon(
            Icons.Outlined.Search, null,
            tint = palette.navigationContent.copy(alpha = iconAlpha),
            modifier = Modifier.size(20.dp).graphicsLayer {
                val s = (1f - 0.08f * (press?.pressProgress ?: 0f)) * (1f + pinchWave * 0.08f)
                scaleX = s; scaleY = s
            },
        )
    }
}
