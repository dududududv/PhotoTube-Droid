package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.paging.*
import androidx.paging.compose.*
import com.yunai.phototube.data.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.SettingsNavigationRow
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AiFailuresScreen(server:PhotoTubeServer,id:String,onClose:()->Unit) {
    val repository=remember(server) {TasksRepository(server)}
    var coverage by remember {mutableStateOf<String?>(null)}
    var selectedAsset by remember {mutableStateOf<String?>(null)}
    val flow=remember(server,id) {Pager(PagingConfig(20,enablePlaceholders=false,maxSize=200)) {AlbumPagingSource {cursor ->
        val value=repository.failures(id,cursor);val rows=value.getJSONArray("items")
        withContext(Dispatchers.Main.immediate) {coverage=value.getString("coverage")}
        AlbumPage((0 until rows.length()).map(rows::getJSONObject),value.nullString("nextCursor"))
    }}.flow}
    val failures=flow.collectAsLazyPagingItems()
    ManagementPage("AI 文件失败明细",onClose,scrollable=false,compactHeader=true,trailingActions={scene ->
        ManagementIconButton(Icons.Rounded.Refresh,"刷新",scene,failures::refresh,enabled=failures.loadState.refresh !is LoadState.Loading)
    }) {
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {Text(when(coverage) {"COMPLETE"->"已记录逐文件失败（运行中可能新增）";"PARTIAL"->"仅含升级后部分记录，旧失败可能未登记";"NOT_RECORDED"->"旧任务未登记逐文件失败，空列表不代表无失败";else->"读取失败记录…"},color=AppTheme.colors.tertiary,fontSize=12.5.sp)}
            items(failures.itemCount,key=failures.itemKey {it.getString("id")}) {index ->failures[index]?.let {row ->
                val diagnostic=row.getJSONObject("diagnostic")
                ManagementGroup(taskTimestamp(row.getString("createdAt"))) {
                    Text(diagnostic.getString("message"),color=AppTheme.colors.text,fontSize=14.sp)
                    Text("${diagnostic.getString("stage")} · ${diagnostic.getString("code")}",color=AppTheme.colors.tertiary,fontSize=12.sp)
                    GlassHairlineDivider(startIndent = 0.dp)
                    row.nullString("assetId")?.let {asset ->SettingsNavigationRow("查看文件",{selectedAsset=asset})}
                        ?: Text("该文件当前不可查看",color=AppTheme.colors.tertiary,fontSize=12.5.sp)
                }
            } }
            item {
                val failure=(failures.loadState.refresh as? LoadState.Error) ?: (failures.loadState.append as? LoadState.Error)
                if(failure!=null) GlassErrorBanner(failure.error.message ?: "读取失败", onRetry=failures::retry)
                if(failures.loadState.refresh is LoadState.Loading || failures.loadState.append is LoadState.Loading) GlassInlineProgress()
                if(failures.loadState.refresh is LoadState.NotLoading && failures.itemCount==0) GlassEmptyState("没有已登记明细")
            }
        }
    }
    selectedAsset?.let {JobAssetDetails(server,it) {selectedAsset=null}}
}
