package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.GlassChoiceChip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

internal fun albumPromptChanges(original: JSONObject, photo: String, video: String, gridSize: Int = original.optInt("videoAiGridSize", 3), allowed:List<String> = original.allowedTagNames()): JSONObject {
    require(gridSize in 3..5)
    require(photo.trim().length <= 4000 && video.trim().length <= 4000)
    validateAllowedTags(allowed)
    return JSONObject().apply {
        if(allowed!=original.allowedTagNames()) put("aiAllowedTags",org.json.JSONArray(allowed))
        if (gridSize != original.optInt("videoAiGridSize", 3)) put("videoAiGridSize", gridSize)
        if (photo.trim() != original.nullString("aiPrompt").orEmpty()) put("aiPrompt", photo.trim().ifEmpty { null } ?: JSONObject.NULL)
        if (video.trim() != original.nullString("videoAiPrompt").orEmpty()) put("videoAiPrompt", video.trim().ifEmpty { null } ?: JSONObject.NULL)
    }
}

@Composable
internal fun AlbumPrompts(repository: AlbumRepository, album: RemoteAlbum, onSaved: (RemoteAlbum) -> Unit, onClose: () -> Unit) {
    var photo by rememberSaveable(repository.server, album.id) { mutableStateOf(album.raw.nullString("aiPrompt").orEmpty()) }
    var video by rememberSaveable(repository.server, album.id) { mutableStateOf(album.raw.nullString("videoAiPrompt").orEmpty()) }
    var gridSize by rememberSaveable(repository.server, album.id) { mutableIntStateOf(album.raw.optInt("videoAiGridSize", 3)) }
    var allowedText by rememberSaveable(repository.server,album.id) { mutableStateOf(album.raw.allowedTagNames().joinToString("\n")) }
    var sampling by rememberSaveable(repository.server, album.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val allowed = runCatching {allowedTagLines(allowedText)}
    val valid = allowed.isSuccess && photo.trim().length <= 4000 && video.trim().length <= 4000
    val changed = valid && albumPromptChanges(album.raw, photo, video, gridSize,allowed.getOrThrow()).length() > 0
    ManagementPage("AI 提示词", onClose, dismissEnabled = !busy, compactHeader = true) {
        Text("${album.name} · 留空恢复默认，仅影响新任务", color = AppTheme.colors.tertiary, fontSize = 12.5.sp)
        ManagementGroup("照片提示词") {
            GlassTextField(photo, { photo = it }, "照片提示词内容", enabled = !busy, singleLine = false, minLines = 3, maxLines = 8,
                supportingText = { Text("${photo.trim().length}/4000") }, isError = photo.trim().length > 4000, modifier = Modifier.fillMaxWidth().testTag("photo-ai-prompt"))
        }
        ManagementGroup("视频提示词") {
            GlassTextField(video, { video = it }, "视频提示词内容", enabled = !busy, singleLine = false, minLines = 3, maxLines = 8,
                supportingText = { Text("${video.trim().length}/4000") }, isError = video.trim().length > 4000, modifier = Modifier.fillMaxWidth().testTag("video-ai-prompt"))
        }
        ManagementGroup("允许的 AI 标签") {
            GlassTextField(allowedText,{allowedText=it},"每行一个标签",enabled=!busy,singleLine=false,minLines=2,maxLines=6,isError=allowed.isFailure,modifier=Modifier.fillMaxWidth())
            Text("留空不限，逗号为名称字符，最多 100 个",color=AppTheme.colors.tertiary,fontSize=12.sp)
            allowed.exceptionOrNull()?.message?.let {Text(it,color=AppTheme.colors.destructive,fontSize=12.5.sp)}
        }
        ManagementGroup("视频拼图") {
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (3..5).forEach { size -> GlassChoiceChip("$size × $size · ${size * size} 帧", gridSize == size, { gridSize = size }, enabled = !busy) }
            }
        }
        error?.let { GlassErrorBanner(it) }
        if (busy) GlassInlineProgress()
        GlassPrimaryButton("保存提示词", { busy = true; error = null; scope.launch {
            try { onSaved(repository.update(album.id, albumPromptChanges(album.raw, photo, video, gridSize,allowed.getOrThrow()))) }
            catch (cancel: CancellationException) { throw cancel }
            catch (problem: Exception) { error = problem.message ?: "保存失败" }
            finally { busy = false }
        } }, Modifier.fillMaxWidth(), enabled = !busy && changed)
        GlassSecondaryButton("抽样调试当前草稿", { sampling = true }, Modifier.fillMaxWidth(), enabled = !busy && valid)
    }
    if (sampling) AlbumAiSampleScreen(repository.server, album, photo, video, gridSize, onClose = { sampling = false }, allowedTags=allowed.getOrDefault(emptyList()))
}
