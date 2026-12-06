package com.yunai.phototube.ui.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import com.yunai.phototube.data.AssetPagingSource
import com.yunai.phototube.data.PasswordRateLimit
import com.yunai.phototube.data.PhotoTubeServer
import com.yunai.phototube.data.PrivateAccessController
import com.yunai.phototube.data.ServerError
import com.yunai.phototube.data.WallEntry
import com.yunai.phototube.data.WallFilters
import com.yunai.phototube.ui.GlassActionMenu
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.media.PagedMediaViewer
import com.yunai.phototube.ui.media.PagedViewerSession
import com.yunai.phototube.ui.media.mediaBounds
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** Also protects child dialogs and recent-task snapshots before any private pixels are shown. */
@Composable
internal fun PrivateAccessScreen(server: PhotoTubeServer, onClose: () -> Unit, content: @Composable (PhotoTubeServer, () -> Unit) -> Unit) {
    val controller = remember(server) { PrivateAccessController(server) }
    val lease by controller.lease.collectAsState()
    val lockMessage by controller.lockMessage.collectAsState()
    val activity = LocalContext.current.activity()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var waitSeconds by remember { mutableLongStateOf(0) }
    val scope = rememberCoroutineScope()
    DisposableEffect(controller, lifecycle, activity) {
        val wasSecure = ((activity?.window?.attributes?.flags ?: 0) and WindowManager.LayoutParams.FLAG_SECURE) != 0
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                password = ""; error = null
                controller.lock("离开应用后已自动锁定")
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            password = ""
            lifecycle.removeObserver(observer)
            controller.close()
            if (!wasSecure) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val canUnlock = !busy && waitSeconds == 0L && password.codePointCount(0, password.length) in 1..1024
    fun submit() {
        if (!canUnlock) return
        val supplied = password
        password = ""; busy = true; error = null
        scope.launch {
            try {
                controller.unlock(supplied)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (limited: PasswordRateLimit) {
                withContext(Dispatchers.Main.immediate) {
                    error = "验证过于频繁，请稍后再试"
                    scope.launch {
                        val started = android.os.SystemClock.elapsedRealtime()
                        do {
                            val remaining = (limited.waitMillis - (android.os.SystemClock.elapsedRealtime() - started)).coerceAtLeast(0)
                            waitSeconds = remaining / 1000 + if (remaining % 1000 > 0) 1 else 0
                            if (remaining > 0) delay(minOf(remaining, 1000L))
                        } while (remaining > 0)
                    }
                }
            } catch (problem: Exception) {
                withContext(Dispatchers.Main.immediate) {
                    error = if (problem is ServerError && problem.code == "INVALID_CREDENTIALS") "密码不正确，请重新输入" else "暂时无法解锁，请稍后重试"
                    controller.lock()
                }
            } finally {
                withContext(Dispatchers.Main.immediate) { busy = false }
            }
        }
    }

    val current = lease
    val colors = AppTheme.colors
    if (current == null) {
        ManagementPage("私密空间", onClose, secure = true, showTitle = false, scrollable = false) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.14f))
                            .border(0.6.dp, colors.accent.copy(alpha = 0.30f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Lock, null, Modifier.size(28.dp), tint = colors.accent) }
                    Text("私密空间", color = colors.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                    Text("离开应用自动锁定 · 单次授权 15 分钟", color = colors.tertiary, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    GlassTextField(
                        value = password,
                        onValueChange = { password = it; error = null },
                        label = "账号密码",
                        singleLine = true,
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { visible = !visible }, enabled = !busy) {
                                Text(if (visible) "隐藏" else "显示", color = colors.secondary, fontSize = 12.5.sp)
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().testTag("private-password"),
                    )
                    if (busy) GlassInlineProgress()
                    GlassPrimaryButton("解锁", ::submit, Modifier.fillMaxWidth(), enabled = canUnlock, height = 50.dp)
                    if (waitSeconds > 0) Text("请在 $waitSeconds 秒后重新验证", color = colors.warning, fontSize = 13.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                    error?.let { GlassErrorBanner(it) }
                        ?: lockMessage?.let { Text(it, color = colors.secondary, fontSize = 13.sp) }
                }
            }
        }
    } else {
        key(current) { content(current.server) { controller.lock("已锁定") } }
    }
}

@Composable
internal fun PrivateSpace(server: PhotoTubeServer, onChanged: () -> Unit, onClose: () -> Unit) {
    PrivateAccessScreen(server, onClose) { isolated, lock ->
        PrivateLibrary(isolated, lock, onChanged, onClose)
    }
}

@Composable
private fun PrivateLibrary(server: PhotoTubeServer, lock: () -> Unit, onChanged: () -> Unit, onClose: () -> Unit) {
    val filters = remember { WallFilters(privateOnly = true) }
    val flow = remember(server) { Pager(PagingConfig(100, initialLoadSize = 100, maxSize = 500, enablePlaceholders = false)) { AssetPagingSource(server, filters) }.flow }
    val items = flow.collectAsLazyPagingItems()
    var count by remember { mutableStateOf<Long?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var selecting by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var duplicates by remember { mutableStateOf(false) }
    var exports by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<PagedViewerSession?>(null) }
    val bounds = remember { mutableMapOf<String, Rect>() }
    fun changed() { revision++; items.refresh(); onChanged() }
    LaunchedEffect(revision) {
        try {
            val amount = server.summary(filters).sumOf { it.count }
            withContext(Dispatchers.Main.immediate) { count = amount }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            withContext(Dispatchers.Main.immediate) { count = null }
        }
    }
    ManagementPage(
        title = "私密空间",
        onClose = onClose,
        scrollable = false,
        compactHeader = true,
        secure = true,
        horizontalInset = PhotoWallMetrics.horizontalInset,
        trailingActions = { scene ->
            ManagementIconButton(Icons.Outlined.Lock, "立即锁定", scene, lock)
            ManagementIconButton(
                Icons.Rounded.Check,
                "选择",
                scene,
                { selecting = true },
                enabled = items.itemCount > 0 && items.loadState.refresh !is LoadState.Loading,
            )
            Box {
                ManagementIconButton(Icons.Rounded.MoreVert, "更多操作", scene, { menuOpen = true })
                GlassActionMenu(
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    backdrop = scene,
                    actions = listOf(
                        GlassMenuAction("重复照片") { menuOpen = false; duplicates = true },
                        GlassMenuAction("XMP 导出") { menuOpen = false; exports = true },
                    ),
                )
            }
        },
    ) {
        count?.let {
            Text(
                "$it 项",
                color = AppTheme.colors.tertiary,
                fontSize = 13.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.padding(horizontal = PhotoWallMetrics.headerInset - PhotoWallMetrics.horizontalInset),
            )
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val width = maxWidth.value.coerceAtLeast(1f)
            val snapshot = items.itemSnapshotList
            val rows = remember(snapshot, width) {
                photoWallRows(snapshot.items.map { WallEntry.Asset(it) }, width).filterIsInstance<PhotoWallRow.Photos>()
            }
            val rowMap = remember(rows) { rows.associateBy { it.key } }
            val listState = rememberLazyListState()
            LaunchedEffect(rowMap, listState, viewer) {
                if (viewer != null) return@LaunchedEffect
                snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.key } }.collect { keys ->
                    keys.forEach { key ->
                        rowMap[key]?.photos?.forEach { photo ->
                            if (items.peek(photo.index)?.id == photo.asset.id) items[photo.index]
                        }
                    }
                }
            }
            LazyColumn(Modifier.fillMaxSize().testTag("private-grid"), state = listState, verticalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap)) {
                items(rows, key = { it.key }) { row ->
                    Row(Modifier.fillMaxWidth().height(row.height.dp), horizontalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap)) {
                        row.photos.forEach { photo ->
                            key(photo.asset.id) {
                                val asset = photo.asset
                                Box(
                                    Modifier
                                        .width((row.height * photo.ratio).dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(PhotoWallMetrics.tileCorner))
                                        .mediaBounds(asset.id, bounds)
                                        .testTag("private-asset-${asset.id}")
                                        .clickable { viewer = PagedViewerSession.create(items, { it }, server, asset, bounds) },
                                ) { AssetThumbnail(asset, server, Modifier.fillMaxSize()) }
                            }
                        }
                    }
                }
                if (items.loadState.refresh is LoadState.Loading || items.loadState.append is LoadState.Loading) {
                    item { GlassInlineProgress(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) }
                }
                val failure = (items.loadState.refresh as? LoadState.Error) ?: (items.loadState.append as? LoadState.Error)
                if (failure != null) {
                    item { GlassErrorBanner("私密内容加载失败", Modifier.padding(14.dp), onRetry = items::retry) }
                }
                if (items.loadState.refresh is LoadState.NotLoading && items.itemCount == 0) {
                    item { GlassEmptyState("还没有私密内容", icon = Icons.Outlined.Lock) }
                }
            }
        }
    }
    if (duplicates) DuplicatesScreen(server, onClose = { duplicates = false }, onLibraryChanged = ::changed)
    if (exports) XmpExportsScreen(server, onClose = { exports = false })
    if (selecting) BulkAssetsScreen(server, filters, count ?: 0L, ::changed, onClose = { selecting = false })
    viewer?.let { request -> PagedMediaViewer(request, onClose = { viewer = null }, onRemoteChanged = ::changed) }
}

/** The user already confirmed the frozen operation before reaching this password gate. */
@Composable
internal fun PrivateMutationGate(server: PhotoTubeServer, onClose: () -> Unit, onAuthorized: (PhotoTubeServer) -> Unit) {
    PrivateAccessScreen(server, onClose) { isolated, _ ->
        LaunchedEffect(isolated) { onAuthorized(isolated) }
        ManagementPage("正在处理私密操作", onClose, dismissEnabled = false, secure = true) {
            GlassInlineProgress()
            Text("等待服务器确认…", color = AppTheme.colors.secondary, fontSize = 14.sp)
        }
    }
}
