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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassStatusBadge
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.SettingsKeyValueRow
import com.yunai.phototube.ui.theme.LocalDarkTheme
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
    ManagementPage("后台处理并发",onClose,dismissEnabled=!busy,compactHeader=true,trailingActions={scene ->
        ManagementIconButton(Icons.Rounded.Refresh,"重新读取",scene,{revision++},enabled=!busy)
    }) {
        if(busy) GlassInlineProgress()
        if(original!=null) ManagementGroup("工作线程（保存范围 1–8）") {
            GlassTextField(metadata,{metadata=it},"媒体信息处理",enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            GlassTextField(background,{background=it},"后台处理",enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            Text("高于 8 的旧部署值会原样显示，保存需选 1–8",color=AppTheme.colors.tertiary,fontSize=12.sp)
            GlassPrimaryButton("保存",{busy=true;message=null;scope.launch {
                try {val value=repository.saveProcessing(values.first!!,values.second!!)
                    original=value.getInt("metadataWorkers") to value.getInt("backgroundWorkers")
                    metadata=original!!.first.toString();background=original!!.second.toString();message="已保存，不会自动重试任务"
                } catch(c:CancellationException) {throw c} catch(e:Exception) {message=e.message} finally {busy=false}
            }},Modifier.fillMaxWidth(),enabled=!busy && values.first in 1..8 && values.second in 1..8 && values!=original)
        }
        message?.let {Text(it,color=AppTheme.colors.secondary,fontSize=13.5.sp)}
    }
}

@Composable
internal fun AccelerationScreen(repository:SystemRepository,onClose:()->Unit) {
    var result by rememberConfigurationState(repository) {mutableStateOf<JSONObject?>(null)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val okGreen = if (LocalDarkTheme.current) Color(0xFF30D158) else Color(0xFF1F9D55)
    ManagementPage("视频硬件加速",onClose,compactHeader=true) {
        Text("检测约需 20 秒，短时间复用服务端结果",color=AppTheme.colors.tertiary,fontSize=12.5.sp)
        GlassPrimaryButton(if(busy) "正在检测…" else "检测服务器",{busy=true;result=null;error=null;scope.launch {
            try {result=repository.checkAcceleration()} catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}
        }},Modifier.fillMaxWidth(),enabled=!busy)
        if(busy) GlassInlineProgress()
        error?.let {GlassErrorBanner(it)}
        result?.let {value ->
            val st = value.getString("state")
            val label = when(st) {
                "AVAILABLE"->"测试通过";"DISABLED"->"部署已关闭";"DEVICE_MISSING"->"未找到设备";"PERMISSION_DENIED"->"设备权限不足"
                "DRIVER_UNAVAILABLE"->"驱动不可用";else->"解码测试失败"
            }
            ManagementGroup("检测结果") {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    GlassStatusBadge(label, if(st=="AVAILABLE") okGreen else AppTheme.colors.warning, showDot=true)
                    Text(taskTimestamp(value.getString("checkedAt")),color=AppTheme.colors.tertiary,fontSize=12.sp,style=TextStyle(fontFeatureSettings="tnum"))
                }
                Text(value.getString("message"),color=AppTheme.colors.text,fontSize=14.sp)
                SettingsKeyValueRow("模式", "${if(value.getString("mode")=="AUTO") "自动" else "关闭"} · ${value.getString("device")}")
                value.nullString("driver")?.let {SettingsKeyValueRow("驱动", it)}
                value.nullString("testCodec")?.let {SettingsKeyValueRow("测试编码", it)}
                if(st=="AVAILABLE") Text("仅代表本次样本可解码",color=AppTheme.colors.tertiary,fontSize=12.sp)
            }
        }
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
    ManagementPage("备份报告",onClose,scrollable=false,compactHeader=true,trailingActions={scene ->
        ManagementIconButton(Icons.Rounded.Refresh,"刷新",scene,{load(true)},enabled=!busy)
    }) {
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            report?.let {value -> item("meta") {
                Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    value.nullString("checkedAt")?.let {Text("更新于 ${taskTimestamp(it)} · 仅已登记历史",color=AppTheme.colors.tertiary,fontSize=12.5.sp,style=TextStyle(fontFeatureSettings="tnum"))}
                    if(value.getString("availability")=="NOT_INITIALIZED") GlassErrorBanner("备份报告尚未初始化")
                    if(value.getBoolean("incomplete")) GlassErrorBanner(if(value.getString("incompleteReason")=="CAPACITY_LIMIT") "登记容量已满，记录可能不全" else "发现登记遗漏，记录可能不全")
                }
            } }
            items(records,key={it.getString("id")}) {record -> ManagementGroup(record.getString("operationId")) {
                val res = record.getString("result")
                TaskStateBadge(res)
                SettingsKeyValueRow("产物标记", when(record.getString("artifactStatus")) {"PRESENT"->"完整";"INCOMPLETE"->"不完整";"MISSING"->"缺失";else->"未知"})
                record.nullString("startedAt")?.let {SettingsKeyValueRow("开始", taskTimestamp(it))}
                record.nullString("finishedAt")?.let {SettingsKeyValueRow("结束", taskTimestamp(it))}
                record.nullString("artifactCheckedAt")?.let {SettingsKeyValueRow("标记检查", taskTimestamp(it))}
                Text(when(record.getString("verification")) {"CREATION_VERIFIED"->"创建时已校验，未复验当前完整性";"LEGACY_MARKER"->"旧备份标记，未验证完整性";else->"无校验记录"},color=AppTheme.colors.tertiary,fontSize=12.sp)
            } }
            item("footer") {
                if(busy) GlassInlineProgress()
                error?.let {GlassErrorBanner(it, retryLabel=if(invalidCursor) "刷新报告" else "重试", onRetry=if(!busy) ({load(invalidCursor)}) else null)}
                if(!invalidCursor && cursor!=null) GlassSecondaryButton("加载更多",{load(false)},Modifier.fillMaxWidth(),enabled=!busy)
                if(!busy && report!=null && records.isEmpty()) GlassEmptyState("没有已登记记录")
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
        Text("${album.name} · 仅重试元数据与缩略图任务",color=AppTheme.colors.tertiary,fontSize=13.sp)
        result?.let {value -> ManagementGroup("已提交") {
            val total=value.getLong("metadataTasks")+value.getLong("thumbnailTasks")
            Text(if(total==0L) "当前无失败任务" else "元数据 ${value.getLong("metadataTasks")} · 缩略图 ${value.getLong("thumbnailTasks")}",color=AppTheme.colors.text,fontSize=14.5.sp,style=TextStyle(fontFeatureSettings="tnum"))
        } }
        error?.let {GlassErrorBanner(it)}
        if(busy) GlassInlineProgress()
        GlassPrimaryButton(if(result!=null) "再次检查并重试" else if(error!=null) "重试本次请求" else "重试失败任务",{
            if(result!=null) {requestId=UUID.randomUUID().toString();result=null}
            busy=true;error=null;scope.launch {try {result=repository.retryFailed(album.id,requestId)} catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}}
        },Modifier.fillMaxWidth(),enabled=!busy)
    }
}
