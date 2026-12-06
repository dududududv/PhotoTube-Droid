package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.yunai.phototube.data.AlbumPagingSource
import com.yunai.phototube.data.PeopleRepository
import com.yunai.phototube.data.RemotePerson
import com.yunai.phototube.ui.GlassConfirmation
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassOptionRow
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

/** Bounded picker preserving selections outside the current search/page. */
@Composable
internal fun PeoplePicker(
    repository: PeopleRepository,
    selected: Set<String>,
    enabled: Boolean,
    excluded: Set<String> = emptySet(),
    onPick: (RemotePerson) -> Unit,
) {
    var keyword by rememberSaveable { mutableStateOf("") }
    var query by remember { mutableStateOf(keyword.trim()) }
    LaunchedEffect(keyword) { delay(250); query = keyword.trim() }
    val flow = remember(repository, query) {
        Pager(PagingConfig(100, enablePlaceholders = false, maxSize = 500)) { AlbumPagingSource { repository.list(query, it) } }.flow
    }
    val rows = flow.collectAsLazyPagingItems()
    Column(Modifier.fillMaxSize()) {
        GlassTextField(
            keyword, { if (it.codePointCount(0, it.length) <= 120) keyword = it },
            label = "", placeholder = "搜索人物", enabled = enabled,
            leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
        )
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
            items(rows.itemCount, key = rows.itemKey { it.id }) { index ->
                rows[index]?.takeIf { it.id !in excluded }?.let { person ->
                    GlassOptionRow("${person.name} · ${person.countLabel}", person.id in selected, { onPick(person) }, enabled = enabled)
                }
            }
            item {
                val err = (rows.loadState.refresh as? LoadState.Error) ?: (rows.loadState.append as? LoadState.Error)
                if (err != null) GlassErrorBanner(err.error.message ?: "读取失败", onRetry = rows::retry)
                if (rows.loadState.refresh is LoadState.Loading || rows.loadState.append is LoadState.Loading) GlassInlineProgress()
                if (rows.loadState.refresh is LoadState.NotLoading && rows.itemCount == 0) GlassEmptyState("没有匹配的人物", icon = Icons.Outlined.Person)
            }
        }
    }
}

@Composable
internal fun MergePeopleScreen(repository: PeopleRepository, target: RemotePerson, onMerged: (RemotePerson) -> Unit, onClose: () -> Unit) {
    var sources by rememberConfigurationState(repository.server to target.id) { mutableStateOf<Map<String, RemotePerson>>(emptyMap()) }
    var requestId by rememberSaveable(target.id) { mutableStateOf(UUID.randomUUID().toString()) }
    var attempted by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<RemotePerson?>(null) }
    val scope = rememberCoroutineScope()

    ManagementPage(
        title = "合并人物",
        onClose = onClose,
        dismissEnabled = !busy,
        scrollable = false,
        compactHeader = true,
        overlay = { scene ->
            if (confirm) GlassConfirmation(
                scene,
                title = "合并到“${target.name}”？",
                message = "归入 ${sources.values.joinToString("、") { it.name }}，关联媒体去重合并且不可撤销。",
                confirmLabel = "确认合并",
                busy = busy,
                closeOnConfirm = false,
                closeRequested = result != null,
                onDismiss = { confirm = false; result?.let(onMerged) },
                details = { error?.let { Text(it, color = AppTheme.colors.destructive, fontSize = 13.sp) } },
                onConfirm = {
                    attempted = true; busy = true; error = null
                    scope.launch {
                        try { result = repository.merge(target.id, sources.keys, requestId) }
                        catch (c: CancellationException) { throw c }
                        catch (e: Exception) { error = e.message }
                        finally { busy = false }
                    }
                },
            )
        },
    ) {
        Text("保留：${target.name} · 已选 ${sources.size} / 50", color = AppTheme.colors.secondary, fontSize = 13.5.sp)
        if (attempted) Text("上次请求结果未确认，可重试同一次合并或返回刷新核对。", color = AppTheme.colors.warning, fontSize = 12.5.sp)
        Box(Modifier.weight(1f)) {
            PeoplePicker(repository, sources.keys, !busy && !attempted, setOf(target.id)) { person ->
                if (person.id in sources) sources = sources - person.id else if (sources.size < 50) sources = sources + (person.id to person)
                requestId = UUID.randomUUID().toString()
            }
        }
        GlassPrimaryButton(
            if (attempted) "重试合并" else "合并所选人物",
            { confirm = true },
            Modifier.fillMaxWidth(),
            enabled = !busy && sources.isNotEmpty(),
        )
    }
}
