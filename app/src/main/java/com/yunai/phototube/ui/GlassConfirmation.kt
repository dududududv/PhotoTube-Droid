package com.yunai.phototube.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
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
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.MediaColors
import com.yunai.phototube.ui.theme.ThemeSystemBars

/** Findroid-aligned floating Liquid Glass dialog/sheet with clear Primary vs Secondary hierarchy. */
@Composable
internal fun GlassConfirmation(
    backdrop: Backdrop,
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancelLabel: String? = "取消",
    destructive: Boolean = false,
    media: Boolean = false,
    busy: Boolean = false,
    confirmEnabled: Boolean = true,
    closeOnConfirm: Boolean = true,
    closeRequested: Boolean = false,
    details: (@Composable (enabled: Boolean) -> Unit)? = null,
    alignment: Alignment = Alignment.Center,
    draggable: Boolean = false,
) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current || media
    val glass = LocalGlassAppearance.current
    val tilt = LocalGlassTilt.current
    val reduce = LocalReduceMotion.current
    val foreground = if (media) MediaColors.text else colors.text
    val secondary = if (media) MediaColors.secondary else colors.secondary
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    var closingAction by rememberSaveable { mutableIntStateOf(0) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val translation by animateFloatAsState(dragOffset, if (dragging || reduce) snap() else GlassSprings.snappyScale(), label = "sheet-drag")
    val density = LocalDensity.current
    val threshold = with(density) { 64.dp.toPx() }
    val velocityThreshold = with(density) { 900.dp.toPx() }
    val latestConfirm by rememberUpdatedState(onConfirm)
    val latestDismiss by rememberUpdatedState(onDismiss)

    fun finish(action: Int) { if (!busy && closingAction == 0) closingAction = action }
    LaunchedEffect(closeRequested, busy) { if (closeRequested && !busy) finish(2) }
    LaunchedEffect(closingAction) {
        if (closingAction == 0) {
            if (!reduce) progress.animateTo(1f, GlassSprings.apple(0.26f, 0.80f))
        } else {
            if (!reduce) progress.animateTo(0f, tween(140, easing = FastOutSlowInEasing))
            if (closingAction == 1) latestConfirm() else latestDismiss()
        }
    }

    val shape = RoundedCornerShape(28.dp)
    val useGlass = !reduce && isRenderEffectSupported()
    val surfaceColor = if (dark) Color(0xFF1C1F28).copy(alpha = 0.78f) else Color(0xFFFAFAFC).copy(alpha = 0.90f)
    val triggerConfirm = {
        if (closeOnConfirm) finish(1) else if (!busy && !closeRequested && closingAction == 0) latestConfirm()
    }
    val canConfirm = !busy && confirmEnabled && !closeRequested && closingAction == 0
    val canCancel = !busy && !closeRequested && closingAction == 0
    val sideBySide = cancelLabel != null && confirmLabel.length <= 4 && cancelLabel.length <= 4

    Dialog(
        onDismissRequest = { finish(2) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.apply {
                setDimAmount(0.42f * progress.value.coerceIn(0f, 1f))
                setWindowAnimations(0)
            }
        }
        ThemeSystemBars(media = media)
        Box(
            Modifier.fillMaxSize().pointerInput(busy) { detectTapGestures { finish(2) } }
                .safeDrawingPadding().imePadding().padding(horizontal = 20.dp, vertical = 18.dp),
            contentAlignment = alignment,
        ) {
            val cardModifier = if (useGlass) {
                Modifier.drawBackdrop(
                    backdrop = backdrop, shape = { shape },
                    effects = {
                        crystalGlassEffects(
                            GlassMaterial.Regular, appearanceBlur = maxOf(14f, glass.blur),
                            refractionHeightDp = 14f, refractionAmountDp = 24f,
                            dispersionStrength = glass.effectiveDispersion * 0.55f, lightAngleDeg = tilt.angle,
                        )
                    },
                    highlight = { crystalHighlight(dark, tilt.angle, intensity = if (dark) 0.58f else 0.82f, small = true) },
                    shadow = null,
                    layerBlock = {
                        this.shape = shape
                        shadowElevation = 24.dp.toPx()
                        val st = Color.Black.copy(alpha = if (dark) 0.60f else 0.20f)
                        ambientShadowColor = st; spotShadowColor = st
                    },
                    onDrawSurface = { drawCrystalGlassSurface(surfaceColor, dark = dark) },
                )
            } else {
                Modifier.clip(shape)
                    .background(if (dark) Color(0xFF151822).copy(alpha = 0.96f) else Color.White)
                    .border(0.6.dp, if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f), shape)
            }

            Column(
                Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = progress.value
                        alpha = p.coerceIn(0f, 1f)
                        val s = 0.94f + 0.06f * p
                        scaleX = s; scaleY = s
                        translationY = if (draggable) translation else 0f
                    }
                    .then(cardModifier)
                    .testTag("glass-confirmation")
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (draggable) {
                    Box(
                        Modifier.fillMaxWidth().height(24.dp).testTag("glass-sheet-handle")
                            .semantics {
                                contentDescription = "下拉关闭信息"
                                dismiss { if (canCancel) { finish(2); true } else false }
                            }
                            .draggable(
                                rememberDraggableState { d -> dragOffset = (dragOffset + d).coerceAtLeast(0f) },
                                Orientation.Vertical, enabled = canCancel,
                                onDragStarted = { dragOffset = translation; dragging = true },
                                onDragStopped = { v ->
                                    dragging = false
                                    if (dragOffset >= threshold || (dragOffset > 0f && v > velocityThreshold)) finish(2) else dragOffset = 0f
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(foreground.copy(alpha = 0.28f)))
                    }
                }
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(title, color = foreground, fontSize = 18.5.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp, textAlign = if (details == null) TextAlign.Center else TextAlign.Start,
                        modifier = Modifier.fillMaxWidth())
                    if (message.isNotBlank()) {
                        Text(message, color = secondary, fontSize = 14.sp, lineHeight = 20.sp,
                            textAlign = if (details == null) TextAlign.Center else TextAlign.Start,
                            modifier = Modifier.fillMaxWidth())
                    }
                    CompositionLocalProvider(LocalContentColor provides foreground) {
                        details?.invoke(closingAction == 0 && !busy)
                    }
                }
                if (busy) GlassInlineProgress()
                Spacer(Modifier.height(2.dp))
                if (sideBySide) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassSecondaryButton(cancelLabel!!, { finish(2) }, Modifier.weight(1f), enabled = canCancel, height = 46.dp, media = media)
                        GlassPrimaryButton(confirmLabel, triggerConfirm, Modifier.weight(1f), enabled = canConfirm, height = 46.dp, destructive = destructive)
                    }
                } else {
                    GlassPrimaryButton(confirmLabel, triggerConfirm, Modifier.fillMaxWidth(), enabled = canConfirm, height = 46.dp, destructive = destructive)
                    if (cancelLabel != null) {
                        GlassSecondaryButton(cancelLabel, { finish(2) }, Modifier.fillMaxWidth(), enabled = canCancel, height = 44.dp, media = media)
                    }
                }
            }
        }
    }
}
