package com.yunai.phototube.ui.media

import com.yunai.phototube.ui.GlassConfirmation
import com.yunai.phototube.ui.GlassActionMenu
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.glass.LiquidSlider
import com.yunai.phototube.glass.LocalGlassPalette

import com.yunai.phototube.data.photoTags
import com.yunai.phototube.data.AssetActions
import com.yunai.phototube.data.AssetAction

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.FileProvider
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.yunai.phototube.glass.LocalGlassAppearance
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.glass.LiquidButton
import com.yunai.phototube.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

internal data class ViewerRequest(val media: List<Photo>, val initialId: Int, val bounds: Map<Int, Rect>, val sourceCornerRadius: androidx.compose.ui.unit.Dp = 22.dp, val resolveSource: ((Int) -> Rect?)? = null)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MediaViewer(request: ViewerRequest, favorites: Set<Int>, onFavorite: (Int) -> Unit, onDelete: (Photo) -> Unit, onClose: () -> Unit, onRemoteChanged: () -> Unit = {}, onPageVisible: (Photo) -> Unit = {}, pagingStatus: @Composable () -> Unit = {}, paged: Boolean = false) {
    val media by rememberUpdatedState(request.media)
    val pager = rememberPagerState(initialPage = media.indexOfFirst { it.id == request.initialId }.coerceAtLeast(0)) { media.size }
    val current = media[pager.currentPage.coerceIn(media.indices)]
    LaunchedEffect(current.id, media) { onPageVisible(current) }
    LaunchedEffect(current.remote) {current.remote?.load()}
    val metadata = rememberMediaMetadata(current)
    var presented by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if(presented) 1f else 0f) }
    val mediaReady by remember { derivedStateOf { progress.value >= .999f } }
    val chromeReady by remember { derivedStateOf { progress.value > .9f } }
    val scope = rememberCoroutineScope()
    var closing by rememberSaveable { mutableStateOf(false) }
    var exitSource by remember { mutableStateOf<Rect?>(null) }
    val transitionSource = if (closing) exitSource else request.bounds[current.id]
    var sourceRestored by remember { mutableStateOf(false) }
    val sourceHandoff = LocalMediaSourceHandoff.current
    SideEffect {
        sourceHandoff?.source = transitionSource
        sourceHandoff?.opacity = { if (sourceRestored) 1f else 0f }
    }
    DisposableEffect(sourceHandoff) {
        onDispose { sourceHandoff?.source = null; sourceHandoff?.opacity = null }
    }

    var chrome by rememberSaveable { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    var info by rememberSaveable { mutableStateOf(false) }
    var detailBusy by remember { mutableStateOf(false) }
    var detailEditing by remember { mutableStateOf(false) }
    var detailBodyHeight by remember(current.id) { mutableIntStateOf(0) }
    var detailPull by remember { mutableFloatStateOf(0f) }
    val detailScroll = rememberScrollState()
    val detailEditingProgress by animateFloatAsState(if (detailEditing) 1f else 0f, spring(1f, 450f), label = "detail-tag-stage")
    val detailReveal = remember { Animatable(if (info) 1f else 0f) }
    LaunchedEffect(info) {
        detailReveal.animateTo(if (info) 1f else 0f, spring(1f, 450f))
        if (!info) { detailScroll.scrollTo(0); detailPull = 0f }
    }
    var more by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf(false) }
    var gestureSeek by remember { mutableStateOf<Long?>(null) }
    var remoteBusy by remember { mutableStateOf(false) }
    var privateConfirm by remember { mutableStateOf(false) }
    var privateAuthorization by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    val remoteFavorites = remember { mutableStateMapOf<String, Boolean>() }
    val remote = current.remote
    val isFavorite = if (remote == null) current.id in favorites else remoteFavorites[remote.asset.id] ?: remote.detail?.optBoolean("favorite", remote.asset.favorite) ?: remote.asset.favorite
    val viewerAccent = LocalThemeController.current.accent.dark
    val context = LocalContext.current
    val resources = LocalResources.current
    val scene = rememberLayerBackdrop()
    val detailsScene = rememberLayerBackdrop()
    var motionPlaying by remember(current.remote) {mutableStateOf(false)}
    val motionUrl=remote?.motionUrl()
    val videoMode=current.video || (motionPlaying && motionUrl!=null)
    val playback = if(videoMode) rememberVideoPlayback(current, mediaReady && !closing && !pager.isScrollInProgress && !info && detailReveal.value < .001f && !delete && !more && !sharing,if(motionPlaying) motionUrl else null) else null
    LaunchedEffect(playback?.wantsPlay) {
        if(motionPlaying && playback?.player?.playbackState==androidx.media3.common.Player.STATE_ENDED) motionPlaying=false
    }
    fun close() {
        if(closing) return
        exitSource = request.resolveSource?.let { it(current.id) } ?: request.bounds[current.id].takeIf { request.resolveSource == null }
        closing = true
        playback?.player?.pause()
        scope.launch {
            if (exitSource != null) {
                progress.animateTo(SourceHandoffFraction, spring(.92f, 550f))
                // The source and artwork belong to different windows. Present the
                // landed artwork before allowing the underlying tile to reappear.
                withFrameNanos { }
                withFrameNanos { }
                sourceRestored = true
                progress.animateTo(0f, tween(90))
            } else progress.animateTo(0f, spring(.92f, 550f))
            onClose()
        }
    }
    fun remoteAction(action: AssetAction, value: Boolean? = null, authorizedServer: com.yunai.phototube.data.PhotoTubeServer? = null) {
        val source = current.remote ?: return
        if (remoteBusy) return
        remoteBusy = true; actionError = null
        scope.launch {
            try {
                AssetActions(authorizedServer ?: source.server).execute(action, setOf(source.asset.id), value).requireSuccess(source.asset.id)
                withContext(Dispatchers.Main.immediate) {
                    if (action == AssetAction.FAVORITE) remoteFavorites[source.asset.id] = value!!
                    action.flag?.let { flag -> source.detail?.let { source.detail = org.json.JSONObject(it.toString()).put(flag, value) } }
                    onRemoteChanged()
                    if (action == AssetAction.PRIVATE) onClose() else if (action == AssetAction.TRASH) close()
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (problem: Exception) { withContext(Dispatchers.Main.immediate) {
                if(action==AssetAction.PRIVATE && value==true) {
                    android.widget.Toast.makeText(context,"私密操作未确认，请刷新图库核对",android.widget.Toast.LENGTH_LONG).show()
                    onRemoteChanged();onClose()
                } else actionError = problem.message ?: "操作失败"
            } }
            finally { remoteBusy = false; privateAuthorization = false }
        }
    }
    fun toggleFavorite() { if (current.remote == null) onFavorite(current.id) else remoteAction(AssetAction.FAVORITE, !isFavorite) }
    fun share() {
        if (current.remote?.server?.privateMedia == true) {
            actionError = "请先移出私密空间，再分享给其他应用"
            return
        }
                                if(!sharing) { sharing=true; scope.launch {
                                    try {
                                        val uri = withContext(Dispatchers.IO) {
                                            val directory = File(context.cacheDir,"shared-media").apply { mkdirs() }
                                            val file = File(directory,if(current.remote!=null) "${current.remote.asset.id}.${current.name.substringAfterLast('.',"bin").filter {it.isLetterOrDigit()}}" else "${resources.getResourceEntryName(current.id)}.${if(current.video) "mp4" else "jpg"}")
                                            if(current.remote!=null) {
                                                val source=current.remote
                                                source.server.client.newCall(okhttp3.Request.Builder().url(source.server.original(source.asset.id)).build()).execute().use {response ->
                                                    check(response.isSuccessful) {"无法读取分享文件"}
                                                    response.body.byteStream().use {input -> file.outputStream().use {input.copyTo(it)}}
                                                }
                                            } else if(!file.exists()) resources.openRawResource(current.id).use { input -> file.outputStream().use { input.copyTo(it) } }
                                            FileProvider.getUriForFile(context,"${context.packageName}.files",file)
                                        }
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type=if(current.remote!=null) android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(current.name.substringAfterLast('.').lowercase()) ?: "application/octet-stream" else if(current.video) "video/mp4" else "image/jpeg"
                                            putExtra(Intent.EXTRA_STREAM,uri); clipData=ClipData.newRawUri(current.name,uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent,"分享${if(current.video) "视频" else "照片"}"))
                                    } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled } catch(_: Exception) { shareError=true } finally { sharing=false }
                                } }
    }
    LaunchedEffect(Unit) {
        if(closing) {onClose();return@LaunchedEffect}
        if(!presented) {presented=true;progress.animateTo(1f, spring(.9f, 400f))}
    }
    LaunchedEffect(pager.currentPage) { zoomed = false; chrome = true; drag = 0f; more = false }
    LaunchedEffect(chrome, playback?.playing, pager.currentPage) {
        if(chrome && playback?.playing == true) { delay(4500); chrome = false }
    }
    Dialog(onDismissRequest = { if (info) info = false else close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ThemeSystemBars(media = true)
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.apply { setDimAmount(0f); setWindowAnimations(0) } }
        BackHandler { when { info -> info = false; more -> more = false; else -> close() } }
        BoxWithConstraints(Modifier.fillMaxSize().testTag("media-viewer").semantics { stateDescription = "${pager.currentPage + 1}/${media.size} ${current.name}" }) {
            val width = constraints.maxWidth.toFloat()
            val height = constraints.maxHeight.toFloat()
            val detailTopInset = WindowInsets.statusBars.getTop(androidx.compose.ui.platform.LocalDensity.current).toFloat()
            val landscapeVideo = videoMode && width > height
            val dismissal = (abs(drag) / height).coerceIn(0f,.6f)
            Box(Modifier.fillMaxSize().drawBehind { drawRect(MediaColors.background.copy(alpha=progress.value.coerceIn(0f,1f)*(1f-dismissal*1.4f))) })
            val detailDensity = androidx.compose.ui.platform.LocalDensity.current
            // Reserve room for measured information, rather than splitting every screen by a percentage.
            val detailHeaderTarget = minOf(width * 1.25f,
                (height - detailTopInset - detailBodyHeight.takeIf { it > 0 }.let { it ?: with(detailDensity) { 300.dp.roundToPx() } })
                    .coerceAtLeast(with(detailDensity) { 128.dp.toPx() })) + detailTopInset
            val detailHeader by animateFloatAsState(detailHeaderTarget, spring(1f, 450f), label = "detail-photo-space")
            Box(Modifier.fillMaxWidth().height(with(detailDensity) { (height + (detailHeader-height)*detailReveal.value).toDp() })
                .padding(top = with(detailDensity) { (detailTopInset * detailReveal.value).toDp() })
                .then(if (info || detailReveal.value > .001f) Modifier.clearAndSetSemantics {} else Modifier)
                .layerBackdrop(scene).graphicsLayer {
                    translationY = drag * progress.value.coerceIn(0f,1f) - detailScroll.value * detailReveal.value - detailHeader * detailEditingProgress + detailPull
                    alpha = 1f - detailEditingProgress
                    scaleX = 1f-dismissal*.35f*progress.value.coerceIn(0f,1f); scaleY = scaleX
                }) {
                HorizontalPager(pager, Modifier.fillMaxSize().testTag("media-pager").graphicsLayer { val p=progress.value.coerceIn(0f,1f)
                    // Warm the real photo layer during the final part of the transition.
                    // The video surface still takes over only when its transition ends.
                    alpha = if(videoMode) { if(p >= .999f && !closing) 1f else 0f }
                        else ((p-.85f)/.15f).coerceIn(0f,1f) },
                    userScrollEnabled = !info && !videoMode && !zoomed && !closing && drag == 0f, pageSpacing = 16.dp, key = { media[it].id }) { index ->
                    val media = media[index]
                    if(media.video || (motionPlaying && index==pager.currentPage)) {
                        Box(Modifier.fillMaxSize().testTag("viewer-video-surface").semantics {stateDescription=if(playback?.ready==true) "已显示视频画面" else "正在加载视频"}
                            .pointerInput(media.id) { detectTapGestures(onTap = { chrome = !chrome }) }
                            .pointerInput(media.id, playback) {
                                var origin=0L
                                var distance=0f
                                detectHorizontalDragGestures(
                                    onDragStart={
                                        val video=playback
                                        if(index==pager.currentPage && video!=null && video.duration>0) {
                                            origin=video.player.currentPosition;distance=0f
                                            video.player.pause();gestureSeek=origin;chrome=true
                                        }
                                    },
                                    onHorizontalDrag={change,delta ->
                                        change.consume()
                                        playback?.let { video -> if(gestureSeek!=null) {
                                            distance+=delta
                                            // Relative seeking: one screen spans at most 90 seconds.
                                            gestureSeek=(origin+distance/size.width*minOf(video.duration,90_000L)).toLong().coerceIn(0L,video.duration)
                                        } }
                                    },
                                    onDragEnd={
                                        playback?.let {video -> gestureSeek?.let {target ->
                                            video.player.seekTo(target);video.position=target
                                            video.resumeAfterSeek()
                                        } }
                                        gestureSeek=null
                                    },
                                    onDragCancel={
                                        if(gestureSeek!=null) playback?.resumeAfterSeek()
                                        gestureSeek=null
                                    }
                                )
                            }
                            .pointerInput(media.id) {
                                var distance = 0f
                                detectVerticalDragGestures(onDragStart = { distance = 0f }, onVerticalDrag = { change, delta ->
                                    change.consume(); distance += delta; drag = distance
                                }, onDragEnd = {
                                    if(distance > height*.15f) close() else {
                                        if(distance < -height*.1f) info = true
                                        scope.launch { animate(drag,0f,animationSpec=spring(.85f,450f)) { value,_ -> drag=value } }
                                    }
                                }, onDragCancel = { drag = 0f })
                            }) {
                            MediaArtwork(media,Modifier.fillMaxSize(),ContentScale.Fit,description=null,original=!media.video)
                            if(index == pager.currentPage && playback != null) {
                                val videoAlpha by animateFloatAsState(if(playback.ready) 1f else 0f,tween(180),label="video-first-frame")
                                // Fade the whole video plane, including its letterbox,
                                // so a differently shaped poster cannot leak around it.
                                VideoSurface(playback,Modifier.fillMaxSize().graphicsLayer {alpha=videoAlpha}.background(MediaColors.background))
                            }
                        }
                    } else PhotoGestures(media,index == pager.currentPage && !closing,
                        onLongPress=if(index==pager.currentPage && motionUrl!=null) {{motionPlaying=true;chrome=true}} else null,
                        onTap = { chrome = !chrome }, onZoomed = { if(index == pager.currentPage) { zoomed = it; if(it) chrome = false } },
                        onDrag = { drag = it }, onRelease = { distance ->
                            if(distance > height*.15f) close() else {
                                if(distance < -height*.1f) info = true
                                scope.launch { animate(drag,0f,animationSpec=spring(.85f,450f)) { value,_ -> drag=value } }
                            }
                        })
                }
                if(!mediaReady || closing) {
                    MediaTransitionArtwork(current,transitionSource,{progress.value},exiting=closing, sourceCornerRadius=request.sourceCornerRadius)
                }
            }
            AnimatedVisibility(chrome && !info && detailReveal.value < .01f && !closing && chromeReady && abs(drag) < 10f, enter=fadeIn(tween(180)), exit=fadeOut(tween(140))) {
                Box(Modifier.fillMaxSize()) {
                    if (!landscapeVideo) {
                    // Readable over bright media in landscape; remains visually
                    // absent over portrait letterboxing.
                    Box(Modifier.fillMaxWidth().height(144.dp).background(Brush.verticalGradient(
                        0f to MediaColors.scrim.copy(.62f), .7f to MediaColors.scrim.copy(.4f), 1f to Color.Transparent)))
                    }
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=16.dp,vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
                        if (landscapeVideo) {
                            Row(Modifier.mediaGlass(scene).padding(horizontal=4.dp), verticalAlignment=Alignment.CenterVertically) {
                                MediaAction("关闭视频详情",MediaSymbol.BACK,::close)
                                MediaAction(if(sharing) "正在准备分享" else "分享",MediaSymbol.SHARE,::share)
                                MediaAction(if(isFavorite) "取消收藏" else "收藏",MediaSymbol.HEART,{toggleFavorite()},isFavorite,if(isFavorite) viewerAccent else MediaColors.text,enabled=!remoteBusy,popOnFilled=true)
                            }
                        } else MediaGlassButton(if(current.video) "关闭视频详情" else "关闭照片", MediaSymbol.BACK, scene, ::close)
                        Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                            MediaViewerHeading(current.date,
                                photoTags(current.remote?.detail).joinToString(" | ") {it.name}.ifEmpty {current.name},
                                scene,landscapeVideo)
                        }
                        Row(Modifier.then(if(landscapeVideo) Modifier.mediaGlass(scene).padding(horizontal=4.dp) else Modifier),verticalAlignment=Alignment.CenterVertically) {
                            if(landscapeVideo) {
                                MediaAction("照片与视频信息",MediaSymbol.INFO,{info=true})
                                MediaAction("删除",MediaSymbol.TRASH,{delete=true},enabled=!remoteBusy)
                            }
                        Box {
                            if(landscapeVideo) MediaAction("更多操作",MediaSymbol.MORE,{more=true})
                            else MediaGlassButton("更多操作",MediaSymbol.MORE,scene,{ more=true })
                            GlassActionMenu(more, {more=false}, scene, buildList {
                                if(current.remote!=null) {
                                    add(GlassMenuAction(if(current.remote.detail?.optBoolean("archived")==true) "取消归档" else "归档",
                                        enabled=!remoteBusy && current.remote.detail!=null,
                                        onClick={remoteAction(AssetAction.ARCHIVE, current.remote.detail?.optBoolean("archived")!=true)}))
                                    add(GlassMenuAction(if(current.remote.server.privateMedia) "移出私密空间" else "移入私密空间",
                                        enabled=!remoteBusy && !sharing && current.remote.detail!=null, onClick={privateConfirm=true}))
                                }
                                if(playback!=null) listOf(.5f,1f,1.5f,2f).forEach { speed ->
                                    add(GlassMenuAction("${speed}× 播放速度", section="播放速度", icon=if(playback.speed==speed) Icons.Rounded.Check else null, onClick={playback.changeSpeed(speed)}))
                                }
                            }, media=true, controls={enabled ->
                                if(playback!=null) Column(Modifier.fillMaxWidth().padding(horizontal=14.dp, vertical=8.dp)) {
                                    Text("音量 ${(playback.volume*100).toInt()}%", color=MediaColors.text)
                                    val palette=LocalGlassPalette.current
                                    CompositionLocalProvider(LocalGlassPalette provides palette.copy(isDark=true, accent=MediaColors.text, track=MediaColors.text.copy(alpha=.25f))) {
                                        LiquidSlider({playback.volume}, playback::changeVolume, 0f..1f, .001f, scene,
                                            Modifier.heightIn(min=48.dp).testTag("viewer-volume").semantics {contentDescription="音量"}, enabled=enabled)
                                    }
                                }
                            })
                        }
                    }
                    }
                    if(motionUrl!=null) LiquidButton({motionPlaying=!motionPlaying;chrome=true},scene,
                        enabled=mediaReady && !zoomed && !closing,
                        surfaceColor=MediaColors.crystalTint, horizontalPadding=12.dp, minHeight=34.dp, small=true, darkOverride=true,
                        modifier=Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start=18.dp,top=62.dp)
                            .testTag("live-photo-toggle").semantics {
                                stateDescription=if(motionPlaying) "实况照片播放中" else "实况照片静态画面"
                            }) {
                        Text(if(motionPlaying) "LIVE · 停止" else "LIVE",color=if(motionPlaying) viewerAccent else MediaColors.text,fontSize=12.sp,fontWeight=FontWeight.SemiBold,letterSpacing=0.6.sp)
                    }
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        pagingStatus()
                        if(playback != null) MediaVideoControls(playback,scene,landscapeVideo,gestureSeek,viewerAccent)
                        if(!current.video || media.size > 1) MediaFilmstrip(media,pager.currentPage) { index -> scope.launch { pager.animateScrollToPage(index) } }
                        if(!landscapeVideo) Row(Modifier.fillMaxWidth().padding(horizontal=22.dp,vertical=10.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                            MediaGlassButton(if(sharing) "正在准备分享" else "分享",MediaSymbol.SHARE,scene,::share)
                            Row(Modifier.height(44.dp).mediaGlass(scene).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
                                MediaAction(if(isFavorite) "取消收藏" else "收藏",MediaSymbol.HEART,{toggleFavorite()},filled=isFavorite,tint=if(isFavorite) viewerAccent else MediaColors.text,enabled=!remoteBusy,popOnFilled=true)
                                Box(Modifier.width(0.5.dp).height(16.dp).background(Color.White.copy(alpha=0.18f)))
                                MediaAction("照片与视频信息",MediaSymbol.INFO,{info=true})
                            }
                            MediaGlassButton("删除",MediaSymbol.TRASH,scene,{delete=true},enabled=!remoteBusy)
                        }
                    }
                }
            }
            gestureSeek?.let { target ->
                Text("${mediaTime(target)} / ${mediaTime(playback?.duration ?: 0L)}",
                    style=androidx.compose.ui.text.TextStyle(color=MediaColors.text,fontSize=18.sp,fontWeight=FontWeight.SemiBold,fontFeatureSettings="tnum"),
                    modifier=Modifier.align(Alignment.Center).mediaGlass(scene,scrimAlpha=0.44f,blurOverrideDp=10f).padding(horizontal=20.dp,vertical=12.dp)
                        .testTag("video-seek-preview"))
            }
            if(playback?.buffering == true && !closing && gestureSeek==null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(30.dp),color=MediaColors.text,strokeWidth=2.dp)
            playback?.error?.let { message -> Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(message,color=MediaColors.text)
                Box(Modifier.width(160.dp)) {com.yunai.phototube.ui.GlassSettingsAction("重试",{playback.retry()},media=true)}
            } }
            if (info || detailReveal.value > .001f) {
                MediaDetailsPanel(current, metadata, height, detailReveal,
                    onClose = { info = false }, onChanged = onRemoteChanged, onBusyChanged = { detailBusy = it }, modifier = Modifier.layerBackdrop(detailsScene),
                    photoHeaderHeight = detailHeader, infoScroll = detailScroll, onBodyHeight = { if (detailBodyHeight == 0) detailBodyHeight = it },
                    onEditingChanged = { detailEditing = it }, pullOffset = detailPull, onPull = { detailPull = it })
                if (!detailEditing) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 10.dp).testTag("detail-actions"),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    MediaGlassButton(if(sharing) "正在准备分享" else "分享", MediaSymbol.SHARE, detailsScene, ::share, enabled = !detailBusy, surfaceColor = MediaColors.overlayTint)
                    Row(Modifier.height(44.dp).mediaGlass(detailsScene, surfaceColor = MediaColors.overlayTint).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        MediaAction(if(isFavorite) "取消收藏" else "收藏", MediaSymbol.HEART, ::toggleFavorite,
                            filled = isFavorite, tint = if(isFavorite) viewerAccent else MediaColors.text, enabled = !remoteBusy && !detailBusy, popOnFilled = true)
                        Box(Modifier.width(0.5.dp).height(16.dp).background(Color.White.copy(alpha = 0.18f)))
                        IconButton(enabled = !detailBusy, onClick = { info = false }, modifier = Modifier.size(44.dp).semantics {
                            contentDescription = "收起照片信息"; selected = true
                        }) { MediaIcon(MediaSymbol.INFO, viewerAccent, filled = true) }
                    }
                    MediaGlassButton("删除", MediaSymbol.TRASH, detailsScene, { delete = true }, enabled = !remoteBusy && !detailBusy, surfaceColor = MediaColors.overlayTint)
                }
            }
        }
        if(privateConfirm) GlassConfirmation(scene,
            title=if(current.remote?.server?.privateMedia==true) "移出私密空间？" else "移入私密空间？",
            message=if(current.remote?.server?.privateMedia==true) "将恢复为普通可见。" else "移入后需验证密码查看。",
            confirmLabel="确认", media=true,
            onConfirm={privateConfirm=false;if(current.remote?.server?.privateMedia==true) remoteAction(AssetAction.PRIVATE,false) else privateAuthorization=true},
            onDismiss={privateConfirm=false})
        if(privateAuthorization) current.remote?.let {source -> com.yunai.phototube.ui.remote.PrivateMutationGate(source.server,onClose={privateAuthorization=false},onAuthorized={remoteAction(AssetAction.PRIVATE,true,it)})}
        if(delete) GlassConfirmation(scene, title="删除${if(current.video) "视频" else "照片"}？",
            message=if(current.remote!=null) "移入回收站后可恢复，不删原文件。" else "将从当前列表移除。",
            confirmLabel="删除", destructive=true, media=true,
            onConfirm={delete=false;if(current.remote!=null) remoteAction(AssetAction.TRASH) else {onDelete(current);close()}},
            onDismiss={delete=false})
        actionError?.let {message -> GlassConfirmation(scene, title="操作未完成", message=message, confirmLabel="好", cancelLabel=null, media=true,
            onConfirm={actionError=null}, onDismiss={actionError=null})}
        if(shareError) GlassConfirmation(scene, title="分享失败", message="请稍后再试。", confirmLabel="好", cancelLabel=null, media=true,
            onConfirm={shareError=false}, onDismiss={shareError=false})
    }
}

internal fun mediaStateLabel(state: String): String = when (state) {
    "BROWSABLE" -> "可查看"; "PROCESSING" -> "处理中"; "OFFLINE" -> "文件离线"
    "TRASHED" -> "已移入回收站"; "FAILED" -> "处理失败"; else -> "状态未知"
}
internal fun mediaSizeLabel(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1048576 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1073741824 -> "%.1f MB".format(bytes / 1048576.0)
    else -> "%.1f GB".format(bytes / 1073741824.0)
}
