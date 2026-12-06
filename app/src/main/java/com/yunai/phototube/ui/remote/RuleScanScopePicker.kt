package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.paging.*
import androidx.paging.compose.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.state.rememberConfigurationState
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassOptionRow
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassSegmentedControl
import com.yunai.phototube.ui.SettingsNavigationRow

@Composable
internal fun RuleScanScopePicker(server: PhotoTubeServer, onChanged: () -> Unit, onClose: () -> Unit) {
    var directoryMode by rememberConfigurationState(server, enabled = !server.privateMedia) { mutableStateOf(true) }
    var folder by rememberConfigurationState(server, enabled = !server.privateMedia) { mutableStateOf<LibraryFolder?>(null) }
    var from by rememberConfigurationState(server, enabled = !server.privateMedia) { mutableStateOf<String?>(null) }
    var to by rememberConfigurationState(server, enabled = !server.privateMedia) { mutableStateOf<String?>(null) }
    var pickingFolder by rememberConfigurationState(server, enabled = !server.privateMedia) { mutableStateOf(false) }
    var pickingDate by rememberConfigurationState(server, enabled = !server.privateMedia) { mutableStateOf<Boolean?>(null) }
    var target by rememberConfigurationState(server, enabled = !server.privateMedia) { mutableStateOf<RuleScanTarget?>(null) }
    val chosen = if(directoryMode) folder?.let { value -> runCatching {RuleScanTarget.Directory(requireNotNull(value.libraryId),value.path,value.name)}.getOrNull() }
        else if(from!=null && to!=null) runCatching {RuleScanTarget.TimeRange(from!!,to!!)}.getOrNull() else null
    ManagementPage("扫描范围",onClose,compactHeader=true) {
        GlassSegmentedControl(listOf(true to "目录", false to "拍摄时间"), directoryMode, { directoryMode = it })
        ManagementGroup(if(directoryMode) "已入库目录" else "拍摄日期范围") {
            if(directoryMode) {
                SettingsNavigationRow(folder?.path?.ifEmpty {folder!!.name} ?: "选择目录",{pickingFolder=true},value="含子目录")
                if(folder!=null && chosen==null) Text("请选择媒体库中的具体子目录",color=AppTheme.colors.warning,fontSize=12.5.sp)
            } else {
                SettingsNavigationRow("开始日期",{pickingDate=false},value=from?.let {taskTimestamp(it).substringBefore(' ')} ?: "请选择")
                SettingsNavigationRow("结束日期",{pickingDate=true},value=to?.let {taskTimestamp(it).substringBefore(' ')} ?: "请选择")
                if(from!=null && to!=null && chosen==null) Text("结束日期不能早于开始日期",color=AppTheme.colors.destructive,fontSize=12.5.sp)
            }
        }
        GlassPrimaryButton("继续核对范围",{target=chosen},Modifier.fillMaxWidth(),enabled=chosen!=null)
    }
    if(pickingFolder) IndexedFolderPicker(FilterCatalog(server),onClose={pickingFolder=false},onSelect={folder=it;pickingFolder=false})
    pickingDate?.let {end -> FilterDatePicker(if(end) to else from,end,onClose={pickingDate=null},onSelect={if(end) to=it else from=it;pickingDate=null})}
    target?.let {value -> key(value.bookmark) {RuleScanScreen(server,value,onChanged,onClose={target=null})} }
}

@Composable
internal fun ScanRulePicker(server: PhotoTubeServer, initial: Set<String>, onClose: () -> Unit, onSelect: (Set<String>) -> Unit) {
    var selected by rememberConfigurationState(server, enabled = !server.privateMedia) {mutableStateOf(initial.toSet())}
    val repository=remember(server) {TagRuleRepository(server)}
    val flow=remember(repository) {Pager(PagingConfig(100,initialLoadSize=100,maxSize=500,enablePlaceholders=false)) {AlbumPagingSource(repository::list)}.flow}
    val rules=flow.collectAsLazyPagingItems()
    ManagementPage("选择扫描规则",onClose,scrollable=false,compactHeader=true) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Text("已选 ${selected.size}/100 条",color=AppTheme.colors.tertiary,fontSize=13.sp)
            GlassSecondaryButton("全部已启用",{onSelect(emptySet())},height=34.dp)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(rules.itemCount,key=rules.itemKey {it.id}) {index -> rules[index]?.let {rule ->
                Column(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    GlassOptionRow(rule.name,rule.id in selected,{checked -> selected=if(checked) selected+rule.id else selected-rule.id},
                        enabled=rule.id in selected || rule.enabled && selected.size<100,
                        modifier=Modifier.semantics {contentDescription=rule.name})
                    Text(if(rule.enabled) rule.pattern else "已停用",color=AppTheme.colors.tertiary,fontSize=12.sp,modifier=Modifier.padding(horizontal=14.dp))
                }
            } }
            val error=(rules.loadState.refresh as? LoadState.Error) ?: (rules.loadState.append as? LoadState.Error)
            if(error!=null) item {GlassErrorBanner("规则读取失败", onRetry=rules::retry)}
            if(rules.loadState.refresh is LoadState.Loading || rules.loadState.append is LoadState.Loading) item {GlassInlineProgress()}
            if(rules.loadState.refresh is LoadState.NotLoading && rules.itemCount==0) item {GlassEmptyState("还没有标签规则")}
        }
        GlassPrimaryButton("使用所选规则",{onSelect(selected.toSet())},Modifier.fillMaxWidth(),enabled=selected.isNotEmpty())
    }
}
