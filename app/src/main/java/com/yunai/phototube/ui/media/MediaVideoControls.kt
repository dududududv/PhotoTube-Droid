package com.yunai.phototube.ui.media

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.isRenderEffectSupported
import com.yunai.phototube.glass.GlassMaterial
import com.yunai.phototube.glass.GlassSprings
import com.yunai.phototube.glass.LiquidButton
import com.yunai.phototube.glass.LocalGlassAppearance
import com.yunai.phototube.glass.LocalGlassTilt
import com.yunai.phototube.glass.LocalReduceMotion
import com.yunai.phototube.glass.crystalGlassEffects
import com.yunai.phototube.glass.crystalHighlight
import com.yunai.phototube.glass.drawCrystalGlassSurface
import com.yunai.phototube.ui.theme.MediaColors

/** Crystal flat Liquid Glass circular button over live photo/video (Findroid PlayerGlass style). */
@Composable
internal fun MediaGlassButton(
    label: String,
    symbol: MediaSymbol,
    backdrop: Backdrop,
    onClick: () -> Unit,
    filled: Boolean = false,
    tint: Color = MediaColors.text,
    enabled: Boolean = true,
    surfaceColor: Color = MediaColors.crystalTint,
) {
    LiquidButton(
        onClick = { if (enabled) onClick() },
        backdrop = backdrop,
        modifier = Modifier.size(44.dp).graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .semantics { contentDescription = label; if (!enabled) disabled() },
        shape = CircleShape,
        horizontalPadding = 0.dp,
        minHeight = 44.dp,
        small = true,
        highlightIntensity = 0.92f,
        darkOverride = true,
        surfaceColor = surfaceColor,
    ) { MediaIcon(symbol, tint, filled) }
}

/** Unified smoky-crystal AGSL glass modifier for floating viewer capsules & seek pills. */
@Composable
internal fun Modifier.mediaGlass(
    scene: Backdrop,
    scrimAlpha: Float = 0.28f,
    surfaceColor: Color = Color(0xFF14161D).copy(alpha = scrimAlpha),
    blurOverrideDp: Float? = null,
): Modifier {
    val glass = LocalGlassAppearance.current
    val tilt = LocalGlassTilt.current
    val reduce = LocalReduceMotion.current
    if (reduce || !isRenderEffectSupported()) {
        return clip(CircleShape)
            .background(Color(0xFF141416).copy(alpha = maxOf(0.74f, scrimAlpha)))
            .border(0.6.dp, Color.White.copy(alpha = 0.20f), CircleShape)
    }
    return drawBackdrop(
        backdrop = scene,
        shape = { CircleShape },
        effects = {
            crystalGlassEffects(
                GlassMaterial.Regular,
                appearanceBlur = blurOverrideDp ?: glass.blur,
                refractionHeightDp = glass.refractionHeight,
                refractionAmountDp = glass.refractionAmount,
                dispersionStrength = glass.effectiveDispersion * 0.85f,
                lightAngleDeg = tilt.angle,
            )
        },
        highlight = { crystalHighlight(dark = true, angleDeg = tilt.angle, intensity = 0.88f, small = true) },
        shadow = null,
        layerBlock = {
            shape = CircleShape
            shadowElevation = 8.dp.toPx()
            val st = Color.Black.copy(alpha = 0.44f)
            ambientShadowColor = st; spotShadowColor = st
        },
        onDrawSurface = { drawCrystalGlassSurface(surfaceColor, dark = true) },
    )
}

@Composable
internal fun MediaAction(
    label: String,
    symbol: MediaSymbol,
    onClick: () -> Unit,
    filled: Boolean = false,
    tint: Color = MediaColors.text,
    enabled: Boolean = true,
    popOnFilled: Boolean = false,
) {
    val reduce = LocalReduceMotion.current
    val pop = remember { Animatable(1f) }
    var prev by remember { mutableStateOf(filled) }
    LaunchedEffect(filled) {
        if (popOnFilled && filled && !prev && !reduce) {
            pop.snapTo(1.26f)
            pop.animateTo(1f, GlassSprings.bouncyScale())
        } else pop.snapTo(1f)
        prev = filled
    }
    IconButton(enabled = enabled, onClick = onClick, modifier = Modifier.size(44.dp).semantics { contentDescription = label }) {
        Box(Modifier.graphicsLayer { val s = pop.value; scaleX = s; scaleY = s }) {
            MediaIcon(symbol, tint, filled)
        }
    }
}

@Composable
internal fun MediaFilmstrip(media: List<Photo>, current: Int, onSelect: (Int) -> Unit) {
    val state = rememberLazyListState()
    val reduce = LocalReduceMotion.current
    LaunchedEffect(current) { state.animateScrollToItem((current - 2).coerceAtLeast(0)) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stripWidth = 50.dp + 28.dp * (media.size - 1) + 4.dp * (media.size - 1)
        val inset = maxOf(22.dp, (maxWidth - stripWidth) / 2)
        LazyRow(
            Modifier.fillMaxWidth().height(56.dp).testTag("media-filmstrip"),
            state = state,
            contentPadding = PaddingValues(horizontal = inset),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(media, key = { _, photo -> photo.id }) { index, photo ->
                val active = index == current
                val width by animateDpAsState(if (active) 50.dp else 28.dp, if (reduce) snap() else GlassSprings.snappyDp(), label = "strip-w")
                val height by animateDpAsState(if (active) 50.dp else 40.dp, if (reduce) snap() else GlassSprings.snappyDp(), label = "strip-h")
                Box(
                    Modifier.width(width).height(height).clip(RoundedCornerShape(7.dp))
                        .border(if (active) 1.8.dp else 0.5.dp, if (active) Color.White else Color.White.copy(alpha = 0.14f), RoundedCornerShape(7.dp))
                        .clickable { onSelect(index) }
                        .semantics { contentDescription = "缩略图：${photo.name}"; selected = active },
                ) {
                    MediaArtwork(photo, Modifier.fillMaxSize(), description = null)
                    if (photo.video) Box(Modifier.align(Alignment.Center).size(16.dp)) { MediaIcon(MediaSymbol.PLAY) }
                }
            }
        }
    }
}

@Composable
internal fun MediaVideoControls(playback: VideoPlayback, scene: Backdrop, landscape: Boolean, gestureSeek: Long?, accent: Color) {
    var seeking by remember { mutableStateOf(false) }
    var target by remember { mutableFloatStateOf(0f) }
    val duration = playback.duration.coerceAtLeast(1L)
    val framePosition = remember(playback) { mutableLongStateOf(playback.position) }
    LaunchedEffect(playback, playback.playing) {
        if (playback.playing) while (true) {
            withInfiniteAnimationFrameNanos { framePosition.longValue = playback.player.currentPosition }
        }
    }
    val trackHeight by animateDpAsState(if (seeking) 7.dp else 4.dp, GlassSprings.snappyDp(), label = "track-h")
    Column(Modifier.fillMaxWidth(if (landscape) 0.84f else 1f).padding(horizontal = if (landscape) 0.dp else 20.dp).testTag("viewer-video-controls")) {
        Row(Modifier.fillMaxWidth().mediaGlass(scene, blurOverrideDp = 8f).padding(horizontal = 4.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            MediaAction(if (playback.wantsPlay) "暂停视频" else "播放视频", if (playback.wantsPlay) MediaSymbol.PAUSE else MediaSymbol.PLAY, playback::toggle)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                Box(
                    Modifier.fillMaxWidth().height(44.dp).testTag("video-timeline")
                        .semantics {
                            contentDescription = "视频进度"
                            progressBarRangeInfo = ProgressBarRangeInfo(playback.position.toFloat().coerceIn(0f, duration.toFloat()), 0f..duration.toFloat())
                            setProgress { v -> val p = v.coerceIn(0f, duration.toFloat()).toLong(); playback.player.seekTo(p); playback.position = p; true }
                        }
                        .pointerInput(playback, duration) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume(); playback.player.pause(); seeking = true
                                fun upd(x: Float) { target = (x / size.width).coerceIn(0f, 1f) * duration }
                                upd(down.position.x)
                                var committed = false
                                try {
                                    do {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (ch.isConsumed) break
                                        upd(ch.position.x); committed = ch.changedToUp(); ch.consume()
                                    } while (!committed)
                                } finally {
                                    if (committed && !playback.released) { playback.player.seekTo(target.toLong()); playback.position = target.toLong() }
                                    seeking = false; playback.resumeAfterSeek()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Spacer(Modifier.fillMaxWidth().height(trackHeight).clip(CircleShape).drawWithContent {
                        drawRect(Color.White.copy(alpha = 0.24f))
                        val pos = when {
                            gestureSeek != null -> gestureSeek.toFloat()
                            seeking -> target
                            playback.playing -> framePosition.longValue.toFloat()
                            else -> playback.position.toFloat()
                        }
                        drawRect(if (seeking) accent else Color.White, size = Size(size.width * (pos / duration).coerceIn(0f, 1f), size.height))
                    })
                }
                val displayPos = if (seeking) target.toLong() else playback.position
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { alpha = if (seeking) 0.92f else 0f }, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(mediaTime(displayPos), color = MediaColors.secondary, fontSize = 10.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                    Text("−${mediaTime((duration - displayPos).coerceAtLeast(0L))}", color = MediaColors.secondary, fontSize = 10.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                }
            }
            Spacer(Modifier.width(8.dp))
            MediaAction(if (playback.muted) "开启声音" else "静音", if (playback.muted) MediaSymbol.MUTED else MediaSymbol.SOUND, playback::toggleSound)
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
internal fun MediaViewerHeading(date: String, subtitle: String, scene: Backdrop, glass: Boolean) {
    val shadow = Shadow(Color.Black.copy(alpha = 0.62f), Offset(0f, 1.5f), 8f)
    Column(
        Modifier.testTag("media-heading").then(
            if (glass) Modifier.mediaGlass(scene, scrimAlpha = 0.48f, blurOverrideDp = 10f).padding(horizontal = 18.dp, vertical = 5.dp)
            else Modifier.padding(horizontal = 8.dp),
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(date, style = TextStyle(color = MediaColors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum", shadow = if (glass) null else shadow), maxLines = 1)
        Text(subtitle, style = TextStyle(color = MediaColors.secondary, fontSize = 11.5.sp, shadow = if (glass) null else shadow), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
