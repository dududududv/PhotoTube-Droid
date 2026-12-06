package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.data.PhotoTubeServer
import com.yunai.phototube.data.ServerError
import com.yunai.phototube.data.TaskFeedPage
import com.yunai.phototube.data.TaskRow
import com.yunai.phototube.data.TasksRepository
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.ui.GlassPaginationBar
import com.yunai.phototube.ui.SettingsNavigationRow
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun TasksScreen(server: PhotoTubeServer, onClose: () -> Unit) {
    val scene = rememberLayerBackdrop()
    val repository = remember(server) { TasksRepository(server) }
    var type by rememberSaveable { mutableStateOf("ALL") }
    var status by rememberSaveable { mutableStateOf("ALL") }
    var sort by rememberSaveable { mutableStateOf("newest") }
    var requestedPage by rememberSaveable { mutableIntStateOf(1) }
    var snapshot by rememberConfigurationState(server) { mutableStateOf<String?>(null) }
    var result by rememberConfigurationState(server) { mutableStateOf<TaskFeedPage?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by rememberConfigurationState(server) { mutableStateOf<String?>(null) }
    var invalidSnapshot by rememberConfigurationState(server) { mutableStateOf(false) }
    var detail by rememberConfigurationState(server) { mutableStateOf<TaskRow?>(null) }
    var scanFailure by remember { mutableStateOf<Pair<String, String>?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    fun reset(keepRows: Boolean = false) {
        snapshot = null; requestedPage = 1
        if (!keepRows || result?.page != 1) result = null
        invalidSnapshot = false; refresh++
    }

    LaunchedEffect(type, status, sort, requestedPage, refresh, detail?.key, scanFailure) {
        if (detail != null || scanFailure != null || invalidSnapshot) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var currentPage = requestedPage
            do {
                loading = true; error = null
                try {
                    result = repository.feed(currentPage, type, status, sort, snapshot)
                    snapshot = result!!.snapshot
                    currentPage = result!!.page
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    error = e.message
                    invalidSnapshot = e is ServerError && e.code == "INVALID_SNAPSHOT"
                } finally {
                    loading = false
                }
                if (error != null) break
                delay(if (result?.items?.any { it.section == 0 } == true) 3000 else 15000)
            } while (true)
        }
    }

    ManagementPage(
        title = "任务中心",
        onClose = onClose,
        scrollable = false,
        compactHeader = true,
        trailingActions = { barScene ->
            ManagementIconButton(Icons.Rounded.Refresh, "刷新", barScene, { reset(keepRows = true) }, enabled = !loading)
        },
    ) {
        LazyColumn(Modifier.weight(1f).layerBackdrop(scene).testTag("task-list"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("filters") {
                val types = listOf("ALL" to "全部任务", "SCAN" to "扫描", "AI" to "AI", "PEOPLE" to "人物", "BACKGROUND" to "后台")
                val states = listOf("ALL" to "所有状态", "ACTIVE" to "进行中", "FAILED" to "失败", "COMPLETED" to "已结束")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactChoiceMenu(types.first { it.first == type }.second, scene, types.map { (value, label) ->
                        GlassMenuAction(label, icon = if (type == value) Icons.Rounded.Check else null) { type = value; reset() }
                    })
                    CompactChoiceMenu(states.first { it.first == status }.second, scene, states.map { (value, label) ->
                        GlassMenuAction(label, icon = if (status == value) Icons.Rounded.Check else null) { status = value; reset() }
                    })
                    CompactChoiceMenu(if (sort == "newest") "最新在前" else "最早在前", scene, listOf("newest" to "最新在前", "oldest" to "最早在前").map { (value, label) ->
                        GlassMenuAction(label, icon = if (sort == value) Icons.Rounded.Check else null) { sort = value; reset() }
                    })
                }
                Box(Modifier.height(10.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (loading) GlassInlineProgress()
                }
                error?.let {
                    GlassErrorBanner(
                        message = if (result != null) "读取失败，显示上次结果\n$it" else it,
                        retryLabel = if (invalidSnapshot) "刷新列表" else "重试",
                        onRetry = if (!loading) ({ if (invalidSnapshot) reset() else refresh++ }) else null,
                    )
                }
            }
            items(result?.items.orEmpty(), key = { it.key }) { row ->
                val title = row.scan?.let { "相册扫描 · ${it.albumName ?: "未知相册"}" }
                    ?: row.ai?.let { "AI 打标 · ${it.albumName}" }
                    ?: row.person?.let { "人物提取 · ${it.getString("albumName")}" }
                    ?: row.job?.let { taskKind(it.kind) } ?: "任务"
                ManagementGroup(title) {
                    row.scan?.let { batch ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TaskStateBadge(batch.state)
                            row.timestamp?.let { TaskTimestampText(it) }
                        }
                        batch.stages.forEachIndexed { idx, stage ->
                            if (idx > 0) GlassHairlineDivider(startIndent = 0.dp)
                            ScanStageContent(stage)
                            if (stage.stage != "SCAN" && stage.failed > 0) {
                                SettingsNavigationRow("${taskKind(stage.kind)}失败明细", { scanFailure = batch.id to stage.kind })
                            }
                        }
                    }
                    row.ai?.run?.let { run ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TaskStateBadge(run.state)
                                Text(run.mediaScope.label, color = AppTheme.colors.secondary, fontSize = 13.sp)
                            }
                            row.timestamp?.let { TaskTimestampText(it) }
                        }
                        TaskProgress(run.processed, run.total)
                    }
                    row.person?.let { run ->
                        PersonRunContent(run)
                        row.timestamp?.let { TaskTimestampText(it) }
                    }
                    row.job?.let { job ->
                        Text("等待 ${job.pending} · 暂停 ${job.paused} · 进行中 ${job.running}", color = AppTheme.colors.secondary, fontSize = 13.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                        Text("成功 ${job.succeeded} · 失败 ${job.failed} · 已取消 ${job.cancelled}", color = AppTheme.colors.text, fontSize = 13.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                        if (job.total != null) TaskProgress(job.succeeded + job.failed + job.cancelled, job.total)
                        row.timestamp?.let { TaskTimestampText(it) }
                    }
                    if (row.scan == null) {
                        GlassHairlineDivider(startIndent = 0.dp)
                        SettingsNavigationRow("查看详情", { detail = row })
                    }
                }
            }
            item("footer") {
                if (result?.items?.isEmpty() == true && error == null) GlassEmptyState("没有符合条件的任务")
                result?.let { page ->
                    GlassPaginationBar(
                        page = page.page,
                        totalPages = page.totalPages,
                        summary = "共 ${page.total} 个任务",
                        enabled = !loading && !invalidSnapshot,
                        onPrevious = { requestedPage = page.page - 1; result = null },
                        onNext = { requestedPage = page.page + 1; result = null },
                    )
                }
            }
        }
    }
    scanFailure?.let { (batch, kind) -> JobHistory(server, kind, { scanFailure = null }, parentJobId = batch, state = "FAILED") }
    detail?.let { row ->
        when {
            row.ai != null -> AiTaskDetail(server, row.ai) { detail = null }
            row.person != null -> PersonRunScreen(server, row.person.getString("id"), allowCancel = false, onClose = { detail = null })
            row.job != null -> JobHistory(server, row.job.kind, { detail = null }, cohort = row.cohort)
        }
    }
}
