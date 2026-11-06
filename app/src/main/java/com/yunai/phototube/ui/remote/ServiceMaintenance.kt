package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.GlassSettingsAction
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.state.rememberConfigurationState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

@Composable
internal fun ProcessingSettingsScreen(repository: SystemRepository, onClose: () -> Unit) {
    var metadata by rememberSaveable { mutableStateOf("") }
    var background by rememberSaveable { mutableStateOf("") }
    var original by rememberConfigurationState(repository) { mutableStateOf<Pair<Int,Int>?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(revision) {
        if(revision==0 && original!=null) return@LaunchedEffect
        busy=true;message=null
        try { val value=repository.processing();original=value.getInt("metadataWorkers") to value.getInt("backgroundWorkers")
            metadata=original!!.first.toString();background=original!!.second.toString()
        } catch(c:CancellationException) {throw c} catch(e:Exception) {message=e.message} finally {busy=false}
    }
    val values=metadata.toIntOrNull() to background.toIntOrNull()
    ManagementPage("后台处理并发",onClose,dismissEnabled=!busy,compactHeader=true) {
        Text("调整整个服务的处理速度，所有设备共享。AI 并发在供应商配置中单独设置。",color=AppTheme.colors.secondary)
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(original!=null) ManagementGroup("工作线程") {
            GlassTextField(metadata,{metadata=it},"媒体信息处理",enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            GlassTextField(background,{background=it},"后台处理",enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            Text("保存范围为 1–8。当前部署值若更高，会如实显示；保存前需主动选择新值。",color=AppTheme.colors.secondary)
            GlassSettingsAction("保存",{busy=true;message=null;scope.launch {
                try {val value=repository.saveProcessing(values.first!!,values.second!!)
                    original=value.getInt("metadataWorkers") to value.getInt("backgroundWorkers")
                    metadata=original!!.first.toString();background=original!!.second.toString();message="已保存，不会自动启动或重试任务。"
                } catch(c:CancellationException) {throw c} catch(e:Exception) {message=e.message} finally {busy=false}
            }},enabled=!busy && values.first in 1..8 && values.second in 1..8 && values!=original)
        }
        message?.let {Text(it,color=AppTheme.colors.text)}
        GlassSettingsAction("重新读取",{revision++},enabled=!busy)
    }
}

@Composable
internal fun AccelerationScreen(repository:SystemRepository,onClose:()->Unit) {
    var result by rememberConfigurationState(repository) {mutableStateOf<JSONObject?>(null)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    ManagementPage("视频硬件加速",onClose,compactHeader=true) {
        Text("检测服务器的视频解码能力。检测可能需要约 20 秒，短时间重复检测会复用服务端结果。",color=AppTheme.colors.secondary)
        GlassSettingsAction(if(busy) "正在检测…" else "检测服务器",{busy=true;result=null;error=null;scope.launch {
            try {result=repository.checkAcceleration()} catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}
        }},enabled=!busy)
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let {Text(it,color=AppTheme.colors.text)}
        result?.let {value -> ManagementGroup(when(value.getString("state")) {
            "AVAILABLE"->"测试通过";"DISABLED"->"部署已关闭";"DEVICE_MISSING"->"未找到设备";"PERMISSION_DENIED"->"设备权限不足"
            "DRIVER_UNAVAILABLE"->"驱动不可用";else->"解码测试失败"
        }) {
            Text(value.getString("message"),color=AppTheme.colors.text)
            Text("检测于 ${taskTimestamp(value.getString("checkedAt"))}",color=AppTheme.colors.secondary)
            Text("模式：${if(value.getString("mode")=="AUTO") "自动" else "关闭"} · ${value.getString("device")}",color=AppTheme.colors.secondary)
            value.nullString("driver")?.let {Text("驱动：$it",color=AppTheme.colors.secondary)}
            value.nullString("testCodec")?.let {Text("测试编码：$it",color=AppTheme.colors.secondary)}
            if(value.getString("state")=="AVAILABLE") Text("通过仅代表这次样本可解码，不代表全部视频都能加速或当前正在使用 GPU。",color=AppTheme.colors.secondary)
        } }
    }
}

@Composable
internal fun BackupReportsScreen(repository:SystemRepository,onClose:()->Unit) {
    var records by remember {mutableStateOf<List<JSONObject>>(emptyList())}
    var report by remember {mutableStateOf<JSONObject?>(null)}
    var cursor by remember {mutableStateOf<String?>(null)}
    var invalidCursor by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    fun load(reset:Boolean) {if(busy) return;busy=true;error=null;scope.launch {
        try {val result=repository.backups(if(reset) null else cursor)
            val rows=result.getJSONArray("items");val page=(0 until rows.length()).map(rows::getJSONObject)
            if(!reset && result.nullString("nextCursor")!=null && result.nullString("nextCursor")==cursor) throw ServerError("INVALID_CURSOR","分页已失效，请刷新报告")
            records=if(reset) page else (records+page).distinctBy {it.getString("id")}
            report=result;cursor=result.nullString("nextCursor");invalidCursor=false
        } catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message;invalidCursor=e is ServerError && e.code=="INVALID_CURSOR"} finally {busy=false}
    }}
    LaunchedEffect(Unit) {load(true)}
    ManagementPage("备份报告",onClose,scrollable=false,compactHeader=true,overlay={scene -> ManagementRefreshAction(scene,!busy,compact=true) {load(true)}}) {
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {Text("这里只展示已登记的历史，不代表全部备份或当前可恢复性。",color=AppTheme.colors.secondary)}
            report?.let {value -> item {
                if(value.getString("availability")=="NOT_INITIALIZED") Text("备份报告尚未初始化，无法据此判断是否存在备份。",color=AppTheme.colors.text)
                value.nullString("checkedAt")?.let {Text("报告更新于 ${taskTimestamp(it)}",color=AppTheme.colors.secondary)}
                if(value.getBoolean("incomplete")) Text(if(value.getString("incompleteReason")=="CAPACITY_LIMIT") "登记容量已满，记录可能不全。" else "发现登记遗漏，记录可能不全。",color=AppTheme.colors.text)
            } }
            items(records,key={it.getString("id")}) {record -> ManagementGroup(record.getString("operationId")) {
                Text(when(record.getString("result")) {"SUCCEEDED"->"执行成功";"FAILED"->"执行失败";"INTERRUPTED"->"执行中断";else->"执行结果未知"},color=AppTheme.colors.text)
                Text(when(record.getString("artifactStatus")) {"PRESENT"->"观察到完整标记";"INCOMPLETE"->"标记不完整";"MISSING"->"未观察到产物";else->"产物状态未知"},color=AppTheme.colors.secondary)
                record.nullString("startedAt")?.let {Text("开始：${taskTimestamp(it)}",color=AppTheme.colors.secondary)}
                record.nullString("finishedAt")?.let {Text("结束：${taskTimestamp(it)}",color=AppTheme.colors.secondary)}
                record.nullString("artifactCheckedAt")?.let {Text("标记检查：${taskTimestamp(it)}",color=AppTheme.colors.secondary)}
                Text(when(record.getString("verification")) {"CREATION_VERIFIED"->"创建时已校验；未重新验证当前完整性。";"LEGACY_MARKER"->"旧备份标记，未验证当前完整性。";else->"没有校验记录。"},color=AppTheme.colors.secondary)
            } }
            item {
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let {Text(it,color=AppTheme.colors.text)}
                if(invalidCursor) GlassSettingsAction("刷新报告",{load(true)},enabled=!busy)
                else if(cursor!=null) GlassSettingsAction("加载更多",{load(false)},enabled=!busy)
                if(!busy && report!=null && records.isEmpty()) Text("没有已登记记录",color=AppTheme.colors.secondary)
            }
        }
    }
}

@Composable
internal fun RetryFailedScreen(repository:AlbumRepository,album:RemoteAlbum,onClose:()->Unit) {
    // Retry an uncertain request with the same identifier, including after rotation.
    var requestId by rememberSaveable(album.id) {mutableStateOf(UUID.randomUUID().toString())}
    var result by rememberConfigurationState(repository) {mutableStateOf<JSONObject?>(null)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    ManagementPage("重试失败文件",onClose,dismissEnabled=!busy,compactHeader=true) {
        Text(album.name,color=AppTheme.colors.secondary)
        Text("重试媒体信息与缩略图的失败任务。不会扫描新文件，也不会重跑 AI。",color=AppTheme.colors.secondary)
        result?.let {value -> ManagementGroup("已提交") {
            val total=value.getLong("metadataTasks")+value.getLong("thumbnailTasks")
            Text(if(total==0L) "当前没有需要重试的失败任务。" else "媒体信息 ${value.getLong("metadataTasks")} 个任务 · 缩略图 ${value.getLong("thumbnailTasks")} 个任务",color=AppTheme.colors.text)
            if(total>0) Text("可在任务中心查看进度；同一文件可能包含多个任务。",color=AppTheme.colors.secondary)
        } }
        error?.let {Text(it,color=AppTheme.colors.text)}
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        GlassSettingsAction(if(result!=null) "再次检查并重试" else if(error!=null) "重试本次请求" else "重试失败任务",{
            if(result!=null) {requestId=UUID.randomUUID().toString();result=null}
            busy=true;error=null;scope.launch {try {result=repository.retryFailed(album.id,requestId)} catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}}
        },enabled=!busy)
    }
}
