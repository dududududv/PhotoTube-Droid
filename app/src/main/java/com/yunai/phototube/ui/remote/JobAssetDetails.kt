package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.media.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassSecondaryButton
import com.yunai.phototube.ui.SettingsKeyValueRow
import com.yunai.phototube.ui.SettingsNavigationRow
import kotlinx.coroutines.*
import org.json.JSONObject

internal data class JobAssetIdentity(val assetId: String?, val reason: String)
internal fun jobAssetIdentity(error: String): JobAssetIdentity {
    val suffix = Regex("（assetId=([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})）$").find(error)
    return JobAssetIdentity(suffix?.groupValues?.get(1), suffix?.let { error.substring(0,it.range.first) } ?: error)
}

@Composable
internal fun JobAssetDetails(server: PhotoTubeServer, assetId: String, onClose: () -> Unit) {
    var data by remember(server,assetId) { mutableStateOf<JSONObject?>(null) }
    var albums by remember(server,assetId) { mutableStateOf<List<RemoteAlbum>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var privateOpen by remember { mutableStateOf(false) }
    var privateRequired by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(server,assetId,retry) {
        loading=true; data=null; error=null; privateRequired=false
        try {
            val detail=server.detail(assetId)
            if(detail.optBoolean("private") && !server.privateMedia) {
                withContext(Dispatchers.Main.immediate) { privateRequired=true }
            } else {
                withContext(Dispatchers.Main.immediate) { data=detail }
                val repository=AlbumRepository(server)
                val expected=detail.optJSONArray("albumIds")?.let { array -> (0 until array.length()).map(array::getString).toSet() }.orEmpty()
                val found=mutableListOf<RemoteAlbum>(); var cursor:String?=null; val seen=mutableSetOf<String>()
                do {
                    val page=repository.list(cursor);found+=page.items;cursor=page.cursor
                    check(cursor==null || seen.add(cursor)) { "服务器返回重复游标" }
                } while(cursor!=null && !found.map {it.id}.containsAll(expected))
                withContext(Dispatchers.Main.immediate) { albums=found }
            }
        } catch(cancel:CancellationException) { throw cancel }
        catch(problem:Exception) { withContext(Dispatchers.Main.immediate) {
            privateRequired=problem is ServerError && problem.code=="PRIVATE_ACCESS_REQUIRED"
            error=if(problem is ServerError && problem.httpStatus in listOf(403,404)) "文件记录已删除或当前没有查看权限；不代表 NAS 原文件已删除。" else problem.message ?: "读取失败"
        } } finally { withContext(NonCancellable+Dispatchers.Main.immediate) { loading=false } }
    }
    ManagementPage("失败文件",onClose,compactHeader=true) {
        if(loading) GlassInlineProgress()
        error?.let { GlassErrorBanner(it, retryLabel="重新读取", onRetry=if(!loading) ({retry++}) else null) }
        if(privateRequired) {
            ManagementGroup("私密文件") {
                SettingsNavigationRow("解锁私密空间",{privateOpen=true})
            }
        }
        data?.let { detail ->
            ManagementGroup("文件信息") {
                val ids=detail.optJSONArray("albumIds")?.let { array -> (0 until array.length()).map(array::getString) }
                val names=albums.filter { it.id in ids.orEmpty() }
                SettingsKeyValueRow("文件名", detail.getString("fileName"))
                SettingsKeyValueRow("相册", when {ids==null->"暂无";ids.isEmpty()->"未加入";names.size!=ids.size->"部分不可见";else->names.joinToString("、") {it.name}})
                GlassHairlineDivider(startIndent = 0.dp)
                SelectionContainer { Text(detail.optString("relativePath"),color=AppTheme.colors.secondary,fontSize=13.sp) }
                GlassSecondaryButton(if(copied) "已复制路径" else "复制路径",{clipboard.setText(AnnotatedString(detail.optString("relativePath")));copied=true},Modifier.fillMaxWidth(),height=40.dp)
                GlassHairlineDivider(startIndent = 0.dp)
                SettingsNavigationRow("打开原文件",{viewing=true},enabled=detail.optString("state") !in listOf("OFFLINE","TRASHED"))
            }
            Text("相对挂载目录路径 · 解析失败不删原文件",color=AppTheme.colors.tertiary,fontSize=12.sp)
        }
    }
    if(privateOpen) PrivateAccessScreen(server,onClose={privateOpen=false}) { privateServer,close -> JobAssetDetails(privateServer,assetId,close) }
    if(viewing) data?.let { detail ->
        val photo=remember(detail) { val asset=remoteAsset(detail);Photo(1,asset.fileName,"",asset.favorite,asset.kind=="VIDEO",RemoteMedia(asset,server,originalOnly=true)) }
        MediaViewer(ViewerRequest(listOf(photo),photo.id,emptyMap()),emptySet(),{}, {}, {viewing=false},onRemoteChanged={viewing=false;retry++})
    }
}
