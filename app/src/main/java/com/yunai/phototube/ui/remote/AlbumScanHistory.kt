package com.yunai.phototube.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.*
import androidx.paging.compose.*
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.state.rememberConfigurationPaging
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.cardBorderBrush
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassStatusBadge
import org.json.JSONObject

@Composable
internal fun AlbumScanHistory(repository: AlbumRepository, album: RemoteAlbum, onClose: () -> Unit) {
    val flow = rememberConfigurationPaging(repository.server to album.id) {
        Pager(PagingConfig(100, initialLoadSize = 100, maxSize = 500, enablePlaceholders = false)) {
            AlbumPagingSource { _ -> repository.scanHistory(album.id, null, 1).let { AlbumPage(it.items.take(1), null) } }
        }.flow
    }
    val runs = flow.collectAsLazyPagingItems()
    var selected by rememberConfigurationState(repository.server to album.id) { mutableStateOf<JSONObject?>(null) }
    val colors = AppTheme.colors
    ManagementPage("最近一次扫描", onClose, scrollable = false, compactHeader = true, trailingActions = { scene ->
        ManagementIconButton(Icons.Rounded.Refresh, "刷新记录", scene, runs::refresh, enabled = runs.loadState.refresh !is LoadState.Loading)
    }) {
        Text(album.name, color = colors.tertiary, fontSize = 13.sp)
        LazyColumn(
            Modifier.weight(1f).testTag("scan-history-list"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(runs.itemCount, key = runs.itemKey { it.getString("id") }) { index -> runs[index]?.let { run ->
                val failed = run.getInt("failedPaths")
                val offline = run.getInt("offlinePaths")
                val needsAttention = failed > 0 || offline > 0 || run.getString("state") in setOf("PARTIAL", "FAILED", "OFFLINE")
                val cardShape = RoundedCornerShape(20.dp)
                Column(Modifier.fillMaxWidth().testTag("scan-history-${run.getString("id")}").clip(cardShape).background(colors.group).border(0.5.dp, colors.cardBorderBrush(), cardShape).clickable { selected = run }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        GlassStatusBadge(albumRunLabel(run.getString("state")), if (needsAttention) colors.warning else colors.accentSoft)
                        Text(taskTimestamp(run.getString("createdAt")), color = colors.tertiary, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                    }
                    Text("成功 ${run.getInt("succeededPaths")} 个目录", color = colors.secondary, fontSize = 13.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                    if (needsAttention) {
                        Row(Modifier.fillMaxWidth().testTag("scan-history-attention")
                            .background(colors.warning.copy(alpha = .11f), RoundedCornerShape(12.dp)).padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Info, null, Modifier.size(18.dp), tint = colors.warning)
                            Text(buildList {
                                add("需要关注")
                                if (failed > 0) add("失败 $failed")
                                if (offline > 0) add("离线 $offline")
                            }.joinToString(" · "), color = colors.warning, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    run.nullString("error")?.let { Text(it, color = colors.destructive, fontSize = 13.sp) }
                }
            } }
            if (runs.loadState.refresh is LoadState.Loading || runs.loadState.append is LoadState.Loading) item { GlassInlineProgress() }
            val failure = (runs.loadState.refresh as? LoadState.Error) ?: (runs.loadState.append as? LoadState.Error)
            if (failure != null) item { GlassErrorBanner(failure.error.message ?: "读取失败", onRetry = runs::retry) }
            if (runs.loadState.refresh is LoadState.NotLoading && runs.itemCount == 0) item { GlassEmptyState("尚无扫描记录") }
        }
    }
    selected?.let { run ->
        AlbumScanDialog(repository, album, onClose = { selected = null; runs.refresh() }, historyRun = run)
    }
}
