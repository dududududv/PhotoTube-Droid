package com.yunai.phototube.ui.remote

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.yunai.phototube.data.ConnectionStage
import com.yunai.phototube.data.PhotoTubeServer
import com.yunai.phototube.data.PhotoWallViewModel
import com.yunai.phototube.data.RemoteAsset
import com.yunai.phototube.data.ServerError
import com.yunai.phototube.data.WallEntry
import com.yunai.phototube.data.WallFilters
import com.yunai.phototube.data.originalOnlyFormat
import com.yunai.phototube.glass.GlassShimmerBox
import com.yunai.phototube.glass.LocalPageBackdrop
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassSettingsAction
import com.yunai.phototube.ui.icons.Photo
import com.yunai.phototube.ui.media.BindPagedViewer
import com.yunai.phototube.ui.media.PagedViewerSession
import com.yunai.phototube.ui.media.mediaBounds
import com.yunai.phototube.ui.media.mediaTransitionSource
import com.yunai.phototube.ui.theme.AppTheme
import java.io.IOException
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RemotePhotoWall(
    vm: PhotoWallViewModel,
    topInset: Dp,
    modifier: Modifier = Modifier,
    searchMessage: String? = null,
    showSearchMessage: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    onSelect: (() -> Unit)? = null,
    onSelectAsset: ((String, String, Int) -> Unit)? = null,
    viewerSession: PagedViewerSession? = null,
    selectionActionVisible: Boolean = true,
    onOpen: ((PagedViewerSession) -> Unit)? = null,
) {
    val colors = AppTheme.colors
    val bounds = remember { mutableMapOf<String, Rect>() }
    if (vm.stage != ConnectionStage.READY) {
        ConnectionScreen(vm, modifier)
        return
    }
    if (searchMessage != null) {
        Box(modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = topInset + 72.dp), contentAlignment = Alignment.TopCenter) {
            if (showSearchMessage) Text(searchMessage, color = colors.secondary, fontSize = 15.sp)
        }
        return
    }
    val flow = vm.pageFlow
    if (flow == null) {
        Box(modifier.fillMaxSize().padding(top = topInset + 80.dp, start = 20.dp, end = 20.dp), contentAlignment = Alignment.TopCenter) {
            if (vm.busy) CircularProgressIndicator(Modifier.size(26.dp), color = colors.accent, strokeWidth = 2.5.dp)
            else Failure(vm.error, vm::refresh)
        }
        return
    }
    val items = flow.collectAsLazyPagingItems()
    val api = vm.server ?: return
    val viewerActive = viewerSession != null
    BindPagedViewer(viewerSession, items) { (it as? WallEntry.Asset)?.value }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val snapshot = items.itemSnapshotList
        val width = (maxWidth - PhotoWallMetrics.horizontalInset * 2).value.coerceAtLeast(1f)
        val rows = remember(snapshot, width) { photoWallRows(snapshot.items, width) }
        val rowsByKey = remember(rows) { rows.associateBy { it.key } }
        LaunchedEffect(items, rowsByKey, listState, viewerActive) {
            if (viewerActive) return@LaunchedEffect
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.key } }.collect { keys ->
                keys.forEach { key ->
                    (rowsByKey[key] as? PhotoWallRow.Photos)?.photos?.forEach { photo ->
                        val current = items.itemSnapshotList.items.getOrNull(photo.index) as? WallEntry.Asset
                        if (current?.value?.id == photo.asset.id) items[photo.index]
                    }
                }
            }
        }
        val headerPad = (PhotoWallMetrics.headerInset - PhotoWallMetrics.horizontalInset).coerceAtLeast(0.dp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("remote-photo-wall"),
            contentPadding = PaddingValues(start = PhotoWallMetrics.horizontalInset, end = PhotoWallMetrics.horizontalInset, top = topInset, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap),
        ) {
            item(key = "title") {
                Column(Modifier.padding(horizontal = headerPad).padding(bottom = 8.dp)) {
                    PhotoWallHeading(actionVisible = selectionActionVisible, onSelect = onSelect)
                    val total = vm.groups.sumOf { it.count }
                    PhotoWallSummary("$total 项" + if (vm.filters.active) " · ${vm.filters.label}" else "")
                    if (vm.busy) GlassInlineProgress(Modifier.padding(top = 6.dp))
                    vm.error?.let { Failure(it, vm::refresh, Modifier.padding(top = 8.dp)) }
                }
            }
            if (items.loadState.refresh is LoadState.Loading) item { WallLoading() }
            if (items.loadState.refresh is LoadState.Error) item {
                Failure((items.loadState.refresh as LoadState.Error).error, items::retry, Modifier.padding(horizontal = headerPad))
            }
            if (items.loadState.refresh is LoadState.NotLoading && items.itemCount == 0) item {
                val filtered = vm.filters.active || vm.filters.keyword.isNotEmpty()
                GlassEmptyState(
                    title = if (filtered) "没有匹配内容" else "暂无照片",
                    icon = if (filtered) Icons.Outlined.Search else Icons.Rounded.Photo,
                    actionLabel = if (vm.filters.active) "清除筛选" else null,
                    onAction = if (vm.filters.active) ({ vm.updateFilters(WallFilters(keyword = vm.filters.keyword)) }) else null,
                )
            }
            items(rows.size, key = { rows[it].key }) { rowIndex ->
                when (val row = rows[rowIndex]) {
                    is PhotoWallRow.Month -> MonthSectionHeader(row.entry.key, row.entry.count, Modifier.padding(horizontal = headerPad))
                    is PhotoWallRow.Photos -> Row(Modifier.fillMaxWidth().height(row.height.dp), horizontalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap)) {
                        row.photos.forEach { photo ->
                            val asset = photo.asset
                            AssetThumbnail(
                                asset, api,
                                Modifier.width((row.height * photo.ratio).dp).fillMaxHeight()
                                    .mediaBounds(asset.id, bounds)
                                    .combinedClickable(
                                        enabled = onOpen != null || onSelectAsset != null,
                                        onLongClick = onSelectAsset?.let { select ->
                                            {
                                                val offset = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == row.key }?.offset ?: 0
                                                select(asset.id, row.key, -offset)
                                            }
                                        },
                                        onClick = { onOpen?.invoke(PagedViewerSession.create(items, { (it as? WallEntry.Asset)?.value }, api, asset, bounds)) },
                                    ),
                            )
                        }
                    }
                }
            }
            if (items.loadState.append is LoadState.Loading) item { WallLoading() }
            if (items.loadState.append is LoadState.Error) item {
                Failure((items.loadState.append as LoadState.Error).error, items::retry, Modifier.padding(horizontal = headerPad))
            }
        }
    }
}

@Composable
internal fun MonthSectionHeader(monthKey: String, count: Long, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 18.dp, bottom = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text("${monthKey.replace('-', '年')}月", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
        Text("$count", color = colors.tertiary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, style = TextStyle(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun WallLoading() {
    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(22.dp), color = AppTheme.colors.accent, strokeWidth = 2.2.dp)
    }
}

@Composable
private fun Failure(error: Throwable?, retry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val msg = when (error) {
        is ServerError -> error.message
        is IOException -> "无法连接服务器"
        else -> error?.message ?: "加载失败"
    }
    GlassErrorBanner(msg, modifier.testTag("server-error"), logId = (error as? ServerError)?.logId, onRetry = retry)
}

@Composable
internal fun AssetThumbnail(asset: RemoteAsset, api: PhotoTubeServer, modifier: Modifier) {
    var failed by remember(asset.id, asset.contentHash) { mutableStateOf(false) }
    var attempt by remember(asset.id, asset.contentHash) { mutableIntStateOf(0) }
    var loaded by remember(asset.id, asset.contentHash) { mutableStateOf(false) }
    val url = api.thumbnail(asset)
    val tileShape = RoundedCornerShape(PhotoWallMetrics.tileCorner)
    Box(
        modifier.mediaTransitionSource().clip(tileShape).background(AppTheme.colors.subtle)
            .testTag("asset-${asset.id}").semantics { contentDescription = asset.fileName },
    ) {
        if (!loaded && !failed && url != null && asset.originalOnlyFormat == null && asset.state != "PROCESSING") {
            GlassShimmerBox(Modifier.fillMaxSize(), shape = tileShape)
        }
        if (url != null) key(attempt) {
            AsyncImage(
                ImageRequest.Builder(LocalContext.current).data(url).build(), null,
                imageLoader = api.imageLoader, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                onSuccess = { loaded = true; failed = false }, onError = { failed = true },
            )
        }
        if (!loaded && (asset.originalOnlyFormat != null || url == null || asset.state == "PROCESSING" || failed)) {
            ThumbnailPlaceholder(
                label = when {
                    asset.originalOnlyFormat != null -> asset.originalOnlyFormat!!.uppercase(Locale.ROOT)
                    url == null || asset.state == "PROCESSING" -> "处理中"
                    else -> "加载失败"
                },
                assetId = asset.id,
                onRetry = if (failed && url != null) ({ failed = false; attempt++ }) else null,
            )
        }
        if (asset.kind == "VIDEO") {
            val dur = asset.durationSec?.toInt()?.let { "%d:%02d".format(it / 60, it % 60) } ?: "视频"
            Text(
                dur,
                color = Color.White.copy(alpha = 0.96f),
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
internal fun ThumbnailPlaceholder(label: String, assetId: String, onRetry: (() -> Unit)?) {
    val colors = AppTheme.colors
    Box(Modifier.fillMaxSize().background(colors.subtle), contentAlignment = Alignment.Center) {
        if (onRetry != null) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(colors.group.copy(alpha = 0.85f))
                    .clickable(role = Role.Button, onClick = onRetry)
                    .testTag("thumbnail-retry-$assetId").semantics { contentDescription = "$label，重试" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp), tint = colors.secondary) }
        } else {
            Text(label, color = colors.tertiary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
        }
    }
}

@Composable
internal fun PhotoWallSummary(text: String) {
    Text(
        text,
        color = AppTheme.colors.tertiary,
        fontSize = 13.sp,
        style = TextStyle(fontFeatureSettings = "tnum"),
        modifier = Modifier.padding(top = 2.dp),
    )
}

@Composable
internal fun PhotoWallHeading(actionLabel: String = "选择", actionEnabled: Boolean = true, actionVisible: Boolean = true, onSelect: (() -> Unit)?) {
    val actionAlpha by animateFloatAsState(if (actionVisible) 1f else 0f, tween(120), label = "wall-select-alpha")
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val colors = AppTheme.colors
    val backdrop = LocalPageBackdrop.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(end = 52.dp).testTag("wall-heading")) {
        val actionWidth = 68.dp * scale
        val stacked = onSelect != null && maxWidth < 76.dp * scale + actionWidth + 12.dp
        val title: @Composable () -> Unit = {
            Text("图库", fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp,
                color = colors.text, maxLines = 1, modifier = Modifier.testTag("wall-title"))
        }
        val action: @Composable () -> Unit = {
            if (onSelect != null) Box(
                Modifier.width(actionWidth.coerceAtMost(maxWidth)).graphicsLayer { alpha = actionAlpha }
                    .then(if (actionVisible) Modifier else Modifier.clearAndSetSemantics {}),
            ) {
                GlassSettingsAction(actionLabel, onSelect, enabled = actionEnabled && actionVisible, sourceBackdrop = backdrop, modifier = Modifier.testTag("wall-select"))
            }
        }
        if (stacked) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { title(); action() }
        else Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { title() }
            action()
        }
    }
}
