package com.yunai.phototube.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import com.yunai.phototube.data.AlbumPagingSource
import com.yunai.phototube.data.OriginalDeleteRepository
import com.yunai.phototube.data.PhotoTubeServer
import com.yunai.phototube.data.TrashEntry
import com.yunai.phototube.data.TrashRepository
import com.yunai.phototube.ui.GlassActionMenu
import com.yunai.phototube.ui.GlassConfirmation
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.ui.GlassPillTab
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassSelectionMark
import com.yunai.phototube.ui.state.rememberConfigurationPaging
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun TrashScreen(server: PhotoTubeServer, onChanged: () -> Unit, onClose: () -> Unit) {
    var closing by rememberSaveable { mutableStateOf(false) }
    val repository = remember(server) { TrashRepository(server) }
    val scope = rememberCoroutineScope()
    val flow = rememberConfigurationPaging(server) {
        Pager(PagingConfig(100, initialLoadSize = 100, prefetchDistance = 12, maxSize = 500, enablePlaceholders = false)) {
            AlbumPagingSource(repository::list)
        }.flow
    }
    val items = flow.collectAsLazyPagingItems()
    val gridState = rememberLazyGridState()
    var originalDeleteEnabled by remember { mutableStateOf(false) }
    var originalDeleteIds by remember { mutableStateOf<Set<String>?>(null) }
    var capabilityError by remember { mutableStateOf(false) }
    var capabilityRetry by remember { mutableIntStateOf(0) }
    LaunchedEffect(server, capabilityRetry) {
        capabilityError = false
        try {
            val enabled = OriginalDeleteRepository(server).enabled()
            withContext(Dispatchers.Main.immediate) { originalDeleteEnabled = enabled }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            withContext(Dispatchers.Main.immediate) { originalDeleteEnabled = false; capabilityError = true }
        }
    }
    var clearingAll by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var selected by rememberConfigurationState(server) { mutableStateOf<Set<String>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }
    var confirmPurge by remember { mutableStateOf<Set<String>?>(null) }
    var error by rememberConfigurationState(server) { mutableStateOf<String?>(null) }
    var outcome by rememberConfigurationState(server) { mutableStateOf<String?>(null) }
    LaunchedEffect(outcome, error) { if (outcome != null || error != null) gridState.animateScrollToItem(0) }

    fun apply(ids: Set<String>, purge: Boolean) {
        if (busy || ids.isEmpty()) return
        busy = true; error = null; outcome = null
        scope.launch {
            try {
                val result = if (purge) repository.purge(ids) else repository.restore(ids)
                selected = ids - result.succeeded
                outcome = "${result.succeeded.size} 项已${if (purge) "清除记录" else "恢复"}"
                val missing = ids - result.succeeded - result.failed.map { it.id }.toSet()
                error = (result.failed.map { "${it.message}（${it.code}）" } +
                    if (missing.isNotEmpty()) listOf("${missing.size} 项未返回结果，请刷新核对") else emptyList())
                    .takeIf { it.isNotEmpty() }?.joinToString("\n")
                if (purge && result.succeeded.isNotEmpty()) server.imageLoader.memoryCache?.clear()
                items.refresh(); onChanged()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (problem: Exception) {
                error = problem.message ?: "操作失败，请刷新核对"
            } finally {
                busy = false
            }
        }
    }

    val snapshotCount = items.itemSnapshotList.items.take(500).size
    ManagementPage(
        title = if (selected.isNotEmpty()) "已选 ${selected.size} 项" else "回收站",
        onClose = onClose,
        closeRequested = closing,
        dismissEnabled = !busy,
        scrollable = false,
        compactHeader = true,
        horizontalInset = 2.dp,
        trailingActions = { scene ->
            if (items.itemCount > 0) {
                Box {
                    ManagementIconButton(Icons.Rounded.MoreVert, "更多操作", scene, { menuOpen = true }, enabled = !busy)
                    GlassActionMenu(
                        expanded = menuOpen,
                        onDismiss = { menuOpen = false },
                        backdrop = scene,
                        actions = listOf(
                            GlassMenuAction(if (selected.isEmpty()) "选择 $snapshotCount 项" else "取消选择 ${selected.size} 项", enabled = !busy) {
                                menuOpen = false
                                selected = if (selected.isEmpty()) items.itemSnapshotList.items.take(500).map { it.asset.id }.toSet() else emptySet()
                            },
                            GlassMenuAction("清理全部回收站记录…", icon = Icons.Outlined.Delete, destructive = true, enabled = !busy && items.itemCount > 0) {
                                menuOpen = false; clearingAll = true
                            },
                        ),
                    )
                }
            }
            ManagementIconButton(Icons.Rounded.Refresh, "刷新", scene, items::refresh, enabled = !busy && items.loadState.refresh !is LoadState.Loading)
        },
        overlay = { scene ->
            confirmPurge?.let { ids ->
                GlassConfirmation(
                    backdrop = scene,
                    title = "清除 ${ids.size} 项记录？",
                    message = "不删原文件，记录与缓存不可恢复。",
                    confirmLabel = "确认清除记录",
                    destructive = true,
                    onConfirm = { confirmPurge = null; apply(ids, true) },
                    onDismiss = { confirmPurge = null },
                )
            }
        },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = gridState,
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("trash-list"),
            horizontalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap),
            verticalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap),
        ) {
            if (items.itemCount > 0 || selected.isNotEmpty() || capabilityError || busy || outcome != null || error != null) {
                item("status", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (items.itemCount > 0 || selected.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassPillTab(
                                    text = if (selected.isEmpty()) "选择 $snapshotCount 项" else "取消选择 ${selected.size} 项",
                                    selected = selected.isNotEmpty(),
                                    enabled = !busy,
                                    onClick = {
                                        selected = if (selected.isEmpty()) items.itemSnapshotList.items.take(500).map { it.asset.id }.toSet() else emptySet()
                                    },
                                )
                                if (items.itemCount > 0) {
                                    GlassPillTab("清理全部…", selected = false, enabled = !busy, onClick = { clearingAll = true })
                                }
                            }
                        }
                        if (capabilityError) GlassErrorBanner("原文件删除能力读取失败", retryLabel = "重试", onRetry = { capabilityRetry++ })
                        if (busy) GlassInlineProgress()
                        outcome?.let { Text(it, color = AppTheme.colors.accentSoft, fontSize = 13.5.sp, fontWeight = FontWeight.Medium) }
                        error?.let { GlassErrorBanner(it) }
                    }
                }
            }
            items(items.itemCount, key = items.itemKey { it.asset.id }) { index ->
                items[index]?.let { entry ->
                    val id = entry.asset.id
                    val checked = id in selected
                    TrashGridTile(server, entry, checked, enabled = !busy && (checked || selected.size < 500)) {
                        selected = if (it) selected + id else selected - id
                    }
                }
            }
            if (items.loadState.refresh is LoadState.Loading || items.loadState.append is LoadState.Loading) {
                item("loading", span = { GridItemSpan(maxLineSpan) }) {
                    GlassInlineProgress(Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                }
            }
            val failure = (items.loadState.refresh as? LoadState.Error) ?: (items.loadState.append as? LoadState.Error)
            if (failure != null) {
                item("failure", span = { GridItemSpan(maxLineSpan) }) {
                    GlassErrorBanner(failure.error.message ?: "加载失败", Modifier.padding(14.dp), onRetry = if (!busy) items::retry else null)
                }
            }
            if (items.loadState.refresh is LoadState.NotLoading && items.itemCount == 0) {
                item("empty", span = { GridItemSpan(maxLineSpan) }) {
                    GlassEmptyState("回收站是空的", icon = Icons.Outlined.Delete, actionLabel = "返回浏览", onAction = { closing = true })
                }
            }
        }
        if (items.itemCount > 0 || selected.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (originalDeleteEnabled && selected.isNotEmpty()) {
                    GlassSecondaryButton(
                        text = if (selected.size > 20) "原文件删除每批最多 20 项" else "删除所选 NAS 原文件…",
                        onClick = { originalDeleteIds = selected.toSet() },
                        enabled = !busy && selected.size in 1..20,
                        destructive = true,
                        height = 40.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassPrimaryButton("恢复 ${selected.size} 项", { apply(selected.toSet(), false) }, Modifier.weight(1f), enabled = !busy && selected.isNotEmpty(), height = 44.dp)
                    GlassSecondaryButton("清除记录", { confirmPurge = selected.toSet() }, Modifier.weight(1f), enabled = !busy && selected.isNotEmpty(), destructive = true, height = 44.dp)
                }
            }
        }
    }
    if (clearingAll) {
        TrashClearScreen(server, onChanged = { selected = emptySet(); items.refresh(); onChanged() }, onClose = { clearingAll = false; items.refresh(); onChanged() })
    }
    originalDeleteIds?.let { ids ->
        OriginalDeleteScreen(
            server = server,
            initialIds = ids,
            onResult = { result -> selected = selected - (result.succeeded - result.failed.map { it.id }.toSet()); items.refresh(); onChanged() },
            onClose = { originalDeleteIds = null; items.refresh(); onChanged() },
        )
    }
}

@Composable
private fun TrashGridTile(server: PhotoTubeServer, entry: TrashEntry, checked: Boolean, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val days = entry.remainingDays()
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(PhotoWallMetrics.tileCorner))
            .background(AppTheme.colors.subtle)
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle)
            .semantics { selected = checked; contentDescription = entry.asset.fileName }
            .testTag("trash-${entry.asset.id}"),
    ) {
        AsyncImage(server.thumbnail(entry.asset), null, imageLoader = server.imageLoader, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (checked) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f)))
        Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { GlassSelectionMark(checked) }
        Text(
            text = if (days == 0) "已到期" else "${days}天",
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(5.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        if (entry.asset.kind == "VIDEO") {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(5.dp).size(18.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(12.dp), tint = Color.White) }
        }
    }
}
