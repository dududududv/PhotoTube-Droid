package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yunai.phototube.data.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.SettingsGroupCard
import com.yunai.phototube.ui.SettingsNavigationRow
import com.yunai.phototube.ui.theme.AppTheme

/** A local draft: browsing pickers or dismissing never changes the current query. */
@Composable
internal fun WallFilterEditor(server:PhotoTubeServer,initial:WallFilters,onApply:(WallFilters)->Unit,onClose:()->Unit) {
    var draft by remember {mutableStateOf(SmartFilterDraft(library=initial.libraryId,folder=initial.folderPath,
        takenFrom=initial.takenFrom,takenTo=initial.takenTo,all=initial.tagsAll,any=initial.tagsAny,exclude=initial.tagsExclude))}
    val catalog=remember(server) {FilterCatalog(server)}
    var folderOpen by remember {mutableStateOf(false)}
    var tagGroup by remember {mutableStateOf<String?>(null)}
    var dateField by remember {mutableStateOf<String?>(null)}
    val shortScreen = LocalConfiguration.current.screenHeightDp < 480
    val inlineActions = shortScreen || LocalDensity.current.fontScale > 1.3f
    val actions: @Composable () -> Unit = {
        draft.validationError()?.let {Text(it,color=AppTheme.colors.destructive,fontSize=13.sp)}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            GlassSecondaryButton("重置条件",{draft=SmartFilterDraft()},Modifier.weight(1f),height=44.dp)
            GlassPrimaryButton("应用筛选",{onApply(initial.copy(libraryId=draft.library,folderPath=draft.folder,takenFrom=draft.takenFrom,takenTo=draft.takenTo,
                tagsAll=draft.all,tagsAny=draft.any,tagsExclude=draft.exclude))},Modifier.weight(1f).testTag("apply-wall-filters"),enabled=draft.validationError()==null,height=44.dp)
        }
    }
    ManagementPage("组合筛选",onClose,scrollable=false,compactHeader=true) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("wall-filter-conditions"),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        SettingsGroupCard(title = "拍摄日期") {
            listOf(Triple("from","开始日期",draft.takenFrom),Triple("to","结束日期",draft.takenTo)).forEachIndexed { idx, (key,label,value) ->
                if (idx > 0) GlassHairlineDivider()
                Row(Modifier.fillMaxWidth().padding(end = if (value != null) 10.dp else 0.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {SettingsNavigationRow(label,{dateField=key},inlineValue=true,value=value?.let {taskTimestamp(it).substringBefore(' ')} ?: "不限")}
                    if(value!=null) GlassSecondaryButton("清除",{draft=if(key=="from") draft.copy(takenFrom=null) else draft.copy(takenTo=null)},height=30.dp)
                }
            }
        }
        SettingsGroupCard(title = "目录") {
            SettingsNavigationRow("选择目录",{folderOpen=true},modifier=Modifier.testTag("wall-filter-folder"),inlineValue=true,value=draft.folder ?: if(draft.library!=null) "整个媒体库" else "全部目录")
            if(draft.library!=null) {
                GlassHairlineDivider()
                Box(Modifier.padding(horizontal=14.dp,vertical=8.dp)) {
                    GlassSecondaryButton("清除目录条件",{draft=draft.copy(library=null,folder=null)},height=34.dp)
                }
            }
        }
        SettingsGroupCard(title = "标签组合") {
            listOf(Triple("all","全部包含",draft.all),Triple("any","任一包含",draft.any),Triple("exclude","排除",draft.exclude)).forEachIndexed { idx, (key,label,ids) ->
                if (idx > 0) GlassHairlineDivider()
                SettingsNavigationRow(label,{tagGroup=key},modifier=Modifier.testTag("wall-filter-tags-$key"),inlineValue=true,value=if(ids.isEmpty()) "不限" else "${ids.size} 个")
            }
        }
        if(inlineActions) actions()
        }
        if(!inlineActions) actions()
    }
    if(folderOpen) IndexedFolderPicker(catalog,onClose={folderOpen=false}) {
        draft=draft.copy(library=it.libraryId,folder=it.path.ifEmpty {null});folderOpen=false
    }
    tagGroup?.let {key -> TagConditionPicker(catalog,when(key) {"all"->draft.all;"any"->draft.any;else->draft.exclude},onClose={tagGroup=null}) {
        draft=when(key) {"all"->draft.copy(all=it);"any"->draft.copy(any=it);else->draft.copy(exclude=it)};tagGroup=null
    } }
    dateField?.let {key -> FilterDatePicker(if(key=="from") draft.takenFrom else draft.takenTo,key=="to",onClose={dateField=null}) {
        draft=if(key=="from") draft.copy(takenFrom=it) else draft.copy(takenTo=it);dateField=null
    } }
}
