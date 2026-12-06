package com.yunai.phototube.ui.remote

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.state.rememberConfigurationPaging
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.paging.*
import androidx.paging.compose.*
import coil3.compose.AsyncImage
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.media.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.cardBorderBrush
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassStatusBadge
import com.yunai.phototube.ui.GlassSwitchRow
import com.yunai.phototube.ui.SettingsChevron
import com.yunai.phototube.ui.SettingsGroupCard
import kotlinx.coroutines.*

@Composable
internal fun DuplicatesScreen(server:PhotoTubeServer,onClose:()->Unit,onLibraryChanged:()->Unit={}) {
    val repository=remember(server) {DuplicatesRepository(server)}
    var includeReviewed by rememberConfigurationState(server, enabled = !server.privateMedia) {mutableStateOf(false)}
    var selected by rememberConfigurationState(server, enabled = !server.privateMedia) {mutableStateOf<DuplicateGroup?>(null)}
    val flow=rememberConfigurationPaging(server to includeReviewed, enabled = !server.privateMedia) {Pager(PagingConfig(100,initialLoadSize=100,maxSize=500,enablePlaceholders=false)) {AlbumPagingSource {cursor -> repository.groups(includeReviewed,cursor)}}.flow}
    val groups=flow.collectAsLazyPagingItems()
    val context=LocalContext.current
    ManagementPage(if(server.privateMedia) "私密重复照片" else "完全重复",onClose,scrollable=false,compactHeader=true,trailingActions={scene ->
        ManagementIconButton(Icons.Rounded.Refresh,"刷新",scene,groups::refresh,enabled=groups.loadState.refresh !is LoadState.Loading)
    }) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("duplicate-groups"),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item("heading") {
                Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    if(server.privateMedia) Text("仅比较私密空间内副本",color=AppTheme.colors.tertiary,fontSize=12.5.sp)
                    SettingsGroupCard { GlassSwitchRow("包括已保留的组",includeReviewed,{includeReviewed=it}) }
                }
            }
            items(groups.itemCount,key=groups.itemKey {it.hash}) {index -> groups[index]?.let {group ->
                val shape = RoundedCornerShape(18.dp)
                Row(Modifier.fillMaxWidth().clip(shape).background(AppTheme.colors.group).border(0.5.dp,AppTheme.colors.cardBorderBrush(),shape)
                    .clickable {selected=group}.testTag("duplicate-group-${group.hash}").padding(12.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    AsyncImage(repository.thumbnail(group),group.fileName,imageLoader=server.imageLoader,contentScale=ContentScale.Crop,modifier=Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(AppTheme.colors.subtle))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(group.fileName,maxLines=2,overflow=TextOverflow.Ellipsis,color=AppTheme.colors.text,fontSize=14.5.sp,fontWeight=FontWeight.Medium)
                        Text("${group.count} 份 · 可省 ${android.text.format.Formatter.formatFileSize(context,group.bytes)}",color=AppTheme.colors.tertiary,fontSize=12.5.sp,style=TextStyle(fontFeatureSettings="tnum"))
                        if(group.reviewedAt!=null) GlassStatusBadge("已保留全部副本",AppTheme.colors.secondary)
                    }
                    SettingsChevron()
                }
            } }
            if(groups.loadState.refresh is LoadState.Loading || groups.loadState.append is LoadState.Loading) item {GlassInlineProgress()}
            val error=(groups.loadState.refresh as? LoadState.Error) ?: (groups.loadState.append as? LoadState.Error)
            if(error!=null) item {GlassErrorBanner(error.error.message ?: "加载失败",onRetry=groups::retry)}
            if(groups.loadState.refresh is LoadState.NotLoading && groups.itemCount==0) item {GlassEmptyState(if(includeReviewed) "没有完全重复的文件" else "没有待处理的重复组")}
        }
    }
    selected?.let {group -> DuplicateMembers(repository,group,onChanged={groups.refresh()},onLibraryChanged=onLibraryChanged,onClose={selected=null;groups.refresh()})}
}

@Composable
private fun DuplicateMembers(repository:DuplicatesRepository,group:DuplicateGroup,onChanged:()->Unit,onLibraryChanged:()->Unit,onClose:()->Unit) {
    val flow=rememberConfigurationPaging(repository.server to group.hash, enabled = !repository.server.privateMedia) {Pager(PagingConfig(100,initialLoadSize=100,maxSize=500,enablePlaceholders=false)) {AlbumPagingSource {cursor -> repository.members(group.hash,cursor)}}.flow}
    val members=flow.collectAsLazyPagingItems()
    var reviewed by rememberConfigurationState(repository.server to group.hash, enabled = !repository.server.privateMedia) {mutableStateOf(group.reviewedAt!=null)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var viewer by rememberConfigurationState(repository.server to group.hash, enabled = !repository.server.privateMedia) {mutableStateOf<PagedViewerSession?>(null)}
    BindPagedViewer(viewer, members) { it }
    val scope=rememberCoroutineScope()
    ManagementPage("重复组",onClose,dismissEnabled=!busy,scrollable=false,compactHeader=true) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("duplicate-members"),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item("heading") {
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("最近变化 ${taskTimestamp(group.changedAt)} · 保留仅关闭提醒",color=AppTheme.colors.tertiary,fontSize=12.5.sp,style=TextStyle(fontFeatureSettings="tnum"))
                    error?.let {GlassErrorBanner(it)}
                    if(busy) GlassInlineProgress()
                }
            }
            items(members.itemCount,key=members.itemKey {it.id}) {index -> (if(viewer!=null) members.peek(index) else members[index])?.let {asset ->
                val shape = RoundedCornerShape(18.dp)
                Row(Modifier.fillMaxWidth().clip(shape).background(AppTheme.colors.group).border(0.5.dp,AppTheme.colors.cardBorderBrush(),shape).clickable(enabled=!busy) {
                    viewer=PagedViewerSession.create(members,{it},repository.server,asset,emptyMap())
                }.testTag("duplicate-media-${asset.id}").padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    AsyncImage(repository.server.thumbnail(asset),asset.fileName,imageLoader=repository.server.imageLoader,contentScale=ContentScale.Crop,modifier=Modifier.size(60.dp).clip(RoundedCornerShape(11.dp)).background(AppTheme.colors.subtle))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                        Text(asset.fileName,color=AppTheme.colors.text,fontSize=14.5.sp,fontWeight=FontWeight.Medium,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Text(taskTimestamp(asset.takenAt),color=AppTheme.colors.tertiary,fontSize=12.5.sp,style=TextStyle(fontFeatureSettings="tnum"))
                    }
                    SettingsChevron()
                }
            } }
            if(members.loadState.refresh is LoadState.Loading || members.loadState.append is LoadState.Loading) item {GlassInlineProgress()}
            val loadError=(members.loadState.refresh as? LoadState.Error) ?: (members.loadState.append as? LoadState.Error)
            if(loadError!=null) item {GlassErrorBanner(loadError.error.message ?: "加载失败",onRetry=if(!busy) members::retry else null)}
            if(members.loadState.refresh is LoadState.NotLoading && members.itemCount==0) item {GlassEmptyState("此组已不足两项")}
        }
        val onToggleReview = {
            val keep=!reviewed;busy=true;error=null
            scope.launch {
                try {repository.review(group.hash,keep);withContext(Dispatchers.Main.immediate) {reviewed=keep;onChanged()}}
                catch(cancel:CancellationException) {throw cancel}
                catch(problem:Exception) {error=problem.message}
                finally {busy=false}
            }
            Unit
        }
        if (reviewed) GlassSecondaryButton("恢复重复提醒", onToggleReview, Modifier.fillMaxWidth(), enabled = !busy && members.itemCount > 0)
        else GlassPrimaryButton("保留全部副本", onToggleReview, Modifier.fillMaxWidth(), enabled = !busy && members.itemCount > 0)
    }
    viewer?.let {request -> PagedMediaViewer(request,onClose={viewer=null},onRemoteChanged={members.refresh();onChanged();onLibraryChanged()})}
}
