package com.yunai.phototube.ui.remote

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
import com.yunai.phototube.data.AiTask
import com.yunai.phototube.data.AlbumAiRepository
import com.yunai.phototube.data.AlbumPagingSource
import com.yunai.phototube.data.PhotoTubeServer
import com.yunai.phototube.data.ScanStage
import com.yunai.phototube.data.TasksRepository
import com.yunai.phototube.data.nullString
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassStatusBadge
import com.yunai.phototube.ui.SettingsKeyValueRow
import com.yunai.phototube.ui.SettingsNavigationRow
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.state.rememberConfigurationPaging
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun TaskStateBadge(state: String) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    val upper = state.uppercase()
    val active = upper in setOf("RUNNING", "PENDING", "QUEUED", "IN_PROGRESS", "PROCESSING")
    val tint = when {
        active -> colors.accent
        upper in setOf("FAILED", "ERROR") -> colors.destructive
        upper in setOf("SUCCEEDED", "COMPLETED", "DONE") -> if (dark) Color(0xFF30D158) else Color(0xFF1F9D55)
        upper in setOf("PAUSED", "PARTIAL") -> colors.warning
        else -> colors.secondary
    }
    GlassStatusBadge(aiStateLabel(state), tint, showDot = active)
}

@Composable
internal fun TaskTimestampText(iso: String) {
    Text(taskTimestamp(iso), color = AppTheme.colors.tertiary, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum"))
}

@Composable
internal fun TaskProgress(processed: Long, total: Long) {
    val progress by animateFloatAsState(
        targetValue = if (total > 0) (processed.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f,
        animationSpec = tween(350),
        label = "task-progress",
    )
    Text("$processed / $total", color = AppTheme.colors.secondary, fontSize = 12.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
    GlassInlineProgress(progress = { progress })
}

@Composable
internal fun AiTaskDetail(server: PhotoTubeServer, task: AiTask, onClose: () -> Unit) {
    val repository = remember(server) { AlbumAiRepository(server) }
    var run by remember { mutableStateOf(task.run) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var failuresOpen by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(retry) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                do {
                    run = repository.detail(task.run.id); error = null
                    if (!run.polling) break
                    delay(3000)
                } while (true)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (problem: Exception) {
                error = problem.message
            }
        }
    }
    ManagementPage(
        title = "任务详情",
        onClose = onClose,
        compactHeader = true,
        trailingActions = { scene -> ManagementIconButton(Icons.Rounded.Refresh, "刷新", scene, { retry++ }) },
    ) {
        ManagementGroup("${task.albumName} · ${run.mediaScope.label}") {
            TaskStateBadge(run.state)
            TaskProgress(run.processed, run.total)
            GlassHairlineDivider(startIndent = 0.dp)
            SettingsKeyValueRow("模型请求", "${run.attempts} 次")
            SettingsKeyValueRow("缓存命中", "${run.cached} 项")
            SettingsKeyValueRow("最大批量", "${run.batchSize}")
            (run.diagnostic?.optString("message") ?: run.error)?.let {
                SelectionContainer { Text(it, color = AppTheme.colors.destructive, fontSize = 13.sp) }
            }
            if (run.report.isNotEmpty()) {
                GlassHairlineDivider(startIndent = 0.dp)
                run.report.forEach { report -> SettingsKeyValueRow(report.name, "${report.count} 项") }
            }
        }
        error?.let { GlassErrorBanner(it, onRetry = { retry++ }) }
        if (run.direct) {
            ManagementGroup("", compact = true) {
                SettingsNavigationRow("已记录的文件失败", { failuresOpen = true })
            }
        }
    }
    if (failuresOpen) AiFailuresScreen(server, run.id) { failuresOpen = false }
}

@Composable
internal fun JobHistory(
    server: PhotoTubeServer,
    kind: String,
    onClose: () -> Unit,
    parentJobId: String? = null,
    state: String? = null,
    cohort: String? = null,
) {
    var selectedAsset by rememberConfigurationState(listOf(server, kind, parentJobId, state, cohort), enabled = !server.privateMedia) {
        mutableStateOf<String?>(null)
    }
    val repository = remember(server) { TasksRepository(server) }
    val flow = rememberConfigurationPaging(listOf(server, kind, parentJobId, state, cohort)) {
        Pager(PagingConfig(100, initialLoadSize = 100, maxSize = 500, enablePlaceholders = false)) {
            AlbumPagingSource { cursor -> repository.jobs(kind, cursor, parentJobId, state, cohort) }
        }.flow
    }
    val jobs = flow.collectAsLazyPagingItems()
    val subtitle = when {
        parentJobId != null -> "本次扫描失败子任务"
        cohort != null -> "本轮最新尝试"
        else -> null
    }
    ManagementPage(
        title = taskKind(kind),
        onClose = onClose,
        scrollable = false,
        compactHeader = true,
        trailingActions = { scene ->
            ManagementIconButton(Icons.Rounded.Refresh, "刷新", scene, jobs::refresh, enabled = jobs.loadState.refresh !is LoadState.Loading)
        },
    ) {
        subtitle?.let { Text(it, color = AppTheme.colors.tertiary, fontSize = 13.sp) }
        LazyColumn(Modifier.weight(1f).testTag("job-history"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(jobs.itemCount, key = jobs.itemKey { it.getString("id") }) { index ->
                jobs[index]?.let { job ->
                    ManagementGroup("") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TaskStateBadge(job.getString("state"))
                            TaskTimestampText(job.getString("createdAt"))
                        }
                        Text("尝试 ${job.getInt("attempts")} / ${job.getInt("maxAttempts")}", color = AppTheme.colors.secondary, fontSize = 13.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                        val diagnostic = job.optJSONObject("diagnostic")
                        diagnostic?.let {
                            SelectionContainer { Text(it.getString("message"), color = AppTheme.colors.text, fontSize = 13.5.sp) }
                            Text("${it.getString("stage")} · ${it.getString("code")}", color = AppTheme.colors.tertiary, fontSize = 12.sp)
                        }
                        if (diagnostic == null) {
                            job.nullString("error")?.let { msg -> SelectionContainer { Text(msg, color = AppTheme.colors.text, fontSize = 13.5.sp) } }
                        }
                        job.nullString("assetId")?.let { asset ->
                            GlassHairlineDivider(startIndent = 0.dp)
                            SettingsNavigationRow("查看文件", { selectedAsset = asset })
                        }
                    }
                }
            }
            if (jobs.loadState.refresh is LoadState.Loading || jobs.loadState.append is LoadState.Loading) {
                item { GlassInlineProgress(Modifier.padding(vertical = 8.dp)) }
            }
            val error = (jobs.loadState.refresh as? LoadState.Error) ?: (jobs.loadState.append as? LoadState.Error)
            if (error != null) item { GlassErrorBanner(error.error.message ?: "读取失败", onRetry = jobs::retry) }
            if (jobs.loadState.refresh is LoadState.NotLoading && jobs.itemCount == 0) item { GlassEmptyState("没有任务记录") }
        }
    }
    selectedAsset?.let { JobAssetDetails(server, it) { selectedAsset = null } }
}

internal fun taskKind(kind: String) = when (kind) {
    "SCAN_LIBRARY" -> "扫描媒体库"; "EXTRACT_METADATA" -> "读取媒体信息"; "GENERATE_THUMBNAIL" -> "生成缩略图"
    "TRANSCODE_VIDEO" -> "视频转码"; "AI_INDEX" -> "AI 索引"; "TAG_SCAN" -> "标签处理"; "DERIVATIVE_PRUNE" -> "派生文件清理"
    "PERSON_EXTRACTION" -> "人物提取"; "ALBUM_PATH_SYNC" -> "相册目录同步"; "XMP_EXPORT" -> "XMP 导出"; else -> kind
}

@Composable
internal fun ScanStageContent(stage: ScanStage) {
    Text(taskKind(stage.kind), color = AppTheme.colors.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
    Text("等待 ${stage.pending} · 进行中 ${stage.running} · 暂停 ${stage.paused}", color = AppTheme.colors.secondary, fontSize = 12.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
    Text("成功 ${stage.succeeded} · 失败 ${stage.failed} · 已取消 ${stage.cancelled}", color = AppTheme.colors.secondary, fontSize = 12.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
    if (stage.queuePaused) Text("全局队列已暂停", color = AppTheme.colors.warning, fontSize = 12.5.sp)
    if (stage.upstreamOpen || stage.total == null) {
        Text(if (stage.stage == "THUMBNAIL") "等待上游扫描与元数据处理" else "等待扫描确定数量", color = AppTheme.colors.tertiary, fontSize = 12.5.sp)
    } else if (stage.stage != "SCAN") {
        if (stage.total > 0) TaskProgress(stage.succeeded + stage.failed + stage.cancelled, stage.total)
        else Text("无待处理项", color = AppTheme.colors.tertiary, fontSize = 12.5.sp)
    }
    stage.error?.let { SelectionContainer { Text(it, color = AppTheme.colors.destructive, fontSize = 13.sp) } }
}
