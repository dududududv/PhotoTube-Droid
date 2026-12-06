package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.LazyPagingItems
import com.kyant.backdrop.Backdrop
import com.yunai.phototube.data.AlbumRepository
import com.yunai.phototube.data.RemoteAlbum
import com.yunai.phototube.data.RemoteAsset
import com.yunai.phototube.ui.GlassConfirmation
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.GlassOptionRow
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.SettingsGroupCard
import com.yunai.phototube.ui.SettingsNavigationRow
import com.yunai.phototube.ui.theme.AppTheme

@Composable
internal fun RemoteAlbumDetailOverlays(
    repository: AlbumRepository,
    album: RemoteAlbum,
    route: String?,
    onRoute: (String?) -> Unit,
    members: LazyPagingItems<RemoteAsset>,
    removalAnchor: String?,
    columns: Int,
    cover: RemoteAsset?,
    onCover: (RemoteAsset?) -> Unit,
    editing: Boolean,
    renameSaved: Boolean,
    name: String,
    onName: (String) -> Unit,
    busy: Boolean,
    error: Throwable?,
    cleanupExclusive: Boolean,
    onCleanupExclusive: (Boolean) -> Unit,
    confirmDelete: Boolean,
    onConfirmDeleteVisible: (Boolean) -> Unit,
    scene: Backdrop,
    onAlbumUpdated: (RemoteAlbum) -> Unit,
    onRefresh: () -> Unit,
    onLibraryChanged: () -> Unit,
    onDismissRename: () -> Unit,
    onSaveRename: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    when (route) {
        "organize" -> ManagementPage("整理与 AI", onClose = { onRoute(null) }, compactHeader = true) {
            Text(album.name, color = AppTheme.colors.tertiary, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
            SettingsGroupCard(title = "智能整理") {
                if (album.kind != "SMART") {
                    SettingsNavigationRow("文件名提取人物", { onRoute("extract") })
                    GlassHairlineDivider()
                }
                SettingsNavigationRow("规则扫描", { onRoute("rule-scan") })
                GlassHairlineDivider()
                SettingsNavigationRow("AI 打标与任务", { onRoute("ai") })
                GlassHairlineDivider()
                SettingsNavigationRow("AI 提示词与标签范围", { onRoute("prompts") })
            }
            if (album.kind == "PATH_SYNC") {
                SettingsGroupCard(title = "同步文件夹") {
                    SettingsNavigationRow("手动扫描文件夹", { onRoute("scan") })
                    GlassHairlineDivider()
                    SettingsNavigationRow("最近一次扫描", { onRoute("scan-history") })
                    GlassHairlineDivider()
                    SettingsNavigationRow("重试失败文件", { onRoute("retry-failed") })
                }
            }
        }
        "extract" -> PersonExtractionScreen(repository.server, album) { onRoute("organize") }
        "retry-failed" -> RetryFailedScreen(repository, album, onClose = { onRoute("organize") })
        "paths" -> AlbumPaths(repository, album, onChanged = onRefresh, onClose = { onRoute(null); onRefresh() })
        "remove" -> AlbumMemberPicker(repository, album, onChanged = onRefresh, onClose = { onRoute(null) }, remove = true, sourceItems = members, initialAssetId = removalAnchor, columns = columns)
        "add" -> AlbumMemberPicker(repository, album, onChanged = onRefresh, onClose = { onRoute(null) })
        "rules" -> SmartAlbumEditor(repository, album, onClose = { onRoute(null) }, onSaved = { onAlbumUpdated(it); onRoute(null) })
        "rule-scan" -> RuleScanScreen(repository.server, album, onChanged = onLibraryChanged, onClose = { onRoute("organize") })
        "ai" -> AlbumAiScreen(repository.server, album, onChanged = onLibraryChanged, onClose = { onRoute("organize") })
        "prompts" -> AlbumPrompts(repository, album, onSaved = { onAlbumUpdated(it); onRoute("organize") }, onClose = { onRoute("organize") })
        "scan-history" -> AlbumScanHistory(repository, album, onClose = { onRoute("organize") })
        "scan" -> AlbumScanDialog(repository, album, onClose = { onRoute("organize"); onLibraryChanged() })
    }

    cover?.let { asset ->
        AlbumCoverEditor(repository, album, asset, onSaved = { onAlbumUpdated(it); onCover(null) }, onClose = { onCover(null) })
    }

    if (editing) {
        GlassConfirmation(
            scene, title = "重命名相册", message = "", confirmLabel = "保存",
            busy = busy, confirmEnabled = name.trim().length in 1..120, closeOnConfirm = false, closeRequested = renameSaved,
            onDismiss = onDismissRename,
            details = { enabled ->
                GlassTextField(name, onName, "相册名称", enabled = enabled)
                error?.let { Text(it.message ?: "保存失败", color = AppTheme.colors.destructive, fontSize = 13.sp) }
            },
            onConfirm = onSaveRename,
        )
    }

    if (confirmDelete) {
        GlassConfirmation(
            scene,
            title = "删除“${album.name}”？",
            message = "不会删除原文件。",
            confirmLabel = "删除相册",
            destructive = true,
            onDismiss = { onConfirmDeleteVisible(false) },
            details = { enabled ->
                if (album.kind != "SMART") {
                    GlassOptionRow("同时清理此相册独占的照片记录", cleanupExclusive, onCleanupExclusive, enabled = enabled)
                    if (cleanupExclusive) {
                        Text(
                            "将直接清理独占照片及其标签与编辑记录（不入回收站），重扫无法恢复。",
                            color = AppTheme.colors.warning,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            },
            onConfirm = onConfirmDelete,
        )
    }
}
