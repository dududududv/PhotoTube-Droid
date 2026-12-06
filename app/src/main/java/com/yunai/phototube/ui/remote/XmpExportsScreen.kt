package com.yunai.phototube.ui.remote

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.state.rememberConfigurationPaging
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.*
import androidx.paging.compose.*
import com.yunai.phototube.data.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.cardBorderBrush
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassOptionRow
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassStatusBadge
import com.yunai.phototube.ui.SettingsGroupCard
import com.yunai.phototube.ui.SettingsKeyValueRow
import com.yunai.phototube.ui.SettingsNavigationRow
import kotlinx.coroutines.*

@Composable
internal fun XmpExportsScreen(server:PhotoTubeServer,onClose:()->Unit,initialLibraries:Set<String>?=null) {
    val repository=remember(server) {XmpRepository(server)}
    val flow=rememberConfigurationPaging(server, enabled = !server.privateMedia) {Pager(PagingConfig(100,initialLoadSize=100,maxSize=500,enablePlaceholders=false)) {AlbumPagingSource(repository::list)}.flow}
    val runs=flow.collectAsLazyPagingItems()
    var available by remember {mutableStateOf<Boolean?>(null)}
    var healthError by remember {mutableStateOf<String?>(null)}
    var retry by remember {mutableIntStateOf(0)}
    var selection by rememberConfigurationState(server, enabled = !server.privateMedia) {mutableStateOf(initialLibraries)}
    var privateExport by remember {mutableStateOf(false)}
    var picker by rememberConfigurationState(server, enabled = !server.privateMedia) {mutableStateOf(false)}
    var preview by remember {mutableStateOf<XmpPreview?>(null)}
    var detail by rememberConfigurationState(server, enabled = !server.privateMedia) {mutableStateOf<XmpRun?>(null)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(retry) {
        available=null;healthError=null
        try {val enabled=SystemRepository(server).health().getJSONObject("xmpExport").getBoolean("available");withContext(Dispatchers.Main.immediate) {available=enabled}}
        catch(cancel:CancellationException) {throw cancel}
        catch(problem:Exception) {healthError=problem.message}
    }
    ManagementPage("XMP 导出",onClose,dismissEnabled=!busy,scrollable=false,compactHeader=true,trailingActions={scene ->
        ManagementIconButton(Icons.Rounded.Refresh,"刷新历史",scene,runs::refresh,enabled=!busy)
    },overlay={scene ->
        preview?.let {estimate -> com.yunai.phototube.ui.GlassConfirmation(scene,title="确认创建导出？",
            message="预估 ${estimate.count} 张照片 · ${estimate.scope.libraries.orEmpty().size} 个媒体库。",
            confirmLabel="创建导出",confirmEnabled=estimate.scope.libraries.orEmpty().size in 1..100,
            onDismiss={preview=null},details={
                Text("预估于 ${taskTimestamp(estimate.at)} · 输出至服务端导出目录",color=AppTheme.colors.secondary,fontSize=12.5.sp)
                if(estimate.scope.includePrivate) Text("含私密元数据；锁定私密空间后后台任务仍会继续。",color=AppTheme.colors.warning,fontSize=12.5.sp)
                if(estimate.scope.libraries.orEmpty().size>100) Text("超过 100 个媒体库上限",color=AppTheme.colors.destructive,fontSize=12.5.sp)
            },onConfirm={
                preview=null;busy=true;error=null
                scope.launch {
                    try {val created=repository.create(estimate.scope);withContext(Dispatchers.Main.immediate) {detail=created;runs.refresh()}}
                    catch(cancel:CancellationException) {throw cancel}
                    catch(problem:Exception) {error="创建未确认：${problem.message}，请先核对历史";runs.refresh()}
                    finally {withContext(Dispatchers.Main.immediate) {busy=false}}
                }
            })
        }
    }) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("xmp-history"),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item("heading") {
                Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(if(server.privateMedia) "导出至服务端目录 · 含普通与私密照片" else "导出至服务端目录 · 不含私密照片",color=AppTheme.colors.tertiary,fontSize=12.5.sp)
                    if(available==false) GlassErrorBanner("服务器未配置导出存储，历史仍可查看", retryLabel="重新检查", onRetry=if(!busy) ({retry++}) else null)
                    healthError?.let {GlassErrorBanner(it, retryLabel="重试", onRetry=if(!busy) ({retry++}) else null)}
                    if(available==null && healthError==null) GlassInlineProgress()
                    SettingsGroupCard {
                        SettingsNavigationRow("媒体库范围",{picker=true},enabled=!busy,value=selection?.let {"${it.size} 个"} ?: "全部")
                        if(!server.privateMedia) {
                            GlassHairlineDivider()
                            SettingsNavigationRow("包含私密内容的导出…",{privateExport=true},enabled=available==true && !busy)
                        }
                    }
                    if(selection!=null) GlassSecondaryButton("恢复全部",{selection=null;preview=null},enabled=!busy,height=36.dp)
                    error?.let {GlassErrorBanner(it)}
                    if(busy) GlassInlineProgress()
                    GlassPrimaryButton("预估导出",{busy=true;error=null;scope.launch {
                        try {val estimate=repository.preview(XmpScope(selection,includePrivate=server.privateMedia));withContext(Dispatchers.Main.immediate) {preview=estimate}}
                        catch(cancel:CancellationException) {throw cancel}
                        catch(problem:Exception) {withContext(Dispatchers.Main.immediate) {error=problem.message}}
                        finally {withContext(Dispatchers.Main.immediate) {busy=false}}
                    }},Modifier.fillMaxWidth().testTag(if(server.privateMedia) "xmp-preview-private" else "xmp-preview-normal"),enabled=available==true && !busy)
                    Text("导出历史",color=AppTheme.colors.tertiary,fontSize=12.5.sp,modifier=Modifier.padding(start=14.dp,top=4.dp))
                }
            }
            items(runs.itemCount,key=runs.itemKey {it.id}) {index -> runs[index]?.let {run ->
                val shape = RoundedCornerShape(18.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(AppTheme.colors.group).border(0.5.dp,AppTheme.colors.cardBorderBrush(),shape).clickable(enabled=!busy) {detail=run}.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                        Row(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                            GlassStatusBadge(xmpState(run.state), if(run.state=="FAILED") AppTheme.colors.destructive else AppTheme.colors.accentSoft)
                            if(run.includePrivate) GlassStatusBadge("含私密", AppTheme.colors.warning)
                        }
                        Text(taskTimestamp(run.createdAt),color=AppTheme.colors.tertiary,fontSize=12.sp,style=TextStyle(fontFeatureSettings="tnum"))
                    }
                    Text("成功 ${run.succeeded} · 失败 ${run.failed} · ${run.libraries.size} 个媒体库",color=AppTheme.colors.secondary,fontSize=13.sp,style=TextStyle(fontFeatureSettings="tnum"))
                }
            } }
            if(runs.loadState.refresh is LoadState.Loading || runs.loadState.append is LoadState.Loading) item {GlassInlineProgress()}
            val failure=(runs.loadState.refresh as? LoadState.Error) ?: (runs.loadState.append as? LoadState.Error)
            if(failure!=null) item {GlassErrorBanner(failure.error.message ?: "加载失败", onRetry=if(!busy) runs::retry else null)}
            if(runs.loadState.refresh is LoadState.NotLoading && runs.itemCount==0) item {GlassEmptyState("暂无导出历史")}
        }
    }
    if(privateExport) PrivateAccessScreen(server,onClose={privateExport=false}) {isolated,_ -> XmpExportsScreen(isolated,onClose={privateExport=false;runs.refresh()},initialLibraries=selection)}
    if(picker) ExportLibraryPicker(FilterCatalog(server),selection.orEmpty(),retain = !server.privateMedia,onClose={picker=false}) {selection=it;preview=null;picker=false}
    detail?.let {run -> XmpRunDetail(repository,run,onClose={detail=null;runs.refresh()})}
}

@Composable
private fun ExportLibraryPicker(catalog:FilterCatalog,initial:Set<String>,retain:Boolean,onClose:()->Unit,onSelect:(Set<String>)->Unit) {
    var selected by rememberConfigurationState(catalog, enabled = retain) {mutableStateOf(initial)}
    val flow=remember {Pager(PagingConfig(100,initialLoadSize=100,enablePlaceholders=false)) {AlbumPagingSource {cursor -> catalog.folders(null,"",cursor)}}.flow}
    val libraries=flow.collectAsLazyPagingItems()
    ManagementPage("选择媒体库",onClose,scrollable=false) {
        Text("已选 ${selected.size}/100 个媒体库",color=AppTheme.colors.secondary)
        LazyColumn(Modifier.weight(1f)) {
            items(libraries.itemCount,key=libraries.itemKey {it.libraryId ?: it.path}) {index -> libraries[index]?.let {library -> library.libraryId?.let {id ->
                GlassOptionRow(library.name,id in selected,{checked -> selected=if(checked) selected+id else selected-id},
                    enabled=id in selected || selected.size<100,modifier=Modifier.padding(vertical=4.dp))
            } } }
            val error=(libraries.loadState.refresh as? LoadState.Error) ?: (libraries.loadState.append as? LoadState.Error)
            if(error!=null) item {GlassErrorBanner(error.error.message ?: "加载失败", onRetry=libraries::retry)}
            if(libraries.loadState.refresh is LoadState.Loading || libraries.loadState.append is LoadState.Loading) item {GlassInlineProgress()}
            if(libraries.loadState.refresh is LoadState.NotLoading && libraries.itemCount==0) item {GlassEmptyState("没有媒体库")}
        }
        GlassPrimaryButton("完成选择",{onSelect(selected)},Modifier.fillMaxWidth(),enabled=selected.isNotEmpty())
    }
}

@Composable
private fun XmpRunDetail(repository:XmpRepository,initial:XmpRun,onClose:()->Unit) {
    var run by remember {mutableStateOf(initial)}
    var error by remember {mutableStateOf<String?>(null)}
    var retry by remember {mutableIntStateOf(0)}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(initial.id,retry) {lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        var attempt=0
        do {
            try {val value=repository.detail(initial.id);withContext(Dispatchers.Main.immediate) {run=value;error=null}}
            catch(cancel:CancellationException) {throw cancel}
            catch(problem:Exception) {error=problem.message;break}
            if(!run.active) break
            delay(listOf(1000L,2000L,3000L,5000L)[attempt.coerceAtMost(3)]);attempt++
        } while(true)
    } }
    ManagementPage("导出详情",onClose,compactHeader=true,trailingActions={scene ->
        ManagementIconButton(Icons.Rounded.Refresh,"刷新状态",scene,{retry++})
    }) {
        ManagementGroup("状态") {
            GlassStatusBadge(xmpState(run.state), if(run.state=="FAILED") AppTheme.colors.destructive else AppTheme.colors.accentSoft)
            if(run.active) GlassInlineProgress()
            SettingsKeyValueRow("统计", "匹配 ${run.matched} · 成功 ${run.succeeded} · 失败 ${run.failed}")
            SettingsKeyValueRow("尝试次数", "${run.attempts} 次")
            SettingsKeyValueRow("范围", "${run.libraries.size} 个媒体库 · ${if(run.includePrivate) "含私密" else "不含私密"}")
            SettingsKeyValueRow("创建", taskTimestamp(run.createdAt))
            run.finishedAt?.let {SettingsKeyValueRow("结束", taskTimestamp(it))}
            run.error?.let {Text("错误代码：$it",color=AppTheme.colors.destructive,fontSize=13.sp)}
        }
        run.path?.let {path -> ManagementGroup("快照位置") {
            Text(path,color=AppTheme.colors.text,fontSize=13.5.sp)
            run.snapshotAt?.let {SettingsKeyValueRow("快照时间", taskTimestamp(it))}
            Text("保存在服务端导出目录（暂不支持下载）",color=AppTheme.colors.tertiary,fontSize=12.sp)
        } }
        error?.let {GlassErrorBanner(it, onRetry={retry++})}
    }
}
private fun xmpState(state:String)=when(state) {"PENDING"->"等待导出";"RUNNING"->"正在导出";"SUCCEEDED"->"导出完成";"PARTIAL"->"部分完成";"FAILED"->"导出失败";"CANCELLED"->"已取消";else->state}
