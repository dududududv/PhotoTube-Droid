package com.yunai.phototube.ui.remote

import com.yunai.phototube.ui.SettingsGroupCard
import com.yunai.phototube.ui.SettingsKeyValueRow
import com.yunai.phototube.ui.SettingsNavigationRow
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.GlassStatusBadge
import com.yunai.phototube.ui.GlassSwitchRow
import com.yunai.phototube.ui.GlassChoiceChip
import com.yunai.phototube.ui.GlassChoiceRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.theme.LocalDarkTheme

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.yunai.phototube.ui.state.rememberConfigurationState
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.*
import org.json.JSONObject

@Composable
internal fun SystemSettings(server: PhotoTubeServer, onSignedOut: () -> Unit, onClose: () -> Unit) {
    val repository = remember(server) { SystemRepository(server) }
    var session by remember { mutableStateOf<JSONObject?>(null) }
    var health by remember { mutableStateOf<JSONObject?>(null) }
    var status by remember { mutableStateOf<JSONObject?>(null) }
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }
    var retry by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var exportsOpen by rememberSaveable(server) { mutableStateOf(false) }
    var aiOpen by rememberSaveable(server) { mutableStateOf(false) }
    var passwordOpen by rememberSaveable(server) { mutableStateOf(false) }
    var servicePage by rememberSaveable { mutableStateOf<String?>(null) }
    var diagnosticsOpen by remember { mutableStateOf(false) }
    var logoutConfirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(retry) {
        loading = true; errors = emptyList()
        supervisorScope {
            suspend fun read(label: String, call: suspend () -> JSONObject, assign: (JSONObject) -> Unit) {
                try { val result=call(); withContext(Dispatchers.Main.immediate) { assign(result) } } catch (cancel: CancellationException) { throw cancel } catch (problem: Exception) { withContext(Dispatchers.Main.immediate) { errors = errors + "$label：${problem.message}" } }
            }
            listOf(launch { read("会话", server::session) { session = it } }, launch { read("健康状态", repository::health) { health = it } }, launch { read("即时告警", repository::status) { status = it } }).joinAll()
        }
        loading = false
    }
    val okGreen = if (LocalDarkTheme.current) Color(0xFF30D158) else Color(0xFF1F9D55)
    ManagementPage("服务与 AI", onClose, dismissEnabled = !busy, compactHeader = true, trailingActions = { scene ->
        ManagementIconButton(Icons.Rounded.Refresh, "刷新状态", scene, { retry++ }, enabled = !busy && !loading)
    }, overlay={scene ->
        if(logoutConfirm) com.yunai.phototube.ui.GlassConfirmation(scene,title="退出当前账号？",
            message="清除本机登录会话与缓存，服务器任务继续运行。",confirmLabel="确认退出",destructive=true,
            onDismiss={logoutConfirm=false},onConfirm={
                logoutConfirm=false;busy=true
                scope.launch {
                    try {repository.logout();withContext(Dispatchers.Main.immediate) {onSignedOut()}}
                    catch(cancel:CancellationException) {throw cancel}
                    catch(problem:Exception) {errors=listOf(problem.message ?: "退出失败")}
                    finally {busy=false}
                }
            })
    }) {
        Text(server.base, color = AppTheme.colors.tertiary, fontSize = 13.sp)
        if (loading || busy) GlassInlineProgress()
        errors.forEach { GlassErrorBanner(it) }
        ManagementGroup("当前会话") {
            session?.let { current ->
                SettingsKeyValueRow("账号", if (current.getBoolean("authenticated")) current.getJSONObject("user").getString("username") else "未登录")
                SettingsKeyValueRow("私密内容", if (current.getBoolean("privateAccessUnlocked")) "已解锁" else "已锁定")
                SettingsKeyValueRow("原文件删除", if (current.getBoolean("originalDeleteEnabled")) "已启用" else "未启用")
            }
        }
        ManagementGroup("服务健康") {
            health?.let { value ->
                val ok = value.getString("status") == "ok"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("状态", color = AppTheme.colors.secondary, fontSize = 14.sp)
                    GlassStatusBadge(if (ok) "服务正常" else "服务降级", if (ok) okGreen else AppTheme.colors.warning, showDot = true)
                }
                SettingsKeyValueRow("数据库", if (value.getJSONObject("database").getBoolean("reachable")) "可用" else "不可用")
                if (value.getJSONObject("database").optBoolean("dirty")) Text("数据库迁移未完成，请检查部署端", color = AppTheme.colors.warning, fontSize = 13.sp)
                SettingsKeyValueRow("版本", value.optString("version", "未知"))
                SettingsKeyValueRow("XMP 导出", if (value.getJSONObject("xmpExport").getBoolean("available")) "可用" else "未配置")
            }
        }
        ManagementGroup("即时告警") {
            status?.let { value ->
                val alerts = value.getJSONArray("alerts")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GlassStatusBadge(if (alerts.length() == 0) "无告警" else "${alerts.length()} 条告警", if (alerts.length() == 0) okGreen else AppTheme.colors.warning, showDot = alerts.length() > 0)
                    Text(taskTimestamp(value.getString("generatedAt")), color = AppTheme.colors.tertiary, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                }
                for (index in 0 until alerts.length()) { val alert = alerts.getJSONObject(index)
                    GlassHairlineDivider(startIndent = 0.dp)
                    Text(alert.getString("subject"), color = AppTheme.colors.text, fontSize = 14.5.sp)
                    Text(alert.getString("message"), color = AppTheme.colors.secondary, fontSize = 13.sp)
                    val unit=alert.getString("unit")
                    fun amount(field:String)=if(unit=="BYTES") "%.1f MiB".format(alert.getLong(field)/1048576.0) else "${alert.getLong(field)} 项"
                    Text("当前 ${amount("currentValue")} · 阈值 ${amount("thresholdValue")}", color=AppTheme.colors.tertiary, fontSize=12.5.sp, style=TextStyle(fontFeatureSettings="tnum"))
                }
            }
        }
        val canNavigate = !busy && session?.optBoolean("authenticated") == true
        SettingsGroupCard(title = "管理") {
            SettingsNavigationRow("修改密码", { passwordOpen = true }, enabled = canNavigate)
            GlassHairlineDivider()
            SettingsNavigationRow("后台处理并发", { servicePage = "processing" }, enabled = canNavigate)
            GlassHairlineDivider()
            SettingsNavigationRow("视频硬件加速", { servicePage = "acceleration" }, enabled = canNavigate)
            GlassHairlineDivider()
            SettingsNavigationRow("备份报告", { servicePage = "backups" }, enabled = canNavigate)
            GlassHairlineDivider()
            SettingsNavigationRow("系统诊断", { diagnosticsOpen = true }, enabled = canNavigate)
            GlassHairlineDivider()
            SettingsNavigationRow("AI 供应商配置", { aiOpen = true }, enabled = canNavigate)
            GlassHairlineDivider()
            SettingsNavigationRow("XMP 导出与历史", { exportsOpen = true }, enabled = canNavigate)
        }
        GlassSecondaryButton("退出登录", { logoutConfirm = true }, Modifier.fillMaxWidth(), enabled = canNavigate, destructive = true)
    }
    when(servicePage) {
        "processing" -> ProcessingSettingsScreen(repository) { servicePage = null }
        "acceleration" -> AccelerationScreen(repository) { servicePage = null }
        "backups" -> BackupReportsScreen(repository) { servicePage = null }
    }
    if (exportsOpen) XmpExportsScreen(server,onClose={exportsOpen=false})
    if (passwordOpen) ChangePasswordScreen(repository, onSignedOut, onClose = { passwordOpen = false })
    if (diagnosticsOpen) DiagnosticsScreen(repository, onClose = { diagnosticsOpen = false })
    if (aiOpen) AiProviderSettings(repository, onClose = { aiOpen = false })

}

/** Secrets live only in this route's memory and are released on normal dismissal. */
private class AiProviderDraft : AutoCloseable {
    val original = mutableStateOf<JSONObject?>(null)
    val url = mutableStateOf("")
    val model = mutableStateOf("")
    val thinking = mutableStateOf(false)
    val concurrency = mutableIntStateOf(2)
    val keyUpdate = mutableStateOf(KeyUpdate.KEEP)
    val key = mutableStateOf("")
    val error = mutableStateOf<String?>(null)
    val saved = mutableStateOf(false)
    override fun close() { key.value = "" }
}

@Composable
internal fun AiProviderSettings(repository: SystemRepository, onClose: () -> Unit) {
    val draft = rememberConfigurationState(repository) { AiProviderDraft() }
    var original by draft.original
    var url by draft.url
    var model by draft.model
    var thinking by draft.thinking
    var concurrency by draft.concurrency
    var keyUpdate by draft.keyUpdate
    var key by draft.key // Deliberately not saveable or persisted.
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by draft.error
    var saved by draft.saved
    var retry by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    fun adopt(value: JSONObject) { original = value; url = value.getString("baseUrl"); model = value.getString("model"); thinking = value.optBoolean("thinkingEnabled"); concurrency = value.optInt("concurrency", 2).coerceIn(1, 8); key = ""; keyUpdate = KeyUpdate.KEEP }
    LaunchedEffect(retry) {
        if (retry == 0 && original != null) { loading = false; return@LaunchedEffect }
        loading = true; error = null
        try { val value=repository.ai(); withContext(Dispatchers.Main.immediate) { adopt(value) } }
        catch (cancel: CancellationException) { throw cancel }
        catch (problem: Exception) { withContext(Dispatchers.Main.immediate) { error = problem.message } }
        finally { withContext(Dispatchers.Main.immediate) { loading = false } }
    }
    ManagementPage("AI 供应商", onClose, dismissEnabled = !busy, compactHeader = true) {
        if (loading || busy) GlassInlineProgress()
        if (original != null) {
            val configured = original!!.getBoolean("configured")
            GlassStatusBadge(if (configured) "已配置 · 未验证连接" else "配置未齐全", if (configured) AppTheme.colors.accentSoft else AppTheme.colors.warning)
            ManagementGroup("接口与模型") {
                GlassTextField(url, { url = it; saved = false }, "完整 API 地址", enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false), modifier = Modifier.testTag("ai-provider-url"))
                GlassTextField(model, { model = it; saved = false }, "视觉模型 ID", enabled = !busy, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), modifier = Modifier.testTag("ai-provider-model"))
                GlassSwitchRow("允许模型思考", thinking, { thinking = it; saved = false }, enabled = !busy)
            }
            ManagementGroup("并发上限") {
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..8).forEach { count ->
                        GlassChoiceChip("$count", concurrency == count, { concurrency = count; saved = false }, enabled = !busy)
                    }
                }
            }
            ManagementGroup("API 密钥") {
                Text(if (original!!.getBoolean("apiKeyConfigured")) "已保存密钥" else "未设置密钥", color = AppTheme.colors.tertiary, fontSize = 12.5.sp)
                Column(Modifier.selectableGroup()) {
                    KeyUpdate.entries.forEach { option ->
                        GlassChoiceRow(when (option) { KeyUpdate.KEEP -> "保留现有密钥"; KeyUpdate.REPLACE -> "替换密钥"; KeyUpdate.CLEAR -> "清除密钥" },
                            keyUpdate == option, { if (keyUpdate != option) { keyUpdate = option; key = ""; saved = false } }, enabled = !busy)
                    }
                }
                if (keyUpdate == KeyUpdate.REPLACE) GlassTextField(key, { key = it; saved = false }, "新密钥", visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false), enabled = !busy, modifier = Modifier.testTag("ai-provider-key"))
            }
            val valid = url.trim().length in 8..2048 && model.trim().length in 1..200 && (keyUpdate != KeyUpdate.REPLACE || key.isNotBlank() && key.length <= 4096)
            GlassPrimaryButton("保存配置", { busy = true; error = null; saved = false; scope.launch {
                try { val value=repository.saveAi(aiSettingsBody(url, model, thinking, keyUpdate, key, concurrency)); withContext(Dispatchers.Main.immediate) { adopt(value); saved = true } }
                catch (cancel: CancellationException) { throw cancel }
                catch (problem: Exception) { withContext(Dispatchers.Main.immediate) { error = problem.message ?: "保存失败" } }
                finally { withContext(Dispatchers.Main.immediate) { busy = false } }
            } }, Modifier.fillMaxWidth(), enabled = !busy && valid)
        }
        if (saved) Text("配置已保存", color = AppTheme.colors.accentSoft, fontSize = 13.5.sp)
        error?.let { GlassErrorBanner(it, retryLabel = "重新读取", onRetry = if (original == null && !loading) ({ retry++ }) else null) }
    }
}
