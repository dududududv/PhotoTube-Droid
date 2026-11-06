package com.yunai.phototube.ui.remote

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.yunai.phototube.ui.GlassMenuAction
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.state.rememberConfigurationPaging
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.*
import androidx.paging.compose.*
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.GlassSettingsAction
import com.yunai.phototube.ui.SettingsNavigationRow
import kotlinx.coroutines.*

@Composable
internal fun TasksScreen(server: PhotoTubeServer, onClose: () -> Unit) {
    val scene=rememberLayerBackdrop()
    val repository=remember(server) {TasksRepository(server)}
    var type by rememberSaveable {mutableStateOf("ALL")}
    var status by rememberSaveable {mutableStateOf("ALL")}
    var sort by rememberSaveable {mutableStateOf("newest")}
    var requestedPage by rememberSaveable {mutableIntStateOf(1)}
    var snapshot by rememberConfigurationState(server) {mutableStateOf<String?>(null)}
    var result by rememberConfigurationState(server) {mutableStateOf<TaskFeedPage?>(null)}
    var refresh by remember {mutableIntStateOf(0)}
    var loading by remember {mutableStateOf(false)}
    var error by rememberConfigurationState(server) {mutableStateOf<String?>(null)}
    var invalidSnapshot by rememberConfigurationState(server) {mutableStateOf(false)}
    var detail by rememberConfigurationState(server) {mutableStateOf<TaskRow?>(null)}
    var scanFailure by remember {mutableStateOf<Pair<String,String>?>(null)}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    fun reset(keepRows:Boolean=false) {snapshot=null;requestedPage=1;if(!keepRows || result?.page!=1) result=null;invalidSnapshot=false;refresh++}
    LaunchedEffect(type,status,sort,requestedPage,refresh,detail?.key,scanFailure) {
        if(detail!=null || scanFailure!=null || invalidSnapshot) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var currentPage=requestedPage
            do {
                loading=true;error=null
                try {result=repository.feed(currentPage,type,status,sort,snapshot);snapshot=result!!.snapshot;currentPage=result!!.page}
                catch(c:CancellationException) {throw c}
                catch(e:Exception) {error=e.message;invalidSnapshot=e is ServerError && e.code=="INVALID_SNAPSHOT"}
                finally {loading=false}
                if(error!=null) break
                delay(if(result?.items?.any {it.section==0}==true) 3000 else 15000)
            } while(true)
        }
    }
    val canRefresh = !loading
    ManagementPage("任务中心",onClose,scrollable=false,compactHeader=true,overlay={scene -> ManagementRefreshAction(scene,canRefresh,compact=true) {reset(keepRows=true)}}) {
        LazyColumn(Modifier.weight(1f).layerBackdrop(scene).testTag("task-list"),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {
                val types=listOf("ALL" to "全部任务","SCAN" to "扫描","AI" to "AI","PEOPLE" to "人物","BACKGROUND" to "后台")
                val states=listOf("ALL" to "所有状态","ACTIVE" to "进行中","FAILED" to "失败","COMPLETED" to "已结束")
                FlowRow(horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                    CompactChoiceMenu(types.first {it.first==type}.second,scene,types.map {(value,label) ->
                        GlassMenuAction(label,icon=if(type==value) Icons.Rounded.Check else null) {type=value;reset()}
                    })
                    CompactChoiceMenu(states.first {it.first==status}.second,scene,states.map {(value,label) ->
                        GlassMenuAction(label,icon=if(status==value) Icons.Rounded.Check else null) {status=value;reset()}
                    })
                    CompactChoiceMenu(if(sort=="newest") "最新在前" else "最早在前",scene,listOf("newest" to "最新在前","oldest" to "最早在前").map {(value,label) ->
                        GlassMenuAction(label,icon=if(sort==value) Icons.Rounded.Check else null) {sort=value;reset()}
                    })
                }
                Box(Modifier.height(4.dp).fillMaxWidth()) {if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())}
                error?.let {Text(if(result!=null) "读取失败，显示上次结果\n$it" else it,color=AppTheme.colors.text)
                    GlassSettingsAction(if(invalidSnapshot) "分页已失效，刷新列表" else "重试",{if(invalidSnapshot) reset() else refresh++},enabled=!loading)}
            }
            items(result?.items.orEmpty(),key={it.key}) {row ->
                ManagementGroup(row.scan?.let {"相册扫描 · ${it.albumName ?: "未知相册"}"}
                    ?: row.ai?.let {"AI 打标 · ${it.albumName}"}
                    ?: row.person?.let {"人物提取 · ${it.getString("albumName")}"}
                    ?: row.job?.let {taskKind(it.kind)} ?: "任务") {
                    row.scan?.let {batch -> Text(aiStateLabel(batch.state),color=AppTheme.colors.text)
                        batch.stages.forEach {stage -> ScanStageContent(stage)
                            if(stage.stage!="SCAN" && stage.failed>0) SettingsNavigationRow("${taskKind(stage.kind)}失败明细",{scanFailure=batch.id to stage.kind})
                        }
                    }
                    row.ai?.run?.let {run -> Text("${run.mediaScope.label} · ${aiStateLabel(run.state)}",color=AppTheme.colors.text);TaskProgress(run.processed,run.total)}
                    row.person?.let {run -> PersonRunContent(run)}
                    row.job?.let {job ->
                        Text("等待 ${job.pending} · 暂停 ${job.paused} · 进行中 ${job.running}",color=AppTheme.colors.secondary)
                        Text("成功 ${job.succeeded} · 失败 ${job.failed} · 已取消 ${job.cancelled}",color=AppTheme.colors.text)
                        if(job.total!=null) TaskProgress(job.succeeded+job.failed+job.cancelled,job.total)
                    }
                    row.timestamp?.let {Text(taskTimestamp(it),color=AppTheme.colors.secondary,style=MaterialTheme.typography.bodySmall)}
                    if(row.scan==null) SettingsNavigationRow("查看详情",{detail=row})
                }
            }
            item {
                if(result?.items?.isEmpty()==true && error==null) Text("没有符合条件的任务",color=AppTheme.colors.secondary)
                result?.let {page ->
                    Text("共 ${page.total} 个任务 · 第 ${page.page} / ${page.totalPages.coerceAtLeast(1)} 页",color=AppTheme.colors.secondary)
                    if(page.totalPages>1) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {GlassSettingsAction("上一页",{requestedPage=page.page-1;result=null},enabled=!loading && !invalidSnapshot && page.page>1)}
                        Box(Modifier.weight(1f)) {GlassSettingsAction("下一页",{requestedPage=page.page+1;result=null},enabled=!loading && !invalidSnapshot && page.page<page.totalPages)}
                    }
                }
            }
        }
    }
    scanFailure?.let {(batch,kind) -> JobHistory(server,kind,{scanFailure=null},parentJobId=batch,state="FAILED")}
    detail?.let {row -> when {
        row.ai!=null -> AiTaskDetail(server,row.ai,{detail=null})
        row.person!=null -> PersonRunScreen(server,row.person.getString("id"),allowCancel=false,onClose={detail=null})
        row.job!=null -> JobHistory(server,row.job.kind,{detail=null},cohort=row.cohort)
    } }
}
@Composable private fun TaskProgress(processed: Long, total: Long) {
    val progress by animateFloatAsState(if (total > 0) (processed.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f, tween(350), label = "task-progress")
    Text("$processed / $total", color = AppTheme.colors.secondary)
    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
}
@Composable private fun AiTaskDetail(server: PhotoTubeServer, task: AiTask, onClose: () -> Unit) {
    val repository = remember(server) { AlbumAiRepository(server) }
    var run by remember { mutableStateOf(task.run) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var failuresOpen by remember {mutableStateOf(false)}
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(retry) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        try { do { run = repository.detail(task.run.id); error = null; if (!run.polling) break; delay(3000) } while (true) }
        catch (cancel: CancellationException) { throw cancel } catch (problem: Exception) { error = problem.message }
    } }
    ManagementPage("任务详情", onClose) {
        Text(task.albumName, color = AppTheme.colors.text)
        ManagementGroup("AI 打标 · ${run.mediaScope.label}") {
            Text(aiStateLabel(run.state), color = AppTheme.colors.text)
            TaskProgress(run.processed, run.total)
            Text("模型请求 ${run.attempts} 次 · 缓存 ${run.cached} 项 · 最大批量 ${run.batchSize}", color = AppTheme.colors.secondary)
            (run.diagnostic?.optString("message") ?: run.error)?.let { SelectionContainer { Text(it, color = AppTheme.colors.text) } }
            run.report.forEach { report -> Text("${report.name} · ${report.count} 项", color = AppTheme.colors.text) }
        }
        error?.let { SelectionContainer { Text(it, color = AppTheme.colors.text) } }
        if(run.direct) SettingsNavigationRow("已记录的文件失败",{failuresOpen=true})
        GlassSettingsAction("刷新状态",{retry++})
    }
    if(failuresOpen) AiFailuresScreen(server,run.id) {failuresOpen=false}
}
@Composable private fun JobHistory(server: PhotoTubeServer, kind: String, onClose: () -> Unit, parentJobId: String? = null, state: String? = null, cohort:String?=null) {
    var selectedAsset by rememberConfigurationState(listOf(server,kind,parentJobId,state,cohort),enabled=!server.privateMedia) { mutableStateOf<String?>(null) }
    val repository = remember(server) { TasksRepository(server) }
    val flow = rememberConfigurationPaging(listOf(server, kind, parentJobId, state, cohort)) { Pager(PagingConfig(100, initialLoadSize = 100, maxSize = 500, enablePlaceholders = false)) { AlbumPagingSource { cursor -> repository.jobs(kind, cursor, parentJobId, state, cohort) } }.flow }
    val jobs = flow.collectAsLazyPagingItems()
    ManagementPage(taskKind(kind), onClose, scrollable = false) {
        Text(if (parentJobId != null) "仅显示本次相册扫描的失败子任务。" else if(cohort!=null) "显示这一轮后台处理的最新尝试。" else "按创建时间显示该类型的任务明细。", color = AppTheme.colors.secondary)
        GlassSettingsAction("刷新",jobs::refresh,enabled=jobs.loadState.refresh !is LoadState.Loading)
        LazyColumn(Modifier.weight(1f).testTag("job-history"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(jobs.itemCount, key = jobs.itemKey { it.getString("id") }) { index -> jobs[index]?.let { job ->
                ManagementGroup(aiStateLabel(job.getString("state"))) {
                    Text(taskTimestamp(job.getString("createdAt")), color = AppTheme.colors.secondary)
                    Text("尝试 ${job.getInt("attempts")} / ${job.getInt("maxAttempts")}", color = AppTheme.colors.secondary)
                    job.nullString("assetId")?.let {asset ->SettingsNavigationRow("查看文件",{selectedAsset=asset})}
                    val diagnostic=job.optJSONObject("diagnostic")
                    diagnostic?.let {SelectionContainer {Text(it.getString("message"),color=AppTheme.colors.text)}
                        Text("${it.getString("stage")} · ${it.getString("code")}",color=AppTheme.colors.secondary)}
                    if(diagnostic==null) job.nullString("error")?.let {message -> SelectionContainer {Text(message,color=AppTheme.colors.text)} }

                }
            } }
            if (jobs.loadState.refresh is LoadState.Loading || jobs.loadState.append is LoadState.Loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            val error = (jobs.loadState.refresh as? LoadState.Error) ?: (jobs.loadState.append as? LoadState.Error)
            if (error != null) item { Text(error.error.message ?: "读取失败"); GlassSettingsAction("重试",jobs::retry) }
            if (jobs.loadState.refresh is LoadState.NotLoading && jobs.itemCount == 0) item { Text("没有任务记录", color = AppTheme.colors.secondary) }
        }
    }
    selectedAsset?.let { JobAssetDetails(server,it) {selectedAsset=null} }
}
internal fun taskKind(kind: String) = when (kind) {
    "SCAN_LIBRARY" -> "扫描媒体库"; "EXTRACT_METADATA" -> "读取媒体信息"; "GENERATE_THUMBNAIL" -> "生成缩略图"
    "TRANSCODE_VIDEO" -> "视频转码"; "AI_INDEX" -> "AI 索引"; "TAG_SCAN" -> "标签处理"; "DERIVATIVE_PRUNE" -> "派生文件清理"
    "PERSON_EXTRACTION" -> "人物提取"; "ALBUM_PATH_SYNC" -> "相册目录同步"; "XMP_EXPORT" -> "XMP 导出"; else -> kind
}

@Composable
private fun ScanStageContent(stage: ScanStage) {
    Text(taskKind(stage.kind), color = AppTheme.colors.text, style = MaterialTheme.typography.titleSmall)
    Text("等待 ${stage.pending} · 进行中 ${stage.running} · 暂停 ${stage.paused}", color = AppTheme.colors.secondary)
    Text("成功 ${stage.succeeded} · 失败 ${stage.failed} · 已取消 ${stage.cancelled}", color = AppTheme.colors.secondary)
    if (stage.queuePaused) Text("此类型的全局队列已暂停", color = AppTheme.colors.secondary)
    if (stage.upstreamOpen || stage.total == null) {
        Text(if (stage.stage == "THUMBNAIL") "等待扫描或照片信息处理，数量尚未确定" else "等待扫描，数量尚未确定", color = AppTheme.colors.secondary)
    } else if (stage.stage != "SCAN") {
        if (stage.total > 0) TaskProgress(stage.succeeded + stage.failed + stage.cancelled, stage.total)
        else Text("本阶段无待处理内容", color = AppTheme.colors.secondary)
    }
    stage.error?.let { SelectionContainer { Text(it, color = AppTheme.colors.text) } }
}
