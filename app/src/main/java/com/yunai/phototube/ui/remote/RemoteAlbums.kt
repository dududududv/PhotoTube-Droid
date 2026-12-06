package com.yunai.phototube.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.R
import com.yunai.phototube.data.AlbumOrder
import com.yunai.phototube.data.AlbumPagingSource
import com.yunai.phototube.data.AlbumRepository
import com.yunai.phototube.data.PhotoTubeServer
import com.yunai.phototube.data.RemoteAlbum
import com.yunai.phototube.data.originalOnlyFormat
import com.yunai.phototube.glass.glassClickable
import com.yunai.phototube.ui.GlassActionMenu
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.ui.LocalBrowseChrome
import com.yunai.phototube.ui.SettingsChevron
import com.yunai.phototube.ui.icons.PhotoAlbum
import com.yunai.phototube.ui.media.mediaBounds
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.cardBorderBrush
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun RemoteAlbums(
    server: PhotoTubeServer?,
    ready: Boolean,
    topInset: Dp,
    modifier: Modifier = Modifier,
    query: String = "",
    searchActive: Boolean = false,
    onLibraryChanged: () -> Unit = {},
    revision: Int = 0,
    createRequested: Boolean = false,
    onCreateConsumed: () -> Unit = {},
    onLibraryTool: (LibraryTool) -> Unit = {},
    onConnect: () -> Unit,
) {
    if (server == null || !ready) {
        GlassEmptyState("未连接服务器", modifier.fillMaxSize().padding(top = topInset + 64.dp), Icons.Rounded.PhotoAlbum, actionLabel = "连接服务器", onAction = onConnect)
        return
    }
    val repository = remember(server) { AlbumRepository(server) }
    val keyword = query.trim()
    var appliedQuery by remember { mutableStateOf("") }
    LaunchedEffect(keyword) {
        if (keyword.isNotEmpty()) delay(280)
        appliedQuery = keyword
    }
    val searchFlow = remember(repository, appliedQuery) {
        val selectedQuery = appliedQuery
        Pager(PagingConfig(100, initialLoadSize = 100, prefetchDistance = 12, maxSize = 500, enablePlaceholders = false)) {
            AlbumPagingSource { cursor ->
                val page = repository.list(cursor)
                page.copy(items = page.items.filter { it.name.contains(selectedQuery, ignoreCase = true) })
            }
        }.flow
    }
    var albumOrder by rememberSaveable { mutableStateOf(AlbumOrder.DEFAULT) }
    val browsingFlow = remember(repository, albumOrder) {
        Pager(PagingConfig(100, initialLoadSize = 100, prefetchDistance = 12, enablePlaceholders = false)) {
            AlbumPagingSource { cursor -> repository.listOrdered(cursor, albumOrder) }
        }.flow
    }
    val browsingAlbums = browsingFlow.collectAsLazyPagingItems()
    val searching = searchActive && keyword != appliedQuery
    val albums = if (searchActive) searchFlow.collectAsLazyPagingItems() else browsingAlbums
    LaunchedEffect(revision) { if (revision > 0) { browsingAlbums.refresh(); if (searchActive) albums.refresh() } }

    val browsingState = rememberLazyGridState()
    val searchState = rememberLazyGridState()
    val gridState = if (searchActive) searchState else browsingState
    val chrome = LocalBrowseChrome.current
    LaunchedEffect(chrome?.scrollToTopTick) {
        if ((chrome?.scrollToTopTick ?: 0) > 0 && !searchActive) browsingState.animateScrollToItem(0)
    }
    LaunchedEffect(appliedQuery, searchActive) { if (searchActive) searchState.scrollToItem(0) }
    LaunchedEffect(albumOrder) { browsingState.scrollToItem(0) }

    var creating by rememberSaveable(server) { mutableStateOf(false) }
    LaunchedEffect(createRequested) { if (createRequested) { creating = true; onCreateConsumed() } }
    var selected by rememberConfigurationState(server) { mutableStateOf<RemoteAlbum?>(null) }
    val coverBounds = remember(appliedQuery) { mutableMapOf<String, Rect>() }
    var selectedBounds by remember { mutableStateOf<Rect?>(null) }
    val coverPainters = remember { mutableMapOf<Pair<String, String?>, Painter>() }
    var selectedCoverPainter by remember { mutableStateOf<Painter?>(null) }
    val scene = rememberLayerBackdrop()
    var sortOpen by remember { mutableStateOf(false) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize().layerBackdrop(scene).testTag("remote-albums"),
        state = gridState,
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = topInset, bottom = 128.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(end = 98.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("相册", fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp, color = AppTheme.colors.text, maxLines = 1)
                }
                if (!searchActive) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (albums.loadState.refresh is LoadState.NotLoading) {
                            Text(
                                if (albums.loadState.append.endOfPaginationReached) "${albums.itemCount} 个相册" else "已加载 ${albums.itemCount} 个",
                                fontSize = 13.sp, color = AppTheme.colors.tertiary, style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Box {
                            Row(
                                Modifier.clip(CircleShape).background(AppTheme.colors.subtle)
                                    .glassClickable(role = Role.Button, pressedScale = 0.94f) { sortOpen = true }
                                    .semantics { contentDescription = "相册排序" }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_album_arrow_down_wide_narrow), null, Modifier.size(14.dp), tint = AppTheme.colors.secondary)
                                Text(albumOrder.label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = AppTheme.colors.secondary)
                            }
                            GlassActionMenu(sortOpen, { sortOpen = false }, scene, AlbumOrder.entries.map { order ->
                                GlassMenuAction(order.label, icon = if (albumOrder == order) Icons.Rounded.Check else null) { albumOrder = order }
                            })
                        }
                    }
                }
            }
        }
        if (searching) item(span = { GridItemSpan(maxLineSpan) }) { AlbumLoading() }
        items(if (searching) 0 else albums.itemCount, key = albums.itemKey { it.id }) { index ->
            albums[index]?.let { album ->
                AlbumShelfCover(album, server, Modifier.fillMaxWidth(), coverBounds, coverPainters) {
                    selectedBounds = coverBounds[album.id]
                    selectedCoverPainter = coverPainters[album.id to album.cover?.id]
                    selected = album
                }
            }
        }
        item(key = "status", span = { GridItemSpan(maxLineSpan) }) {
            AlbumPageStatus(albums, searching, searchActive && appliedQuery.isNotEmpty())
        }
        if (!searchActive) item(key = "utilities", span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).testTag("album-utilities"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("资料库", fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp, color = AppTheme.colors.text, modifier = Modifier.padding(bottom = 2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AlbumUtilityTile("收藏", R.drawable.ic_album_heart, Modifier.weight(1f)) { onLibraryTool(LibraryTool.FAVORITES) }
                    AlbumUtilityTile("人物", R.drawable.ic_album_contact_round, Modifier.weight(1f)) { onLibraryTool(LibraryTool.PEOPLE) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AlbumUtilityTile("标签", R.drawable.ic_album_tag, Modifier.weight(1f)) { onLibraryTool(LibraryTool.TAGS) }
                    AlbumUtilityTile("任务中心", R.drawable.ic_album_list_checks, Modifier.weight(1f)) { onLibraryTool(LibraryTool.TASKS) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AlbumUtilityTile("私密空间", R.drawable.ic_album_lock_keyhole, Modifier.weight(1f)) { onLibraryTool(LibraryTool.PRIVATE) }
                    AlbumUtilityTile("回收站", R.drawable.ic_album_trash_2, Modifier.weight(1f)) { onLibraryTool(LibraryTool.TRASH) }
                }
            }
        }
    }

    if (creating) CreateRemoteAlbum(repository, onClose = { creating = false; albums.refresh() }, onCreated = {
        creating = false; albums.refresh(); if (searchActive) browsingAlbums.refresh()
        selectedBounds = null; selectedCoverPainter = null; selected = it
    })
    selected?.let { album ->
        key(album.id) {
            RemoteAlbumDetail(
                repository = repository, initial = album, sourceBounds = selectedBounds,
                onChanged = { albums.refresh(); if (searchActive) browsingAlbums.refresh() },
                onLibraryChanged = onLibraryChanged,
                onClose = { selected = null; selectedCoverPainter = null },
                resolveSource = { coverBounds[album.id] }, sourceCoverPainter = selectedCoverPainter,
            )
        }
    }
}

@Composable
private fun AlbumShelfCover(
    album: RemoteAlbum, server: PhotoTubeServer, modifier: Modifier,
    bounds: MutableMap<String, Rect>, painters: MutableMap<Pair<String, String?>, Painter>, onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    val coverKey = album.id to album.cover?.id
    val shape = RoundedCornerShape(18.dp)
    DisposableEffect(coverKey) { onDispose { painters.remove(coverKey) } }
    Column(
        modifier.testTag("album-${album.id}")
            .glassClickable(role = Role.Button, pressedScale = 0.968f, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "${album.name}，${album.count} 项" },
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).mediaBounds(album.id, bounds)
                .clip(shape).background(colors.subtle)
                .border(0.5.dp, if (dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.06f), shape),
        ) {
            Box(Modifier.fillMaxSize().testTag("remote-album-cover-${album.id}")) {
                val url = album.cover?.let(server::thumbnail)
                if (url != null) {
                    AsyncImage(
                        url, null, imageLoader = server.imageLoader, contentScale = ContentScale.Crop,
                        alignment = BiasAlignment(album.focusX * 2 - 1, album.focusY * 2 - 1),
                        modifier = Modifier.fillMaxSize(), onSuccess = { painters[coverKey] = it.painter },
                    )
                } else AlbumCoverPlaceholder(album, Modifier.fillMaxSize())
            }
        }
        Text(album.name, color = colors.text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(album.countLabel, color = colors.tertiary, fontSize = 12.5.sp, lineHeight = 16.sp,
            style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.padding(start = 2.dp, top = 1.dp))
    }
}

@Composable
private fun AlbumUtilityTile(label: String, icon: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .clip(shape)
            .background(colors.group)
            .border(0.5.dp, colors.cardBorderBrush(), shape)
            .glassClickable(role = Role.Button, pressedScale = 0.97f, onClick = onClick)
            .heightIn(min = 50.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("album-utility-$label"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(19.dp), tint = colors.text.copy(alpha = if (dark) 0.76f else 0.72f))
        Text(label, color = colors.text, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        SettingsChevron()
    }
}

@Composable
private fun AlbumPageStatus(albums: LazyPagingItems<RemoteAlbum>, searching: Boolean, hasQuery: Boolean) {
    when {
        searching -> Unit
        albums.loadState.refresh is LoadState.Error -> AlbumFailure((albums.loadState.refresh as LoadState.Error).error, albums::retry)
        albums.loadState.append is LoadState.Error -> AlbumFailure((albums.loadState.append as LoadState.Error).error, albums::retry)
        albums.loadState.refresh is LoadState.Loading || albums.loadState.append is LoadState.Loading -> AlbumLoading()
        albums.itemCount == 0 && albums.loadState.append.endOfPaginationReached ->
            GlassEmptyState(if (hasQuery) "没有匹配的相册" else "暂无相册", icon = Icons.Rounded.PhotoAlbum)
    }
}

@Composable
internal fun AlbumCoverPlaceholder(album: RemoteAlbum, modifier: Modifier = Modifier, sourceWidth: Float? = null, progress: () -> Float = { 1f }) {
    BoxWithConstraints(modifier.background(AppTheme.colors.subtle), contentAlignment = Alignment.Center) {
        val startScale = sourceWidth?.div(constraints.maxWidth.toFloat())?.coerceIn(0.01f, 1f) ?: 1f
        val text = when {
            album.cover?.originalOnlyFormat != null -> album.cover.originalOnlyFormat!!.uppercase(Locale.ROOT)
            album.cover != null -> "处理中"
            album.count == 0L -> "空相册"
            else -> "无封面"
        }
        Text(text, color = AppTheme.colors.tertiary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.graphicsLayer {
            val scale = startScale + (1f - startScale) * progress().coerceIn(0f, 1f)
            scaleX = 1f / scale; scaleY = scaleX
        })
    }
}

internal fun albumKindLabel(kind: String) = when (kind) { "PATH_SYNC" -> "文件夹"; "SMART" -> "智能"; else -> "普通" }
@Composable internal fun AlbumLoading() { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), color = AppTheme.colors.accent, strokeWidth = 2.2.dp) } }
@Composable internal fun AlbumFailure(error: Throwable, retry: () -> Unit) { GlassErrorBanner(error.message ?: "加载失败", onRetry = retry) }
