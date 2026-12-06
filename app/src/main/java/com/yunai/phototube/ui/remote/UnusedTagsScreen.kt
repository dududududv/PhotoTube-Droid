package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yunai.phototube.data.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassOptionRow
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassSettingsAction
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private class UnusedTagsState {
    var page by mutableStateOf<UnusedTagPage?>(null)
    var cursor by mutableStateOf<String?>(null)
    var selected by mutableStateOf<Map<Long, UnusedTag>>(emptyMap())
    var submitted by mutableStateOf<List<UnusedTag>>(emptyList())
    var result by mutableStateOf<UnusedTagResult?>(null)
    var uncertain by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

@Composable
internal fun UnusedTagsScreen(server: PhotoTubeServer, onChanged: () -> Unit, onClose: () -> Unit) {
    val state = rememberConfigurationState(server) { UnusedTagsState() }
    val repository = remember(server) { UnusedTagsRepository(server) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<List<UnusedTag>?>(null) }
    suspend fun load(cursor: String?, reset: Boolean = false) {
        busy = true; state.error = null; state.cursor = cursor
        try {
            val page = repository.preview(cursor)
            state.page = page; state.cursor = cursor
            if (reset) { state.selected = emptyMap(); state.uncertain = false }
        } catch (cancel: CancellationException) { throw cancel }
        catch (failure: Exception) { state.error = failure.message ?: "读取失败" }
        finally { busy = false }
    }
    LaunchedEffect(Unit) { if (state.page == null && !state.uncertain) load(null) }
    ManagementPage("清理未使用标签", onClose, dismissEnabled = !busy, scrollable = false, compactHeader = true, trailingActions = { scene ->
        ManagementIconButton(Icons.Rounded.Refresh, "刷新候选", scene, { scope.launch { load(null, reset = true) } }, enabled = !busy)
    }, overlay = { scene ->
        confirm?.let { snapshot -> com.yunai.phototube.ui.GlassConfirmation(scene,
            title = "清理 ${snapshot.size} 个标签？",
            message = "仅清理仍无引用的标签，已变化的会自动跳过。",
            confirmLabel = "确认清理", destructive = true, onDismiss = { confirm = null }, onConfirm = {
                confirm = null; busy = true; state.uncertain = true; state.error = null; state.result = null; state.submitted = snapshot
                scope.launch {
                    try {
                        state.result = repository.cleanup(snapshot)
                        state.selected = emptyMap(); state.uncertain = false; onChanged()
                        load(null)
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (failure: Exception) { state.error = failure.message ?: "清理结果未确认" }
                    finally { busy = false }
                }
            })
        }
    }) {
        LazyColumn(Modifier.weight(1f).testTag("unused-tags-list"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "可清理 ${state.page?.total ?: "—"} 个" + if (state.selected.isNotEmpty()) " · 已选 ${state.selected.size}（上限 500）" else "",
                        color = AppTheme.colors.secondary, fontSize = 13.5.sp, style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    if (busy) GlassInlineProgress()
                    state.error?.let {
                        GlassErrorBanner(
                            message = if (state.uncertain) "$it\n结果未确认，请刷新核对" else it,
                            retryLabel = if (state.uncertain) "刷新候选" else "重试当前页",
                            onRetry = if (!busy) ({ scope.launch { if (state.uncertain) load(null, reset = true) else load(state.cursor) } }) else null,
                        )
                    }
                    if (state.selected.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassSecondaryButton("取消选择", { state.selected = emptyMap() }, Modifier.weight(1f), enabled = !busy, height = 42.dp)
                            GlassPrimaryButton("清理 ${state.selected.size} 个", { confirm = state.selected.values.toList() }, Modifier.weight(1f), enabled = !busy && !state.uncertain, height = 42.dp, destructive = true)
                        }
                    }
                }
            }
            state.result?.let { result ->
                item { ManagementGroup("上次清理结果") {
                    Text("已清理 ${result.deleted.size} 个 · 跳过 ${result.skipped.size} 个", color = AppTheme.colors.text, fontSize = 14.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                    GlassSecondaryButton("收起结果", { state.result = null; state.submitted = emptyList() }, enabled = !busy, height = 36.dp)
                } }
                items(state.submitted, key = { "result-${it.id}" }) { tag ->
                    Text("${tag.name} · ${if (tag.id in result.deleted) "已清理" else "已跳过"}", color = AppTheme.colors.secondary)
                }
            }
            items(state.page?.items.orEmpty(), key = { it.id }) { tag ->
                GlassOptionRow(tag.name, tag.id in state.selected, { checked ->
                    state.selected = if (checked) state.selected + (tag.id to tag) else state.selected - tag.id
                }, enabled = !busy && !state.uncertain && (tag.id in state.selected || state.selected.size < 500),
                    modifier = Modifier.testTag("unused-tag-${tag.id}"))
            }
            item {
                if (state.page?.items?.isEmpty() == true) GlassEmptyState("没有可清理的标签")
                state.page?.cursor?.let { next -> GlassSecondaryButton("下一页", { scope.launch { load(next) } }, Modifier.fillMaxWidth(), enabled = !busy && !state.uncertain) }
            }
        }
    }

}
