package com.yunai.phototube.ui.remote

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.data.AlbumRepository
import com.yunai.phototube.data.RemoteAlbum
import com.yunai.phototube.data.RemoteAsset
import com.yunai.phototube.data.ServerError
import com.yunai.phototube.data.WallEntry
import com.yunai.phototube.data.nullString
import com.yunai.phototube.glass.GlassSprings
import com.yunai.phototube.glass.LiquidButton
import com.yunai.phototube.glass.LocalReduceMotion
import com.yunai.phototube.ui.GlassActionMenu
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.ui.GlassSettingsAction
import com.yunai.phototube.ui.icons.LibraryFolder
import com.yunai.phototube.ui.icons.Photo
import com.yunai.phototube.ui.media.BindPagedViewer
import com.yunai.phototube.ui.media.MediaIcon
import com.yunai.phototube.ui.media.MediaSymbol
import com.yunai.phototube.ui.media.PagedMediaViewer
import com.yunai.phototube.ui.media.PagedViewerSession
import com.yunai.phototube.ui.media.mediaBounds
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.ThemeSystemBars
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RemoteAlbumDetail(
    repository: AlbumRepository,
    initial: RemoteAlbum,
    sourceBounds: Rect?,
    onChanged: () -> Unit,
    onLibraryChanged: () -> Unit,
    onClose: () -> Unit,
    resolveSource: (() -> Rect?)? = null,
    sourceCoverPainter: Painter? = null,
) {
    val detailState = rememberConfigurationState(repository.server to initial.id) { AlbumDetailState(repository, initial) }
    var album by detailState.album
    var generation by detailState.generation
    var busy by detailState.busy
    var columns by rememberSaveable { mutableIntStateOf(3) }
    var menu by remember { mutableStateOf(false) }
    var sorting by rememberSaveable(initial.id) { mutableStateOf(false) }
    var route by rememberSaveable(initial.id) { mutableStateOf<String?>(null) }
    var editing by rememberSaveable(initial.id) { mutableStateOf(false) }
    var renameSaved by rememberSaveable(initial.id) { mutableStateOf(false) }
    var name by rememberSaveable(initial.id) { mutableStateOf(initial.name) }
    var removalAnchor by rememberSaveable(initial.id) { mutableStateOf<String?>(null) }
    var firstVisibleAssetId by remember { mutableStateOf<String?>(null) }
    var actions by remember { mutableStateOf<RemoteAsset?>(null) }
    var cover by rememberConfigurationState(repository.server to initial.id) { mutableStateOf<RemoteAsset?>(null) }
    var cleanupExclusive by rememberSaveable(initial.id) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var viewer by rememberConfigurationState(repository.server to initial.id) { mutableStateOf<PagedViewerSession?>(null) }
    val scope = rememberCoroutineScope()
    val reduce = LocalReduceMotion.current

    var presented by rememberSaveable { mutableStateOf(false) }
    val transition = remember { Animatable(if (presented || reduce) 1f else 0f) }
    var closing by rememberSaveable { mutableStateOf(false) }
    val latestOnClose by rememberUpdatedState(onClose)
    val latestSourceResolver by rememberUpdatedState(resolveSource)
    var transitionSource by remember { mutableStateOf(sourceBounds) }
    var fadingFrom by remember { mutableStateOf<Float?>(null) }

    fun close() {
        if (closing) return
        val dest = (latestSourceResolver?.invoke() ?: sourceBounds.takeIf { latestSourceResolver == null })?.takeIf { it.width > 0f && it.height > 0f }
        if (dest != null) transitionSource = dest else fadingFrom = transition.value
        closing = true
    }

    val members = detailState.members.collectAsLazyPagingItems()
    BindPagedViewer(viewer, members) { it }
    val bounds = remember { mutableMapOf<String, Rect>() }

    fun update(body: JSONObject, onSaved: () -> Unit = {}) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try { album = repository.update(album.id, body); generation++; onChanged(); onSaved() }
            catch (c: CancellationException) { throw c }
            catch (e: Exception) { error = e }
            finally { busy = false }
        }
    }

    fun removeMember(asset: RemoteAsset) {
        if (busy || album.kind != "NORMAL") return
        busy = true; error = null
        scope.launch {
            try {
                val failed = repository.changeMembers(album.id, setOf(asset.id), remove = true).getJSONArray("failed")
                if (failed.length() > 0) error = ServerError("MEMBER_REMOVE_FAILED", failed.getJSONObject(0).getString("message"))
                generation++; onChanged()
            } catch (c: CancellationException) { throw c }
            catch (e: Exception) { error = e }
            finally { busy = false }
        }
    }

    Dialog(onDismissRequest = ::close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ThemeSystemBars()
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.apply { setDimAmount(0f); setWindowAnimations(0) } }
        LaunchedEffect(closing) {
            if (closing) {
                if (!reduce) transition.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
                latestOnClose()
            } else if (!presented) {
                if (!reduce) { awaitAlbumFirstFrame(view); withFrameNanos { }; transition.animateTo(1f, GlassSprings.criticalScale()) }
                presented = true
            }
        }
        val colors = AppTheme.colors
        val dark = LocalDarkTheme.current
        val glassTint = if (dark) Color(0xFF14161D).copy(alpha = 0.34f) else Color(0xFFF6F7FA).copy(alpha = 0.64f)
        val scene = rememberLayerBackdrop()
        val headerPad = (PhotoWallMetrics.headerInset - PhotoWallMetrics.horizontalInset).coerceAtLeast(0.dp)

        Box(
            Modifier.fillMaxSize().testTag("album-detail").graphicsLayer {
                val p = (fadingFrom ?: transition.value).coerceIn(0f, 1f)
                val fadeAlpha = fadingFrom?.let { s -> (transition.value / s.coerceAtLeast(0.001f)).coerceIn(0f, 1f) }
                val src = transitionSource
                if (src == null) { alpha = fadeAlpha ?: p; return@graphicsLayer }
                alpha = fadeAlpha ?: 1f
                val startScale = (src.width / size.width).coerceIn(0.01f, 1f)
                val scale = startScale + (1f - startScale) * p
                transformOrigin = TransformOrigin(0f, 0f); scaleX = scale; scaleY = scale
                translationX = src.left * (1f - p); translationY = src.top * (1f - p)
                val visH = (src.height + (size.height - src.height) * p) / scale
                val r = 18.dp.toPx() * (1f - p) / scale
                shape = GenericShape { ls, _ -> addRoundRect(RoundRect(0f, 0f, ls.width, visH, CornerRadius(r))) }
                clip = true
            }.background(colors.background),
        ) {
            val coverMod = Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer { alpha = (1f - transition.value / 0.6f).coerceIn(0f, 1f) }
            val coverUrl = album.cover?.let(repository.server::thumbnail)
            if (coverUrl != null) {
                val focus = BiasAlignment(album.focusX * 2 - 1, album.focusY * 2 - 1)
                if (sourceCoverPainter != null && album.cover?.id == initial.cover?.id) {
                    Image(sourceCoverPainter, null, contentScale = ContentScale.Crop, alignment = focus, modifier = coverMod)
                } else AsyncImage(coverUrl, null, imageLoader = repository.server.imageLoader, contentScale = ContentScale.Crop, alignment = focus, modifier = coverMod)
            } else AlbumCoverPlaceholder(album, coverMod, transitionSource?.width) { fadingFrom ?: transition.value }

            BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = ((transition.value - 0.12f) / 0.6f).coerceIn(0f, 1f) }) {
                val listState = rememberLazyListState()
                val snapshot = members.itemSnapshotList
                val rowW = (maxWidth - PhotoWallMetrics.horizontalInset * 2).value.coerceAtLeast(1f)
                val rows = remember(snapshot, rowW, columns) {
                    photoWallRows(snapshot.items.map { WallEntry.Asset(it) }, rowW, rowW / columns, PhotoWallMetrics.gap.value).filterIsInstance<PhotoWallRow.Photos>()
                }
                val rowMap = remember(rows) { rows.associateBy { it.key } }
                LaunchedEffect(rowMap, viewer, listState) {
                    if (viewer != null) return@LaunchedEffect
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.key } }.collect { keys ->
                        firstVisibleAssetId = keys.firstNotNullOfOrNull { rowMap[it]?.photos?.firstOrNull()?.asset?.id }
                        keys.forEach { k -> rowMap[k]?.photos?.forEach { p -> if (members.itemSnapshotList.items.getOrNull(p.index)?.id == p.asset.id) members[p.index] } }
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().layerBackdrop(scene).background(colors.background).testTag("album-grid"),
                    contentPadding = PaddingValues(start = PhotoWallMetrics.horizontalInset, end = PhotoWallMetrics.horizontalInset, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap),
                ) {
                    item(key = "album-title") {
                        Column(Modifier.statusBarsPadding().padding(top = 64.dp, bottom = 12.dp, start = headerPad, end = headerPad)) {
                            Text(album.name, color = colors.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
                            Text("${album.countLabel} · ${albumKindLabel(album.kind)}", color = colors.tertiary, fontSize = 13.sp, style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.padding(top = 2.dp))
                            error?.takeIf { !editing }?.let { GlassErrorBanner(it.message ?: "操作失败", Modifier.padding(top = 8.dp)) }
                            if (busy) GlassInlineProgress(Modifier.padding(top = 8.dp))
                        }
                    }
                    items(rows.size, key = { rows[it].key }) { idx ->
                        val row = rows[idx]
                        Row(Modifier.fillMaxWidth().height(row.height.dp), horizontalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap)) {
                            row.photos.forEach { photo ->
                                val asset = photo.asset
                                Box(
                                    Modifier.width((row.height * photo.ratio).dp).fillMaxHeight().mediaBounds(asset.id, bounds)
                                        .combinedClickable(onLongClick = { actions = asset }, onClick = { viewer = PagedViewerSession.create(members, { it }, repository.server, asset, bounds) })
                                        .testTag("album-media-${asset.id}"),
                                ) {
                                    AssetThumbnail(asset, repository.server, Modifier.fillMaxSize())
                                    GlassActionMenu(actions?.id == asset.id, { actions = null }, scene, buildList {
                                        add(GlassMenuAction("设为相册封面", enabled = !busy, icon = Icons.Rounded.Edit) { cover = asset })
                                        if (album.kind == "NORMAL") add(GlassMenuAction("移出相册", enabled = !busy, destructive = true, icon = Icons.Rounded.Clear) { removeMember(asset) })
                                    }, controls = {
                                        Text(asset.fileName, color = colors.tertiary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                    })
                                }
                            }
                        }
                    }
                    if (members.loadState.refresh is LoadState.Loading || members.loadState.append is LoadState.Loading) item { AlbumLoading() }
                    val fail = (members.loadState.refresh as? LoadState.Error) ?: (members.loadState.append as? LoadState.Error)
                    if (fail != null) item { Box(Modifier.padding(horizontal = headerPad)) { AlbumFailure(fail.error, members::retry) } }
                    if (members.loadState.refresh is LoadState.NotLoading && members.itemCount == 0) item { GlassEmptyState("暂无内容", icon = Icons.Rounded.Photo) }
                }
            }

            Box(
                Modifier.fillMaxWidth().graphicsLayer { alpha = ((transition.value - 0.25f) / 0.55f).coerceIn(0f, 1f) }
                    .background(Brush.verticalGradient(0f to colors.background.copy(alpha = 0.90f), 0.68f to colors.background.copy(alpha = 0.55f), 1f to Color.Transparent))
                    .statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LiquidButton(::close, scene, Modifier.size(42.dp).semantics { contentDescription = "返回相册列表" }, shape = CircleShape, horizontalPadding = 0.dp, minHeight = 42.dp, small = true, surfaceColor = glassTint) {
                        MediaIcon(MediaSymbol.BACK, colors.text)
                    }
                    Spacer(Modifier.weight(1f))
                    if (album.kind == "NORMAL") {
                        Box(Modifier.width(68.dp)) { GlassSettingsAction("添加", { route = "add" }, enabled = !busy, sourceBackdrop = scene) }
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.width(68.dp)) { GlassSettingsAction("选择", { removalAnchor = firstVisibleAssetId; route = "remove" }, enabled = !busy, sourceBackdrop = scene) }
                        Spacer(Modifier.width(8.dp))
                    }
                    Box {
                        LiquidButton({ menu = true }, scene, Modifier.size(42.dp).semantics { contentDescription = "相册选项" }, shape = CircleShape, horizontalPadding = 0.dp, minHeight = 42.dp, small = true, surfaceColor = glassTint) {
                            MediaIcon(MediaSymbol.MORE, colors.text)
                        }
                        GlassActionMenu(menu, { menu = false }, scene, buildList {
                            if (album.kind != "SMART") add(GlassMenuAction("排序 · " + if (album.sortMode == "TAKEN_AT_DESC") "最新" else "最早", section = "显示", icon = Icons.AutoMirrored.Rounded.List, enabled = !busy) { sorting = true })
                            add(GlassMenuAction(if (columns == 3) "放大缩略图" else "缩小缩略图", section = "显示", icon = Icons.Rounded.Search) { columns = if (columns == 3) 2 else 3 })
                            add(GlassMenuAction("重命名", section = "相册", icon = Icons.Rounded.Edit, enabled = !busy) { name = album.name; renameSaved = false; error = null; editing = true })
                            if (album.kind == "PATH_SYNC") add(GlassMenuAction("管理文件夹", section = "相册", icon = Icons.Rounded.LibraryFolder) { route = "paths" })
                            if (album.kind == "SMART") add(GlassMenuAction("智能规则", section = "相册", icon = Icons.Rounded.Settings) { route = "rules" })
                            add(GlassMenuAction("清除封面", section = "相册", icon = Icons.Rounded.Refresh, enabled = album.raw.nullString("coverAssetId") != null && !busy) { update(JSONObject().put("coverAssetId", JSONObject.NULL)) })
                            add(GlassMenuAction("整理与 AI", section = "管理", icon = Icons.Rounded.Settings) { route = "organize" })
                            add(GlassMenuAction("删除相册", section = "危险", icon = Icons.Rounded.Delete, enabled = !busy, destructive = true) { cleanupExclusive = false; confirmDelete = true })
                        })
                        GlassActionMenu(sorting, { sorting = false }, scene, listOf(
                            GlassMenuAction("最新在前", icon = if (album.sortMode == "TAKEN_AT_DESC") Icons.Rounded.Check else null) { update(JSONObject().put("sortMode", "TAKEN_AT_DESC")) },
                            GlassMenuAction("最早在前", icon = if (album.sortMode == "TAKEN_AT_ASC") Icons.Rounded.Check else null) { update(JSONObject().put("sortMode", "TAKEN_AT_ASC")) },
                        ))
                    }
                }
            }
        }

        RemoteAlbumDetailOverlays(
            repository, album, route, { route = it }, members, removalAnchor, columns,
            cover, { cover = it }, editing, renameSaved, name, { name = it }, busy, error,
            cleanupExclusive, { cleanupExclusive = it }, confirmDelete, { confirmDelete = it }, scene,
            onAlbumUpdated = { album = it; generation++; onChanged() },
            onRefresh = { generation++; onChanged() },
            onLibraryChanged = { generation++; onChanged(); onLibraryChanged() },
            onDismissRename = { editing = false; renameSaved = false },
            onSaveRename = { update(JSONObject().put("name", name.trim())) { renameSaved = true } },
            onConfirmDelete = {
                confirmDelete = false; busy = true
                scope.launch {
                    try { repository.delete(album.id, cleanupExclusive && album.kind != "SMART"); onChanged(); close() }
                    catch (c: CancellationException) { throw c }
                    catch (e: Exception) { error = e }
                    finally { busy = false }
                }
            },
        )
        viewer?.let { req -> PagedMediaViewer(req, onClose = { viewer = null }, onRemoteChanged = { generation++; onChanged(); onLibraryChanged() }) }
    }
}
