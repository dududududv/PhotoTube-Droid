package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.yunai.phototube.data.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassChoiceChip
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassStatusBadge
import com.yunai.phototube.ui.GlassTextField
import androidx.compose.foundation.selection.selectableGroup
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class SampleInput(val photo: String, val video: String, val grid: Int, val allowed:List<String>)

/** Diagnostics stay in route memory; previews and raw responses are never persisted. */
private class SampleDraft(photo: String, video: String, grid: Int, allowedTags:List<String>) : AutoCloseable {
    var allowedText by mutableStateOf(allowedTags.joinToString("\n"))
    var photo by mutableStateOf(photo)
    var video by mutableStateOf(video)
    var grid by mutableIntStateOf(grid)
    var size by mutableIntStateOf(10)
    var media by mutableStateOf(AiMediaScope.ALL)
    var samples by mutableStateOf<List<AiSample>>(emptyList())
    var results by mutableStateOf<List<AiSampleResult>>(emptyList())
    var message by mutableStateOf<String?>(null)
    var error by mutableStateOf<ServerError?>(null)
    var analyzedInput by mutableStateOf<SampleInput?>(null)
    override fun close() { samples = emptyList(); results = emptyList(); analyzedInput = null; error = null; photo = ""; video = "" }
}

@Composable
internal fun AlbumAiSampleScreen(server: PhotoTubeServer, album: RemoteAlbum, photo: String, video: String, grid: Int, onClose: () -> Unit, allowedTags:List<String> = album.raw.allowedTagNames()) {
    val draft = rememberConfigurationState(server to album.id) { SampleDraft(photo, video, grid,allowedTags) }
    val repository = remember(server) { AlbumAiSamples(server) }
    val scope = rememberCoroutineScope()
    var operation by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    fun select() {
        busy = true; draft.message = null; draft.error = null
        operation = scope.launch {
            try {
                val selected = repository.select(album.id, draft.size, draft.media)
                draft.samples = selected; draft.results = emptyList(); draft.analyzedInput = null; expanded = null
                if (selected.isEmpty()) draft.message = "相册中没有符合条件的可用媒体。"
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                draft.error = failure as? ServerError
                draft.message = failure.message ?: "抽样失败"
            }
            finally { busy = false }
        }
    }
    fun analyze() {
        // Freeze this run's input. Each batch is awaited before sending the next.
        val ids = draft.samples.map { it.id }
        val photoPrompt = draft.photo; val videoPrompt = draft.video; val gridSize = draft.grid
        val tags=allowedTagLines(draft.allowedText)
        busy = true; draft.results = emptyList(); draft.error = null; expanded = null
        draft.analyzedInput = SampleInput(photoPrompt, videoPrompt, gridSize,tags)
        draft.message = "分析进行中；若中断，请手动重试。已发生的供应商费用无法撤回。"
        operation = scope.launch {
            try {
                for (batch in ids.chunked(8)) {
                    draft.results = draft.results + repository.analyze(album.id, batch, photoPrompt, videoPrompt, gridSize,tags)
                }
                draft.message = "分析完成，结果仅供调试，未写入标签。"
            } catch (cancel: CancellationException) {
                draft.message = "分析已中断，保留已返回结果；不会自动重试。已发生的费用无法撤回。"
                throw cancel
            } catch (failure: Exception) {
                draft.error = failure as? ServerError
                draft.message = "后续分析已停止：${failure.message ?: "请求失败"}。请稍后手动重试。"
            } finally { busy = false }
        }
    }
    ManagementPage("抽样调试", onClose, scrollable = false, compactHeader = true, overlay={scene ->
        if(confirm) com.yunai.phototube.ui.GlassConfirmation(scene,title="分析 ${draft.samples.size} 项样本？",
            message="将调用 AI（可能计费），结果不写入标签。",
            confirmLabel="开始分析",onConfirm={confirm=false;analyze()},onDismiss={confirm=false})
    }) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("${album.name} · 仅供调试，不写入标签", color = AppTheme.colors.tertiary, fontSize = 12.5.sp) }
            item {
                ManagementGroup("选择样本") {
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 20, 30).forEach { size -> GlassChoiceChip("$size 项", draft.size == size, { draft.size = size }, enabled = !busy) }
                    }
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiMediaScope.entries.forEach { media -> GlassChoiceChip(media.label, draft.media == media, { draft.media = media }, enabled = !busy) }
                    }
                    GlassSecondaryButton(if (draft.samples.isEmpty()) "随机抽样" else "重新抽样", ::select, Modifier.fillMaxWidth(), enabled = !busy, height = 42.dp)
                    Text("已抽样 ${draft.samples.size} 项（抽样不调用模型）", color = AppTheme.colors.tertiary, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                }
            }
            item {
                ManagementGroup("调试草稿（不保存至相册）") {
                    GlassTextField(draft.photo, { draft.photo = it }, "照片提示词", singleLine = false, minLines = 2, maxLines = 5, enabled = !busy, isError = draft.photo.trim().length > 4000, modifier = Modifier.fillMaxWidth())
                    GlassTextField(draft.video, { draft.video = it }, "视频提示词", singleLine = false, minLines = 2, maxLines = 5, enabled = !busy, isError = draft.video.trim().length > 4000, modifier = Modifier.fillMaxWidth())
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (3..5).forEach { size -> GlassChoiceChip("$size × $size", draft.grid == size, { draft.grid = size }, enabled = !busy) }
                    }
                    GlassTextField(draft.allowedText,{draft.allowedText=it},"允许的 AI 标签（每行一个）",enabled=!busy,singleLine=false,minLines=2,maxLines=6,isError=runCatching {allowedTagLines(draft.allowedText)}.isFailure)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (busy) {
                        GlassInlineProgress()
                        GlassSecondaryButton("停止", { operation?.cancel() }, Modifier.fillMaxWidth(), destructive = true)
                    } else GlassPrimaryButton(if (draft.results.isEmpty()) "分析这批样本" else "同一批重新分析", { confirm = true }, Modifier.fillMaxWidth(),
                        enabled = runCatching {allowedTagLines(draft.allowedText)}.isSuccess && draft.samples.isNotEmpty() && draft.photo.trim().length <= 4000 && draft.video.trim().length <= 4000)
                    draft.error?.let { error ->
                        val logInfo = listOfNotNull(error.code, error.logId).joinToString(" · ")
                        GlassErrorBanner((draft.message ?: "请求失败") + if (error.httpStatus == 429) "\n请求已限流，请稍后重试" else "", logId = logInfo)
                    } ?: draft.message?.let { Text(it, color = AppTheme.colors.secondary, fontSize = 13.sp) }
                    draft.analyzedInput?.let { input ->
                        if (draft.results.isNotEmpty() && input != SampleInput(draft.photo, draft.video, draft.grid,runCatching {allowedTagLines(draft.allowedText)}.getOrDefault(emptyList()))) {
                            Text("草稿已修改，下方为上次分析结果", color = AppTheme.colors.warning, fontSize = 12.5.sp)
                        }
                    }
                    Text("已返回 ${draft.results.size} / ${draft.samples.size} 项", color = AppTheme.colors.tertiary, fontSize = 12.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                }
            }
            items(draft.samples, key = { it.id }) { sample ->
                val result = draft.results.firstOrNull { it.id == sample.id }
                ManagementGroup(sample.name) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        GlassStatusBadge(if (sample.kind == "VIDEO") "视频" else "照片", AppTheme.colors.secondary)
                        result?.let { Text("${it.elapsedMs} ms", color = AppTheme.colors.tertiary, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum")) }
                    }
                    if (result == null) Text("等待分析", color = AppTheme.colors.tertiary, fontSize = 13.sp)
                    else {
                        Text(result.error ?: result.labels.joinToString(" · ").ifEmpty { "未提取到标签" }, color = if (result.error != null) AppTheme.colors.destructive else AppTheme.colors.text, fontSize = 14.sp)
                        result.warning?.let {Text(it,color=AppTheme.colors.warning,fontSize=12.5.sp)}
                        result.diagnostic?.optString("message")?.let {Text(it,color=AppTheme.colors.secondary,fontSize=12.5.sp)}
                        GlassSecondaryButton(if (expanded == sample.id) "收起输入与响应" else "查看输入与原始响应", { expanded = if (expanded == sample.id) null else sample.id }, Modifier.fillMaxWidth(), height = 36.dp)
                        if (expanded == sample.id) {
                            result.preview?.let { preview ->
                                val request = ImageRequest.Builder(LocalContext.current).data(preview)
                                    .memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build()
                                AsyncImage(request, "模型实际输入", imageLoader = server.imageLoader, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(240.dp))
                            } ?: Text("未生成输入预览", color = AppTheme.colors.tertiary, fontSize = 12.5.sp)
                            SelectionContainer { Text(result.raw ?: "未收到原始响应", color = AppTheme.colors.secondary, fontSize = 12.5.sp) }
                        }
                    }
                }
            }
        }
    }
}
