package com.yunai.phototube.ui.remote

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Add
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.ui.GlassActionMenu
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassStatusBadge
import com.yunai.phototube.ui.SettingsChevron
import com.yunai.phototube.ui.SettingsGroupCard
import com.yunai.phototube.ui.theme.cardBorderBrush
import com.yunai.phototube.ui.media.MediaIcon
import com.yunai.phototube.ui.media.MediaSymbol
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.yunai.phototube.ui.state.rememberConfigurationState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.paging.*
import androidx.paging.compose.*
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.media.RemoteMedia
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.GlassSettingsAction
import com.yunai.phototube.ui.SettingsNavigationRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TagsScreen(server: PhotoTubeServer, onClose: () -> Unit, onChanged: () -> Unit = {}, onPick: ((RemoteTag) -> Unit)? = null) {
    val repository = remember(server) { TagRepository(server) }
    val catalog = remember(server) { FilterCatalog(server) }
    var keyword by rememberSaveable(server) { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(keyword) { delay(300); query = keyword.trim() }
    val flow = remember(server, query) { Pager(PagingConfig(100, initialLoadSize = 100, maxSize = 500, enablePlaceholders = false)) { AlbumPagingSource { cursor -> catalog.tags(query, cursor) } }.flow }
    val tags = flow.collectAsLazyPagingItems()
    var editing by rememberSaveable(server) { mutableStateOf(false) }
    var cleanupOpen by rememberSaveable(server) { mutableStateOf(false) }
    var rulesOpen by rememberSaveable(server) { mutableStateOf(false) }
    var target by rememberConfigurationState(server) { mutableStateOf<RemoteTag?>(null) }
    var browsing by rememberConfigurationState(server) { mutableStateOf<RemoteTag?>(null) }
    var name by rememberSaveable(server) { mutableStateOf("") }
    var deleting by remember { mutableStateOf<RemoteTag?>(null) }
    var savedTag by rememberConfigurationState(server) { mutableStateOf<RemoteTag?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listBackdrop = rememberLayerBackdrop()
    val title = if (onPick == null) "标签库" else "添加标签"
    val refreshState = rememberPullToRefreshState()
    val refreshing = tags.loadState.refresh is LoadState.Loading
    val canRefresh = !busy && !editing && deleting == null && !cleanupOpen && !rulesOpen && browsing == null
    val refreshOnResume by rememberUpdatedState { if (canRefresh) tags.refresh() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, server) {
        // Paging already performs the first load. Subsequent foreground entries may follow web/AI edits.
        var hasResumed = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (hasResumed) refreshOnResume()
                hasResumed = true
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    ManagementPage(title, onClose, dismissEnabled = !busy, scrollable = false, compactHeader = true, trailingActions = { scene ->
        ManagementIconButton(Icons.Rounded.Add, "新建标签", scene, { target = null; name = keyword.trim(); error = null; editing = true }, enabled = !busy)
    }, overlay = { scene ->
        if(editing) com.yunai.phototube.ui.GlassConfirmation(scene,
            title=if(target==null) "新建标签" else "重命名标签", message="", confirmLabel="保存标签",
            busy=busy, confirmEnabled=name.trim().length in 1..120, closeOnConfirm=false, closeRequested=savedTag!=null,
            onDismiss={
                editing=false
                val completed=savedTag
                savedTag=null
                if(completed!=null && onPick!=null && target==null) onPick(completed)
            }, details={enabled ->
                com.yunai.phototube.ui.GlassTextField(name,{name=it},"标签名称",enabled=enabled)
                error?.let { Text(it,color=AppTheme.colors.text) }
            }, onConfirm={
                if(!busy) {
                    busy=true;error=null
                    scope.launch {
                        try {
                            val tag=target?.let {repository.rename(it.id,name)} ?: repository.create(name)
                            savedTag=tag;tags.refresh();onChanged()
                        } catch(cancel:CancellationException) {throw cancel}
                        catch(problem:Exception) {error=problem.message}
                        finally {busy=false}
                    }
                }
            })
        deleting?.let { tag -> com.yunai.phototube.ui.GlassConfirmation(scene,
            title = "删除“${tag.name}”？",
            message = "仅移除关联，不删照片（当前 ${tag.count} 项）。",
            confirmLabel = "确认删除标签", destructive = true, onDismiss = { deleting = null }, onConfirm = {
                deleting = null; busy = true; error = null
                scope.launch {
                    try { repository.delete(tag.id); tags.refresh(); onChanged() }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (problem: Exception) { error = problem.message }
                    finally { busy = false }
                }
            })
        }
    }) {
        Box(Modifier.fillMaxWidth().weight(1f).pullToRefresh(
            isRefreshing=refreshing,state=refreshState,enabled=canRefresh,
            onRefresh={if(!refreshing) tags.refresh()})) {
        LazyColumn(Modifier.fillMaxSize().layerBackdrop(listBackdrop).testTag("tag-list"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item("heading") {
                GlassTextField(keyword, { if (it.length <= 120) keyword = it }, "搜索标签", leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) }, enabled = !busy)
            }
            if (busy) item("mutation-progress") { GlassInlineProgress() }
            error?.takeIf { !editing }?.let { message -> item("mutation-error") { GlassErrorBanner(message) } }
            items(tags.itemCount, key = tags.itemKey { it.id }) { index -> tags[index]?.let { tag ->
                var menuOpen by remember(tag.id) { mutableStateOf(false) }
                val rowShape = RoundedCornerShape(18.dp)
                Row(Modifier.fillMaxWidth().testTag("tag-row-${tag.id}").clip(rowShape)
                    .background(AppTheme.colors.group).border(0.5.dp, AppTheme.colors.cardBorderBrush(), rowShape), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f)
                        .testTag(if(onPick != null) "pick-tag-${tag.id}" else "browse-tag-${tag.id}")
                        .clickable(enabled=!busy,role=Role.Button) {if(onPick != null) onPick(tag) else browsing=tag}
                        .heightIn(min=58.dp).padding(horizontal=16.dp,vertical=10.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                            Text(tag.name,color=AppTheme.colors.text,fontSize=15.sp,fontWeight=FontWeight.Medium,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text("${tag.count} 项",color=AppTheme.colors.tertiary,fontSize=12.5.sp,style=TextStyle(fontFeatureSettings="tnum"))
                        }
                        if(onPick != null) Text("添加",color=AppTheme.colors.accent,fontSize=14.sp,fontWeight=FontWeight.Medium)
                        else SettingsChevron()
                    }
                    if(onPick == null) Box {
                        Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).testTag("tag-actions-${tag.id}")
                            .semantics {contentDescription="${tag.name}的更多操作"}
                            .clickable(enabled=!busy,role=Role.Button) {menuOpen=true},contentAlignment=Alignment.Center) {
                            MediaIcon(MediaSymbol.MORE,AppTheme.colors.secondary)
                        }
                        GlassActionMenu(menuOpen,{menuOpen=false},listBackdrop,listOf(
                            GlassMenuAction("重命名",enabled=!busy) {target=tag;name=tag.name;error=null;editing=true},
                            GlassMenuAction("删除标签",enabled=!busy,destructive=true) {deleting=tag}
                        ))
                    }
                }
            } }
            if (tags.loadState.append is LoadState.Loading) item { GlassInlineProgress() }
            val failure = (tags.loadState.refresh as? LoadState.Error) ?: (tags.loadState.append as? LoadState.Error)
            if (onPick == null) item("management") {
                SettingsGroupCard(title = "管理") {
                    SettingsNavigationRow("标签规则", { rulesOpen = true }, enabled = !busy)
                    GlassHairlineDivider()
                    SettingsNavigationRow("清理未使用标签", { cleanupOpen = true }, enabled = !busy)
                }
            }
            if (failure != null) item { GlassErrorBanner(failure.error.message ?: "读取失败", onRetry = tags::retry) }
            if (tags.loadState.refresh is LoadState.NotLoading && tags.itemCount == 0) item { GlassEmptyState("没有匹配的标签") }
        }
        PullToRefreshDefaults.Indicator(state=refreshState,isRefreshing=refreshing,
            modifier=Modifier.align(Alignment.TopCenter),containerColor=AppTheme.colors.group,color=AppTheme.colors.accent)
        }
    }
    if (cleanupOpen) UnusedTagsScreen(server, onChanged = { tags.refresh(); onChanged() }, onClose = { cleanupOpen = false; tags.refresh() })
    if (rulesOpen) TagRulesScreen(server, onChanged = { tags.refresh(); onChanged() }, onClose = { rulesOpen = false; tags.refresh() })
    browsing?.let { tag ->
        ScopedMediaGallery(server, WallFilters(tagsAll = setOf(tag.id)), tag.name,
            "不含归档与私密内容", "此标签下没有可浏览的照片或视频。", "tag-photos",
            onChanged = { tags.refresh(); onChanged() }, onClose = { browsing = null; tags.refresh() })
    }


}

@Composable
internal fun PhotoTagEditor(source: RemoteMedia, onChanged: () -> Unit, onClose: () -> Unit) {
    val repository = remember(source.server) { TagRepository(source.server) }
    var picking by rememberSaveable(source.asset.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshNeeded by rememberSaveable(source.asset.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun mutate(operation: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try {
                operation()
                refreshNeeded = true
                onChanged()
                source.detail = source.server.detail(source.asset.id)
                refreshNeeded = false
            } catch (cancel: CancellationException) { throw cancel }
            catch (problem: Exception) { error = (if (refreshNeeded) "操作已提交，刷新标签失败：" else "") + problem.message }
            finally { busy = false }
        }
    }
    ManagementPage("照片标签", onClose, dismissEnabled = !busy, compactHeader = true) {
        Text(source.asset.fileName, color = AppTheme.colors.tertiary, fontSize = 13.sp)
        if (busy) GlassInlineProgress()
        error?.let { GlassErrorBanner(it) }
        if (refreshNeeded) {
            GlassErrorBanner("变更已提交，请重新读取标签", retryLabel = "重新读取", onRetry = if (!busy) ({ mutate {} }) else null)
        }
        val current = photoTags(source.detail)
        if (current.isEmpty()) {
            GlassEmptyState("暂无标签")
        } else {
            SettingsGroupCard(title = "已添加") {
                current.forEachIndexed { idx, tag ->
                    key(tag.id) {
                        if (idx > 0) GlassHairlineDivider()
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tag.name, color = AppTheme.colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                val label = when (tag.source) { "MANUAL" -> "人工"; "AI" -> "AI"; "RULE" -> "规则"; else -> tag.source.ifBlank { "未知" } }
                                GlassStatusBadge(label, if (tag.source == "MANUAL") AppTheme.colors.accentSoft else AppTheme.colors.secondary)
                            }
                            GlassSecondaryButton("移除", { mutate { repository.detach(source.asset.id, tag.id) } }, Modifier.testTag("remove-photo-tag-${tag.id}"), enabled = !busy && !refreshNeeded, height = 32.dp, destructive = true)
                        }
                    }
                }
            }
        }
        GlassPrimaryButton("添加标签", { picking = true }, Modifier.fillMaxWidth(), enabled = !busy && !refreshNeeded)
        Text("移除自动标签后不会重新自动添加", color = AppTheme.colors.tertiary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
    if (picking) TagsScreen(source.server, onClose = { picking = false }, onPick = { tag -> picking = false; mutate { repository.attach(source.asset.id, tag.id) } })
}
