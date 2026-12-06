package com.yunai.phototube.ui.remote

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.theme.AppTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.SettingsNavigationRow
import com.yunai.phototube.ui.state.rememberConfigurationState
import kotlinx.coroutines.*
import org.json.JSONObject

@Composable
internal fun RuleScanScreen(server: PhotoTubeServer, album: RemoteAlbum, onChanged: () -> Unit, onClose: () -> Unit) {
    RuleScanScreen(server, RuleScanTarget.Album(album.id,album.name), onChanged, onClose)
}

@Composable
internal fun RuleScanScreen(server: PhotoTubeServer, target: RuleScanTarget, onChanged: () -> Unit, onClose: () -> Unit) {
    var ruleIds by rememberConfigurationState(server to target.bookmark, enabled = !server.privateMedia) {mutableStateOf<Set<String>>(emptySet())}
    var choosing by rememberConfigurationState(server to target.bookmark, enabled = !server.privateMedia) {mutableStateOf(false)}
    key(target.bookmark,ruleIds) {RuleScanWorkflow(server,target,ruleIds,onRules={choosing=true},onChanged,onClose)}
    if(choosing) ScanRulePicker(server,ruleIds,onClose={choosing=false},onSelect={ruleIds=it;choosing=false})
}

@Composable
private fun RuleScanWorkflow(server: PhotoTubeServer, target: RuleScanTarget, ruleIds: Set<String>, onRules: () -> Unit, onChanged: () -> Unit, onClose: () -> Unit) {
    val repository = remember(server) { TagRuleRepository(server) }
    val context = LocalContext.current
    // Only a server run ID is saved; no media, credentials or transient result is persisted.
    val preferences = remember { context.getSharedPreferences("rule-scan-bookmarks", Context.MODE_PRIVATE) }
    val bookmark = remember(server.base, target.bookmark, ruleIds) { server.base + "/" + ruleScanBookmark(target,ruleIds) }
    var runId by remember { mutableStateOf(preferences.getString(bookmark, null)) }
    var scan by remember { mutableStateOf<RuleScan?>(null) }
    var busy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(runId != null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var undone by remember { mutableStateOf(false) }
    var missingRun by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    suspend fun adopt(result: RuleScan) {
        withContext(Dispatchers.IO) { preferences.edit().putString(bookmark, result.run.id).commit() }
        withContext(Dispatchers.Main.immediate) {scan = result; runId = result.run.id; undone = false; missingRun = false}
    }
    fun operate(operation: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try { operation() }
            catch (cancel: CancellationException) { throw cancel }
            catch (problem: Exception) { withContext(Dispatchers.Main.immediate) {error = problem.message ?: "操作失败"} }
            finally { withContext(Dispatchers.Main.immediate) {busy = false; retry++} }
        }
    }
    LaunchedEffect(runId, busy, retry) {
        val id = runId ?: return@LaunchedEffect
        if (busy) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var attempt = 0
            try {
                loading = true
                while (true) {
                    val result=repository.scan(id); withContext(Dispatchers.Main.immediate) {scan=result;loading=false;missingRun=false}
                    if (scan?.run?.polling != true) { if (scan?.run?.dryRun == false) onChanged(); break }
                    delay(listOf(1000L, 2000L, 3000L, 5000L)[attempt.coerceAtMost(3)]); attempt++
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (problem: Exception) { withContext(Dispatchers.Main.immediate) {error = problem.message ?: "读取任务失败"; missingRun = problem is ServerError && problem.code in setOf("NOT_FOUND", "HTTP_404")} }
            finally { withContext(Dispatchers.Main.immediate) {loading = false} }
        }
    }
    ManagementPage("规则扫描", onClose, dismissEnabled = !busy, compactHeader = true, overlay={scene ->
        confirm?.let {action ->
            val result=scan
            com.yunai.phototube.ui.GlassConfirmation(scene,
                title=if(action=="apply") "应用规则预览？" else "撤销本批标签？",
                message=if(action=="apply") "仅写入规则标签，不修改原文件。" else "回收本批新增自动标签，保留人工修改。",
                confirmLabel=if(action=="apply") "确认应用" else "确认撤销", destructive=action=="undo",
                onDismiss={confirm=null},onConfirm={confirm=null;if(result!=null) operate {
                    if(action=="apply") {adopt(repository.apply(result));onChanged()}
                    else {repository.undo(result);undone=true;onChanged()}
                }})
        }
    }) {
        Text(if(target is RuleScanTarget.TimeRange) "${taskTimestamp(target.from)} 至 ${taskTimestamp(target.to)}" else target.label, color = AppTheme.colors.tertiary, fontSize = 13.sp)
        ManagementGroup("范围与规则") {
            SettingsNavigationRow(if(ruleIds.isEmpty()) "全部已启用规则" else "已选 ${ruleIds.size} 条规则",onRules,enabled=!busy && !loading && scan?.run?.active!=true)
            GlassPrimaryButton("开始规则预览",{ operate { adopt(repository.preview(target.json(),ruleIds)) } }, Modifier.fillMaxWidth(),
                enabled = !busy && !loading && scan?.run?.active != true && (error == null || runId == null))
        }
        if (busy || loading) GlassInlineProgress()
        error?.let { GlassErrorBanner(it, retryLabel = "重新读取", onRetry = if (!busy) ({ error = null; retry++ }) else null) }
        if (missingRun) GlassSecondaryButton("清除失效记录",{
            preferences.edit().remove(bookmark).apply()
            runId = null; scan = null; error = null; missingRun = false
        }, Modifier.fillMaxWidth(), enabled=!busy)
        scan?.let { result ->
            val run = result.run
            ManagementGroup(if (run.dryRun) "预览结果" else "应用结果") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TaskStateBadge(run.state)
                    Text("${run.processed} / ${run.total}", color = AppTheme.colors.secondary, fontSize = 12.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                }
                val progress by animateFloatAsState(if (run.total > 0) (run.processed.toDouble() / run.total).toFloat().coerceIn(0f, 1f) else 0f, tween(350), label = "rule-scan-progress")
                GlassInlineProgress(progress = { progress })
                Text("匹配 ${result.matched} · ${if (run.dryRun) "拟添加" else "变更"} ${result.additions} · 跳过 ${run.skipped} · 冲突 ${run.conflicts}", color = AppTheme.colors.secondary, fontSize = 12.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                if (result.highMatch && run.dryRun) Text("命中率 ${"%.1f".format(result.percentage)}%，请核对样本后再应用", color = AppTheme.colors.warning, fontSize = 13.sp)
                run.error?.let { Text(it, color = AppTheme.colors.destructive, fontSize = 13.sp) }
                if (!result.ruleOnly) Text("非规则扫描记录，无法在此应用", color = AppTheme.colors.tertiary, fontSize = 12.5.sp)
                result.run.report.forEach { report ->
                    Text("${report.name} · ${report.count} 项", color = AppTheme.colors.text, fontSize = 13.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                    if (report.samples.isNotEmpty()) Text(report.samples.joinToString("、"), color = AppTheme.colors.tertiary, fontSize = 12.sp)
                }
                if (result.canApply) GlassPrimaryButton("应用预览结果",{confirm="apply"}, Modifier.fillMaxWidth(), enabled=!busy && error==null)
                if (result.canUndo && !undone) GlassSecondaryButton("撤销本批标签",{confirm="undo"}, Modifier.fillMaxWidth(), enabled=!busy && error==null, destructive=true)
                if (undone) Text("已撤销本批标签，人工修改保留", color = AppTheme.colors.tertiary, fontSize = 12.5.sp)
            }
        }
    }
}
