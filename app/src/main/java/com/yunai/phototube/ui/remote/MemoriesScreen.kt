package com.yunai.phototube.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import com.yunai.phototube.data.AlbumPagingSource
import com.yunai.phototube.data.AlbumRepository
import com.yunai.phototube.data.HomeFeed
import com.yunai.phototube.data.MemoriesRepository
import com.yunai.phototube.data.MemoryExclusion
import com.yunai.phototube.data.PhotoTubeServer
import com.yunai.phototube.data.RemoteAlbum
import com.yunai.phototube.data.RemoteAsset
import com.yunai.phototube.glass.glassClickable
import com.yunai.phototube.ui.GlassConfirmation
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.SettingsGroupCard
import com.yunai.phototube.ui.SettingsNavigationRow
import com.yunai.phototube.ui.media.MediaViewer
import com.yunai.phototube.ui.media.Photo
import com.yunai.phototube.ui.media.RemoteMedia
import com.yunai.phototube.ui.media.ViewerRequest
import com.yunai.phototube.ui.media.mediaBounds
import com.yunai.phototube.ui.media.mediaTransitionSource
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.cardBorderBrush
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A finite home-feed sequence has no continuation cursor. UI coordinates expire on detach. */
private class MemoryViewerState(var request: ViewerRequest) {
    fun detach() { request = request.copy(bounds = emptyMap(), resolveSource = null) }
}

@Composable
internal fun MemoriesScreen(server: PhotoTubeServer, onLibraryChanged: () -> Unit, onClose: () -> Unit) {
    val repository = remember(server) { MemoriesRepository(server) }
    var feed by rememberConfigurationState(server) { mutableStateOf<HomeFeed?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var exclusions by rememberSaveable(server) { mutableStateOf(false) }
    var tasks by rememberSaveable(server) { mutableStateOf(false) }
    var album by rememberConfigurationState(server) { mutableStateOf<RemoteAlbum?>(null) }
    var viewer by rememberConfigurationState(server) { mutableStateOf<MemoryViewerState?>(null) }
    val attachedViewer = viewer
    DisposableEffect(attachedViewer) { onDispose { attachedViewer?.detach() } }
    val bounds = remember { mutableMapOf<String, Rect>() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(retry) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            loading = true; error = null
            try {
                val result = repository.home()
                withContext(Dispatchers.Main.immediate) { feed = result }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (problem: Exception) {
                withContext(Dispatchers.Main.immediate) { error = problem.message }
            } finally {
                withContext(Dispatchers.Main.immediate) { loading = false }
            }
        }
    }
    fun open(asset: RemoteAsset, sequence: List<RemoteAsset>, section: String) {
        val photos = sequence.mapIndexed { i, item ->
            Photo(-i - 1, item.fileName, taskTimestamp(item.takenAt), item.favorite, item.kind == "VIDEO", RemoteMedia(item, server))
        }
        viewer = MemoryViewerState(
            ViewerRequest(
                media = photos,
                initialId = photos.first { it.remote!!.asset.id == asset.id }.id,
                bounds = photos.mapNotNull { photo -> bounds["$section:${photo.remote!!.asset.id}"]?.let { photo.id to it } }.toMap(),
                sourceCornerRadius = 18.dp,
                resolveSource = { id -> photos.firstOrNull { it.id == id }?.remote?.asset?.id?.let { bounds["$section:$it"] } },
            ),
        )
    }
    val colors = AppTheme.colors
    ManagementPage(
        title = "回忆与精选",
        onClose = onClose,
        compactHeader = true,
        trailingActions = { scene ->
            ManagementIconButton(Icons.Rounded.Refresh, "刷新", scene, { retry++ }, enabled = !loading)
        },
    ) {
        if (loading) GlassInlineProgress()
        error?.let { GlassErrorBanner("刷新失败：$it", onRetry = { retry++ }) }
        feed?.let { data ->
            val coverShape = RoundedCornerShape(18.dp)
            listOf("往年今日" to data.memories, "最近拍摄" to data.recent, "最近导入" to data.imports).forEach { (title, assets) ->
                if (assets.isNotEmpty()) {
                    MemorySection(title) { coverWidth ->
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(assets, key = { it.id }) { asset ->
                                Column(
                                    Modifier.width(coverWidth).testTag("memory-$title-${asset.id}")
                                        .glassClickable(pressedScale = 0.96f) { open(asset, assets, title) },
                                ) {
                                    AsyncImage(
                                        server.thumbnail(asset), asset.fileName, imageLoader = server.imageLoader, contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).mediaBounds("$title:${asset.id}", bounds)
                                            .mediaTransitionSource().clip(coverShape).background(colors.subtle).border(0.5.dp, colors.cardBorderBrush(), coverShape),
                                    )
                                    Text(
                                        taskTimestamp(asset.takenAt).substringBefore(' '),
                                        color = colors.secondary, fontSize = 12.5.sp, style = TextStyle(fontFeatureSettings = "tnum"),
                                        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (data.memories.isEmpty() && data.recent.isEmpty() && data.imports.isEmpty()) {
                GlassEmptyState("暂无可展示的照片")
            }
            if (data.albums.isNotEmpty()) {
                MemorySection("常用相册") { coverWidth ->
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(data.albums, key = { it.id }) { item ->
                            Column(
                                Modifier.width(coverWidth).testTag("memory-album-${item.id}")
                                    .glassClickable(pressedScale = 0.96f) { album = item },
                            ) {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(coverShape).background(colors.subtle).border(0.5.dp, colors.cardBorderBrush(), coverShape)) {
                                    item.cover?.let {
                                        AsyncImage(
                                            server.thumbnail(it), item.name, imageLoader = server.imageLoader, contentScale = ContentScale.Crop,
                                            alignment = BiasAlignment(item.focusX * 2 - 1, item.focusY * 2 - 1), modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Text(item.name, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp, start = 2.dp))
                                Text("${item.count} 项", color = colors.tertiary, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.padding(start = 2.dp))
                            }
                        }
                    }
                }
            }
            val pending = data.jobs.sumOf { it.pending }
            val running = data.jobs.sumOf { it.running }
            val failed = data.jobs.sumOf { it.failed }
            SettingsGroupCard(title = "更多") {
                SettingsNavigationRow("回忆日期屏蔽", { exclusions = true })
                GlassHairlineDivider()
                SettingsNavigationRow(
                    label = "查看任务中心",
                    onClick = { tasks = true },
                    value = if (failed > 0) "失败 $failed" else if (running + pending > 0) "进行中 ${running + pending}" else null,
                )
            }
        }
    }
    if (exclusions) MemoryExclusionsScreen(repository, onChanged = { retry++ }, onClose = { exclusions = false })
    if (tasks) TasksScreen(server, onClose = { tasks = false })
    album?.let { RemoteAlbumDetail(AlbumRepository(server), it, null, onChanged = { retry++; onLibraryChanged() }, onLibraryChanged = onLibraryChanged, onClose = { album = null }) }
    viewer?.request?.let { request ->
        MediaViewer(request, request.media.filter { it.favorite }.map { it.id }.toSet(), onFavorite = {}, onDelete = {}, onClose = { viewer = null }, onRemoteChanged = { retry++; onLibraryChanged() })
    }
}

@Composable
private fun MemorySection(title: String, content: @Composable (Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val coverWidth = ((maxWidth - 24.dp) / 2.15f).coerceIn(120.dp, 200.dp)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = AppTheme.colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            content(coverWidth)
        }
    }
}

@Composable
internal fun MemoryExclusionsScreen(repository: MemoriesRepository, onChanged: () -> Unit, onClose: () -> Unit) {
    val flow = remember(repository) { Pager(PagingConfig(100, initialLoadSize = 100, maxSize = 500, enablePlaceholders = false)) { AlbumPagingSource(repository::list) }.flow }
    val rules = flow.collectAsLazyPagingItems()
    var from by remember { mutableStateOf<LocalDate?>(null) }
    var to by remember { mutableStateOf<LocalDate?>(null) }
    var dateField by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<MemoryExclusion?>(null) }
    val scope = rememberCoroutineScope()
    ManagementPage(
        title = "回忆日期屏蔽",
        onClose = onClose,
        dismissEnabled = !busy,
        scrollable = false,
        compactHeader = true,
        overlay = { scene ->
            removing?.let { rule ->
                GlassConfirmation(
                    backdrop = scene, title = "取消此日期屏蔽？", message = "该范围照片可再次出现在往年今日。",
                    confirmLabel = "确认取消屏蔽", cancelLabel = "保留", onDismiss = { removing = null },
                    onConfirm = {
                        removing = null; busy = true; error = null
                        scope.launch {
                            try { repository.remove(rule.id); withContext(Dispatchers.Main.immediate) { rules.refresh(); onChanged() } }
                            catch (cancel: CancellationException) { throw cancel }
                            catch (problem: Exception) { error = problem.message }
                            finally { busy = false }
                        }
                    },
                )
            }
        },
    ) {
        val valid = from != null && to != null && !to!!.isBefore(from)
        SettingsGroupCard(title = "仅影响往年今日") {
            SettingsNavigationRow("开始日期", { dateField = "from" }, enabled = !busy, value = from?.toString() ?: "请选择")
            GlassHairlineDivider()
            SettingsNavigationRow("结束日期", { dateField = "to" }, enabled = !busy, value = to?.toString() ?: "请选择")
        }
        Text(
            text = when {
                valid -> "$from 至 $to · 共 ${ChronoUnit.DAYS.between(from, to) + 1} 天"
                from != null && to != null -> "结束日期不能早于开始日期"
                from != null -> "请选择结束日期"
                to != null -> "请选择开始日期"
                else -> "选择日期范围（含起止日）"
            },
            color = if (from != null && to != null && !valid) AppTheme.colors.destructive else AppTheme.colors.tertiary,
            fontSize = 13.sp, style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.padding(horizontal = 4.dp).testTag("memory-range-summary"),
        )
        error?.let { GlassErrorBanner(it) }
        if (busy) GlassInlineProgress()
        GlassPrimaryButton(
            text = "屏蔽此日期范围",
            onClick = {
                val first = from!!; val last = to!!; busy = true; error = null
                scope.launch {
                    try { repository.create(first, last); withContext(Dispatchers.Main.immediate) { from = null; to = null; rules.refresh(); onChanged() } }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (problem: Exception) { error = problem.message }
                    finally { busy = false }
                }
            },
            enabled = valid && !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(rules.itemCount, key = rules.itemKey { it.id }) { index ->
                rules[index]?.let { rule ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(AppTheme.colors.group)
                            .border(0.5.dp, AppTheme.colors.cardBorderBrush(), RoundedCornerShape(18.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(if (rule.kind == "DATE_RANGE") "${rule.from} 至 ${rule.to}" else "其他屏蔽规则", color = AppTheme.colors.text, fontSize = 14.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                        GlassSecondaryButton("取消屏蔽", { removing = rule }, enabled = !busy, height = 34.dp)
                    }
                }
            }
            if (rules.loadState.refresh is LoadState.Loading || rules.loadState.append is LoadState.Loading) item { GlassInlineProgress() }
            val failure = (rules.loadState.refresh as? LoadState.Error) ?: (rules.loadState.append as? LoadState.Error)
            if (failure != null) item { GlassErrorBanner(failure.error.message ?: "加载失败", onRetry = if (!busy) rules::retry else null) }
            if (rules.loadState.refresh is LoadState.NotLoading && rules.itemCount == 0) item { GlassEmptyState("尚未屏蔽任何日期") }
        }
    }
    dateField?.let { field ->
        CalendarDatePicker(if (field == "from") from else to, "屏蔽日期", "", confirmLabel = "选择日期", onClose = { dateField = null }) {
            if (field == "from") from = it else to = it; dateField = null
        }
    }
}
