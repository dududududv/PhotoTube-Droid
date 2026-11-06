package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.*
import androidx.paging.compose.*
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.*
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.UUID

private fun extractionDraft(config:JSONObject)=JSONObject().put("pattern",config.getString("pattern"))
    .put("nameGroup",config.getString("nameGroup")).put("identityGroup",config.getString("identityGroup")).put("provider",config.getString("provider"))
private class ExtractionState {
    var saved by mutableStateOf<JSONObject?>(null)
    var pattern by mutableStateOf("")
    var nameGroup by mutableStateOf("")
    var identityGroup by mutableStateOf("")
    var provider by mutableStateOf("FILENAME")
    var presets by mutableStateOf<List<JSONObject>>(emptyList())
    var preview by mutableStateOf<JSONObject?>(null)
    var previewDraft by mutableStateOf<String?>(null)
    var startRequest by mutableStateOf<String?>(null)
    var startMode by mutableStateOf("INCREMENTAL")
    fun draft()=JSONObject().put("pattern",pattern).put("nameGroup",nameGroup).put("identityGroup",identityGroup).put("provider",provider)
    fun assign(value:JSONObject) {pattern=value.getString("pattern");nameGroup=value.getString("nameGroup");identityGroup=value.getString("identityGroup");provider=value.getString("provider")}
}

@Composable
internal fun PersonExtractionScreen(server:PhotoTubeServer,album:RemoteAlbum,onClose:()->Unit) {
    val repository=remember(server) {PeopleRepository(server)}
    val state=rememberConfigurationState(server to album.id) {ExtractionState()}
    var load by remember {mutableIntStateOf(0)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var conflict by remember {mutableStateOf(false)}
    var confirmReload by remember {mutableStateOf(false)}
    var confirmStart by remember {mutableStateOf(false)}
    var history by remember {mutableStateOf(false)}
    var runId by rememberSaveable {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val draft=state.draft()
    val dirty=state.saved?.let {extractionDraft(it).toString()!=draft.toString()} ?: true
    val valid=state.pattern.length in 1..2048 && state.nameGroup.length in 1..64 && state.identityGroup.length<=64 && (state.provider!="TWITTER" || state.identityGroup.isNotEmpty())
    fun read() {load++}
    LaunchedEffect(load) {
        if(load==0 && state.saved!=null) return@LaunchedEffect
        busy=true;error=null
        try {val config=repository.config(album.id);state.saved=config;state.assign(config);state.startRequest=null;state.preview=null;conflict=false
            state.presets=repository.presets()
        } catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}
    }
    fun start() {
        if(state.startRequest==null) state.startRequest=UUID.randomUUID().toString()
        busy=true;error=null;scope.launch {
            try {runId=repository.start(album.id,state.startMode,state.saved!!.getLong("version"),state.startRequest!!).getString("id");state.startRequest=null;confirmStart=false}
            catch(c:CancellationException) {throw c} catch(e:Exception) {
                error=e.message
                if(e is ServerError && e.httpStatus==409) {conflict=true;state.startRequest=null;confirmStart=false}
            } finally {busy=false}
        }
    }
    ManagementPage("文件名提取人物",onClose,dismissEnabled=!busy,compactHeader=true,overlay={scene ->
        if(confirmReload) GlassConfirmation(scene,title="重新读取配置？",message="将放弃当前未保存的草稿并读取服务器配置。",confirmLabel="重新读取",onDismiss={confirmReload=false},onConfirm={confirmReload=false;read()})
        if(confirmStart) GlassConfirmation(scene,title=if(state.startMode=="FULL") "重新提取全部媒体？" else "提取尚未处理的媒体？",
            message=if(state.startMode=="FULL") "按已保存规则重新计算本相册的文件名来源；保留人工关系与其他相册来源。" else "仅处理本相册尚未提取的照片与视频；之前未匹配的媒体也属于已处理。不会扫描新文件或调用 AI。",
            confirmLabel=if(state.startRequest==null) "开始提取" else "重试本次请求",busy=busy,closeOnConfirm=false,onDismiss={confirmStart=false},details={error?.let {Text(it,color=AppTheme.colors.text)}},onConfirm=::start)
    }) {
        Text(album.name,color=AppTheme.colors.secondary)
        Text("从文件名提取姓名与来源身份，不进行人脸识别，也不调用 AI。",color=AppTheme.colors.secondary)
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let {Text(it,color=AppTheme.colors.text)}
        if(conflict) Text("服务器配置已变更。草稿已保留，请重新读取后核对再保存。",color=AppTheme.colors.text)
        val editable=!busy && state.startRequest==null
        if(state.saved!=null) {
            ManagementGroup("提取规则") {
                state.presets.forEach {preset ->
                    SettingsNavigationRow(preset.getString("name"),{state.assign(preset.getJSONObject("config"));state.preview=null},enabled=editable)
                }
                state.presets.firstOrNull {extractionDraft(it.getJSONObject("config")).toString()==draft.toString()}?.let {preset ->
                    Text(preset.getString("description"),color=AppTheme.colors.secondary)
                    Text("${preset.getString("exampleFileName")} → ${preset.getString("exampleName")}",color=AppTheme.colors.secondary)
                }
                GlassTextField(state.pattern,{state.pattern=it},"文件名规则（RE2）",singleLine=false,minLines=2,maxLines=5,enabled=editable)
                GlassTextField(state.nameGroup,{state.nameGroup=it},"姓名捕获组",enabled=editable)
                GlassTextField(state.identityGroup,{state.identityGroup=it},"身份捕获组",enabled=editable)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    GlassChoiceChip("Twitter",state.provider=="TWITTER",{state.provider="TWITTER"},enabled=editable)
                    GlassChoiceChip("文件名",state.provider=="FILENAME",{state.provider="FILENAME"},enabled=editable)
                }
                GlassSettingsAction("预览当前草稿",{busy=true;error=null;val frozen=state.draft();scope.launch {
                    try {state.preview=repository.preview(album.id,frozen);state.previewDraft=frozen.toString()}
                    catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}
                }},enabled=editable && valid)
                GlassSettingsAction("保存规则",{busy=true;error=null;scope.launch {
                    try {val saved=repository.saveConfig(album.id,state.draft(),state.saved!!.getLong("version"));state.saved=saved;state.assign(saved);conflict=false}
                    catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message;conflict=e is ServerError && e.httpStatus==409} finally {busy=false}
                }},enabled=editable && valid && !conflict && (dirty || state.saved!!.getLong("version")==0L))
            }
            state.preview?.let {value -> ManagementGroup("样本预览") {
                Text("仅 ${value.getInt("sampleCount")} 项样本：匹配 ${value.getInt("matchedCount")} · 跳过 ${value.getInt("skippedCount")}",color=AppTheme.colors.secondary)
                if(state.previewDraft!=draft.toString()) Text("草稿已修改，下方仍是上一次预览。",color=AppTheme.colors.secondary)
                val rows=value.getJSONArray("items")
                for(i in 0 until rows.length()) {val row=rows.getJSONObject(i)
                    Text(row.getString("fileName"),color=AppTheme.colors.text,style=MaterialTheme.typography.bodySmall)
                    Text(when(row.getString("status")) {"MATCHED"->row.optString("name");"INVALID_NAME"->"提取姓名无效，跳过";else->"未匹配"},color=AppTheme.colors.secondary)
                }
            } }
            ManagementGroup("执行") {
                if(dirty) Text("先保存草稿，任务会使用已保存的配置。",color=AppTheme.colors.secondary)
                if(state.startRequest!=null) Text("请求结果尚未确认，重试会沿用同一次请求。",color=AppTheme.colors.secondary)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    GlassChoiceChip("尚未处理",state.startMode=="INCREMENTAL",{state.startMode="INCREMENTAL"},enabled=editable)
                    GlassChoiceChip("全部重跑",state.startMode=="FULL",{state.startMode="FULL"},enabled=editable)
                }
                GlassSettingsAction(if(state.startRequest==null) "开始提取" else "重试本次请求",{confirmStart=true},enabled=!busy && !dirty && !conflict && state.saved!!.getLong("version")>0)
                SettingsNavigationRow("提取历史",{history=true},enabled=!busy)
            }
        }
        GlassSettingsAction("重新读取配置",{if(dirty && state.saved!=null) confirmReload=true else read()},enabled=!busy && state.startRequest==null)
    }
    if(history) PersonRunHistory(repository,album.id) {history=false}
    runId?.let {PersonRunScreen(server,it,allowCancel=true,onClose={runId=null})}
}

@Composable
internal fun PersonRunContent(run:JSONObject) {
    Text("${if(run.getString("mode")=="FULL") "全部重跑" else "增量提取"} · ${aiStateLabel(run.getString("state"))}",color=AppTheme.colors.text)
    val processed=run.getLong("processedAssets")
    val total=if(run.isNull("totalAssets")) null else run.getLong("totalAssets")
    Text(if(total==null) "已处理 $processed 项 · 总数待确定" else "已处理 $processed / $total 项",color=AppTheme.colors.secondary)
    if(total!=null && total>0) LinearProgressIndicator(progress={(processed.toDouble()/total).toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
    Text("匹配 ${run.getLong("matchedAssets")} · 跳过 ${run.getLong("skippedAssets")} · 失败 ${run.getLong("failedAssets")}",color=AppTheme.colors.secondary)
    run.nullString("error")?.let {Text(it,color=AppTheme.colors.text)}
}

@Composable
internal fun PersonRunScreen(server:PhotoTubeServer,id:String,allowCancel:Boolean,onClose:()->Unit) {
    val repository=remember(server) {PeopleRepository(server)}
    var run by remember {mutableStateOf<JSONObject?>(null)}
    var error by remember {mutableStateOf<String?>(null)}
    var retry by remember {mutableIntStateOf(0)}
    var busy by remember {mutableStateOf(false)}
    var confirm by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(id,retry,busy) {if(busy) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {do {run=repository.run(id);error=null;if(run!!.getString("state") !in setOf("PENDING","RUNNING")) break;delay(3000)} while(true)}
            catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message}
        }
    }
    ManagementPage("人物提取任务",onClose,compactHeader=true,overlay={scene ->
        if(confirm) GlassConfirmation(scene,title="取消提取？",message="已提交的结果会保留，不会回滚人工修改。",confirmLabel="取消任务",busy=busy,onDismiss={confirm=false},onConfirm={
            confirm=false;busy=true;scope.launch {try {run=repository.cancel(id)} catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}}
        })
    }) {
        run?.let {value ->ManagementGroup(value.getString("albumName")) {
            PersonRunContent(value)
            Text("配置版本 ${value.getLong("configVersion")} · ${taskTimestamp(value.getString("createdAt"))}",color=AppTheme.colors.secondary)
        } }
        error?.let {Text(it,color=AppTheme.colors.text)}
        GlassSettingsAction("刷新状态",{retry++},enabled=!busy)
        if(allowCancel && run?.getString("state") in setOf("PENDING","RUNNING")) GlassSettingsAction("取消任务",{confirm=true},enabled=!busy)
    }
}

@Composable
private fun PersonRunHistory(repository:PeopleRepository,albumId:String,onClose:()->Unit) {
    val flow=remember(repository,albumId) {Pager(PagingConfig(20,enablePlaceholders=false)) {AlbumPagingSource {repository.runs(albumId,it)}}.flow}
    val runs=flow.collectAsLazyPagingItems()
    var selected by rememberSaveable {mutableStateOf<String?>(null)}
    ManagementPage("提取历史",onClose,compactHeader=true,scrollable=false,overlay={scene ->ManagementRefreshAction(scene,runs.loadState.refresh !is LoadState.Loading,compact=true,onRefresh=runs::refresh)}) {
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            items(runs.itemCount,key=runs.itemKey {it.getString("id")}) {index ->runs[index]?.let {run ->ManagementGroup(taskTimestamp(run.getString("createdAt"))) {
                PersonRunContent(run);SettingsNavigationRow("查看任务",{selected=run.getString("id")})
            } } }
            item {
                val failure=(runs.loadState.refresh as? LoadState.Error) ?: (runs.loadState.append as? LoadState.Error)
                if(failure!=null) {Text(failure.error.message ?: "读取失败");GlassSettingsAction("重试",runs::retry)}
                if(runs.loadState.refresh is LoadState.Loading || runs.loadState.append is LoadState.Loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(runs.loadState.refresh is LoadState.NotLoading && runs.itemCount==0) Text("暂无提取任务",color=AppTheme.colors.secondary)
            }
        }
    }
    selected?.let {PersonRunScreen(repository.server,it,allowCancel=true,onClose={selected=null;runs.refresh()})}
}
