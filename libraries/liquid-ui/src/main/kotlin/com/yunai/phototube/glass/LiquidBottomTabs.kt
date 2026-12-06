package com.yunai.phototube.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asComposeShader
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.tanh

/**
 * 4-layer iOS 26 Liquid Glass floating tab bar with 360° draggable magnifying crystal droplet,
 * pixel-accurate accent tinting inside the lens, dual dark/light tuning, and tap-to-reselect.
 */
@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    surfaceOpacity: Float = 0.28f,
    barHeight: Dp = 56.dp,
    onTabReselected: () -> Unit = {},
    navWidth: Dp? = null,
    trayStretchX: Float = 1f,
    trayStretchY: Float = 1f,
    content: @Composable RowScope.() -> Unit,
) {
    val appearance = LocalGlassAppearance.current
    val palette = LocalGlassPalette.current
    val dark = palette.isDark
    val reduce = LocalReduceMotion.current

    if (reduce || !isRenderEffectSupported()) {
        FallbackBottomTabs(tabsCount, selectedTabIndex(), barHeight, navWidth, dark, palette, modifier, content)
        return
    }

    val tilt = LocalGlassTilt.current
    val haptics = LocalHapticFeedback.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val scope = rememberCoroutineScope()
    val selectCb = rememberUpdatedState(onTabSelected)
    val reselectCb = rememberUpdatedState(onTabReselected)
    val stretchXState = rememberUpdatedState(trayStretchX)
    val stretchYState = rememberUpdatedState(trayStretchY)

    val containerColor = if (dark) {
        Color(0xFF3E424D).copy(alpha = (surfaceOpacity + 0.08f).coerceIn(0.24f, 0.56f))
    } else {
        Color(0xFFF6F7FA).copy(alpha = (surfaceOpacity + 0.34f).coerceIn(0.48f, 0.78f))
    }
    val restSelectionFill = if (dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.065f)
    val accentColor = if (dark) lerpColor(palette.navigationAccent, Color.White, 0.12f) else palette.navigationAccent

    val trayLayer = rememberGraphicsLayer()
    val trayExport = rememberLayerBackdrop(trayLayer)
    val tabsBackdrop = rememberLayerBackdrop()
    val droplet = remember(scope, tabsCount) {
        CrystalDropletMotion2D(scope, selectedTabIndex().coerceIn(0, (tabsCount - 1).coerceAtLeast(0)), tabsCount)
    }
    LaunchedEffect(selectedTabIndex, droplet) {
        snapshotFlow { selectedTabIndex() }.collectLatest { droplet.syncExternal(it) }
    }
    val trayCaustic = remember { if (isRuntimeShaderSupported()) RuntimeShader(CAUSTIC_SHEEN_SHADER) else null }
    val dropCaustic = remember { if (isRuntimeShaderSupported()) RuntimeShader(CAUSTIC_SHEEN_SHADER) else null }

    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val resolvedNavDp = navWidth ?: maxWidth
        val navPx = with(density) { resolvedNavDp.toPx().fastCoerceAtLeast(1f) }
        val navPxState = rememberUpdatedState(navPx)
        val tabW = with(density) { (navPx - 8.dp.toPx()).fastCoerceAtLeast(1f) / tabsCount.coerceAtLeast(1) }
        val tabWDp = with(density) { tabW.toDp() }
        val maxDropY = with(density) { 11.dp.toPx() }
        val maxOverX = with(density) { 14.dp.toPx() }
        val lastRadius = remember { floatArrayOf(-1f) }

        Box(
            Modifier.fillMaxWidth().height(barHeight)
                .dropletTabGestures(tabsCount, isLtr, droplet, navPxState, haptics, selectCb, reselectCb),
            contentAlignment = Alignment.CenterStart,
        ) {
            // Layer 1: Crystal dock tray
            Box(
                Modifier.fillMaxWidth().height(barHeight).drawBackdrop(
                    backdrop = backdrop, exportedBackdrop = trayExport, shape = { CircleShape },
                    effects = {
                        crystalGlassEffects(
                            GlassMaterial.Regular, appearance.blur, appearance.refractionHeight,
                            appearance.refractionAmount, appearance.effectiveDispersion, lightAngleDeg = tilt.angle,
                        )
                    },
                    highlight = { crystalHighlight(dark, tilt.angle, intensity = if (dark) 0.66f else 0.84f, small = true) },
                    shadow = null,
                    layerBlock = {
                        shape = CircleShape
                        shadowElevation = lerp(8f, 13f, droplet.pressProgress).dp.toPx()
                        val st = Color.Black.copy(alpha = if (dark) 0.48f else 0.16f)
                        ambientShadowColor = st; spotShadowColor = st
                        translationX = droplet.trayOffset.x; translationY = droplet.trayOffset.y
                        val ps = if (abs(droplet.trayScaleProgress) > 0.0005f && size.width > 0f) {
                            1f + (5.dp.toPx() / size.width).coerceAtMost(0.03f) * droplet.trayScaleProgress
                        } else 1f
                        scaleX = ps * stretchXState.value; scaleY = ps * stretchYState.value
                    },
                    onDrawSurface = {
                        val r = size.minDimension * 0.5f
                        if (r != lastRadius[0]) { lastRadius[0] = r; trayLayer.clip = true; trayLayer.setRoundRectOutline(cornerRadius = r) }
                        drawCrystalGlassSurface(containerColor, dark = dark)
                    },
                ),
            ) {
                Box(Modifier.fillMaxSize().drawWithContent {
                    val p = droplet.pressProgress
                    if (p > 0.005f && trayCaustic != null && !size.isEmpty()) {
                        trayCaustic.setFloatUniform("size", size.width, size.height)
                        trayCaustic.setFloatUniform("position", droplet.fingerNorm.x * size.width, droplet.fingerNorm.y * size.height)
                        trayCaustic.setFloatUniform("progress", p * 0.82f)
                        trayCaustic.setFloatUniform("isDark", if (dark) 1f else 0f)
                        drawRect(ShaderBrush(trayCaustic.asComposeShader()), blendMode = BlendMode.SrcOver)
                    }
                })
            }

            // Layer 2: Inactive tab glyphs
            Row(
                Modifier.width(resolvedNavDp).height(barHeight).graphicsLayer {
                    alpha = if (dark) 0.78f else 0.74f
                    translationX = droplet.trayOffset.x; translationY = droplet.trayOffset.y
                    val s = if (size.width > 0f) 1f + (5.dp.toPx() / size.width).coerceAtMost(0.03f) * droplet.trayScaleProgress else 1f
                    scaleX = s; scaleY = s
                }.padding(4.dp),
                verticalAlignment = Alignment.CenterVertically, content = content,
            )

            // Layer 3: Accent-tinted glyph source sampled strictly inside the droplet lens
            CompositionLocalProvider(LocalLiquidBottomTabScale provides { lerp(1f, 1.05f, droplet.opticalActivity) }) {
                Row(
                    Modifier.clearAndSetSemantics {}.alpha(0f).width(resolvedNavDp).height(barHeight).graphicsLayer {
                        translationX = droplet.trayOffset.x; translationY = droplet.trayOffset.y
                        val s = if (size.width > 0f) 1f + (5.dp.toPx() / size.width).coerceAtMost(0.03f) * droplet.trayScaleProgress else 1f
                        scaleX = s; scaleY = s
                    }.layerBackdrop(tabsBackdrop).padding(4.dp).graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                    verticalAlignment = Alignment.CenterVertically, content = content,
                )
            }

            val restFill = rememberCanvasBackdrop {
                val a = (1f - droplet.opticalActivity).fastCoerceIn(0f, 1f)
                if (a > 0.005f) drawRect(restSelectionFill, alpha = a)
            }

            // Layer 4: Floating 2D magnifying crystal droplet
            Box(
                Modifier.padding(horizontal = 4.dp).width(tabWDp).height(barHeight - 8.dp).drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, trayExport, restFill, tabsBackdrop),
                    shape = { CircleShape },
                    effects = {
                        val opt = droplet.opticalActivity
                        if (opt > 0.01f && isRuntimeShaderSupported()) {
                            val pad = padding.toInt().toFloat()
                            runtimeShaderEffect("DropletMagnifierV4", DROPLET_MAGNIFIER_SHADER, "content") {
                                setFloatUniform("size", size.width, size.height); setFloatUniform("offset", -pad, -pad)
                                setFloatUniform("progress", opt); setFloatUniform("rimWidth", 4.8.dp.toPx())
                                setFloatUniform("rimRefraction", 13.dp.toPx())
                                setFloatUniform("dispersion", appearance.effectiveDispersion * 0.72f)
                            }
                        }
                    },
                    highlight = {
                        val opt = droplet.opticalActivity
                        if (opt <= 0.01f) null else {
                            val svx = (if (isLtr) droplet.valueVelocity else -droplet.valueVelocity) * tabW + droplet.overscrollXVelocity
                            crystalHighlight(dark, droplet.steeredAngle(tilt.angle, svx), opt * 0.84f, small = true, pressProgress = opt)
                        }
                    },
                    shadow = null,
                    layerBlock = {
                        val opt = droplet.opticalActivity
                        val detach = (abs(droplet.dropletY) / maxDropY.fastCoerceAtLeast(1f)).fastCoerceIn(0f, 1f)
                        shape = CircleShape
                        shadowElevation = lerp(0f, 12f, max(opt * 0.78f, detach)).dp.toPx()
                        val st = Color.Black.copy(alpha = lerp(0f, if (dark) 0.50f else 0.18f, max(opt, detach)))
                        ambientShadowColor = st; spotShadowColor = st
                        translationX = (if (isLtr) droplet.value else -droplet.value) * tabW + droplet.overscrollX + droplet.trayOffset.x
                        translationY = droplet.dropletY + droplet.trayOffset.y
                        val svx = (if (isLtr) droplet.valueVelocity else -droplet.valueVelocity) * tabW + droplet.overscrollXVelocity
                        val vx = if (droplet.isTouching && droplet.didDragThisGesture) droplet.dragVelX else svx
                        val vy = if (droplet.isTouching && droplet.didDragThisGesture) droplet.dragVelY else droplet.dropletYVelocity
                        val nvx = tanh((vx / 1050f).fastCoerceIn(-3f, 3f)); val nvy = tanh((vy / 1000f).fastCoerceIn(-3f, 3f))
                        val px = tanh(droplet.overscrollX / maxOverX.fastCoerceAtLeast(1f)); val py = tanh(droplet.dropletY / maxDropY.fastCoerceAtLeast(1f))
                        val net = ((nvx * nvx * 0.20f + px * px * 0.14f) - (nvy * nvy * 0.20f + py * py * 0.15f) + droplet.aspectWobble).fastCoerceIn(-0.18f, 0.18f)
                        scaleX = droplet.baseScale * exp(net); scaleY = droplet.baseScale * exp(-net)
                    },
                    onDrawSurface = {
                        val opt = droplet.opticalActivity
                        if (opt > 0.01f) drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = (if (dark) 0.09f else 0.26f) * opt), 1f to Color.Transparent))
                    },
                    onDrawFront = {
                        val energy = max(droplet.pressProgress * 0.72f, droplet.flightProgress * 0.42f)
                        if (energy > 0.005f && dropCaustic != null && !size.isEmpty()) {
                            val lx = if (droplet.pressProgress >= droplet.flightProgress) {
                                val bw = tabW * tabsCount + 8.dp.toPx()
                                val left = 4.dp.toPx() + (if (isLtr) droplet.value * tabW else bw - 8.dp.toPx() - (droplet.value + 1f) * tabW) + droplet.overscrollX + droplet.trayOffset.x
                                droplet.fingerNorm.x * bw - left
                            } else {
                                val lead = tanh(((if (isLtr) droplet.valueVelocity else -droplet.valueVelocity) * tabW / 900f).fastCoerceIn(-2f, 2f))
                                size.width * (0.5f + lead * 0.24f)
                            }
                            val ly = if (droplet.pressProgress >= droplet.flightProgress) {
                                droplet.fingerNorm.y * barHeight.toPx() - (4.dp.toPx() + droplet.dropletY + droplet.trayOffset.y)
                            } else size.height * 0.42f
                            dropCaustic.setFloatUniform("size", size.width, size.height); dropCaustic.setFloatUniform("position", lx, ly)
                            dropCaustic.setFloatUniform("progress", energy); dropCaustic.setFloatUniform("isDark", if (dark) 1f else 0f)
                            drawRect(ShaderBrush(dropCaustic.asComposeShader()), blendMode = BlendMode.SrcOver)
                        }
                    },
                ),
            )
        }
    }
}

@Composable
private fun FallbackBottomTabs(
    tabsCount: Int, selectedIndex: Int, barHeight: Dp, navWidth: Dp?,
    dark: Boolean, palette: GlassPalette, modifier: Modifier, content: @Composable RowScope.() -> Unit,
) {
    BoxWithConstraints(modifier.height(barHeight).clip(CircleShape).background(palette.fallbackSurface).border(0.55.dp, palette.borderSubtle, CircleShape), contentAlignment = Alignment.CenterStart) {
        val nw = navWidth ?: maxWidth
        val tw = ((nw - 8.dp) / tabsCount.coerceAtLeast(1)).coerceAtLeast(1.dp)
        Box(Modifier.padding(start = 4.dp + tw * selectedIndex.coerceIn(0, (tabsCount - 1).coerceAtLeast(0))).width(tw).height(barHeight - 8.dp).clip(CircleShape).background(if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f)))
        Row(Modifier.width(nw).height(barHeight).padding(4.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}
