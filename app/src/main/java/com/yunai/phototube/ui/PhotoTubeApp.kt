package com.yunai.phototube.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.data.ConnectionStage
import com.yunai.phototube.data.PhotoWallViewModel
import com.yunai.phototube.glass.BindGlassTiltSensor
import com.yunai.phototube.glass.GlassSprings
import com.yunai.phototube.glass.GlassTiltState
import com.yunai.phototube.glass.LiquidActionGroup
import com.yunai.phototube.glass.LiquidButton
import com.yunai.phototube.glass.LocalGlassAppearance
import com.yunai.phototube.glass.LocalGlassTilt
import com.yunai.phototube.glass.LocalPageBackdrop
import com.yunai.phototube.glass.LocalReduceMotion
import com.yunai.phototube.ui.icons.FilterList
import com.yunai.phototube.ui.media.PagedMediaViewer
import com.yunai.phototube.ui.media.PagedViewerSession
import com.yunai.phototube.ui.remote.BulkAssetsScreen
import com.yunai.phototube.ui.remote.ConnectionScreen
import com.yunai.phototube.ui.remote.LibraryTool
import com.yunai.phototube.ui.remote.LibraryToolScreen
import com.yunai.phototube.ui.remote.RemoteAlbums
import com.yunai.phototube.ui.remote.RemotePhotoWall
import com.yunai.phototube.ui.remote.SystemSettings
import com.yunai.phototube.ui.state.ConfigurationStateStore
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.LocalThemeController
import com.yunai.phototube.ui.theme.PhotoTubeTheme
import kotlinx.coroutines.launch

@Composable
fun PhotoTubeApp() {
    PhotoTubeTheme { PhotoTubeContent() }
}

@Composable
internal fun PhotoTubeContent(wall: PhotoWallViewModel = viewModel()) {
    val configurationState: ConfigurationStateStore = viewModel()
    val theme = LocalThemeController.current
    val dark = LocalDarkTheme.current
    val reduce = LocalReduceMotion.current
    val tiltState = remember { GlassTiltState(45f) }
    val backdrop = rememberLayerBackdrop()
    val chrome = remember { BrowseChromeState() }
    BindGlassTiltSensor(tiltState, enabled = !reduce)

    CompositionLocalProvider(
        LocalGlassAppearance provides theme.glass,
        LocalGlassTilt provides tiltState,
        LocalPageBackdrop provides backdrop,
        LocalBrowseChrome provides chrome,
    ) {
        val ready = wall.stage == ConnectionStage.READY
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var panel by rememberSaveable { mutableStateOf<String?>(null) }
        var libraryTool by rememberSaveable { mutableStateOf<LibraryTool?>(null) }
        var albumRevision by rememberSaveable { mutableIntStateOf(0) }
        var createAlbum by rememberSaveable { mutableStateOf(false) }
        var showVideo by rememberSaveable { mutableStateOf(false) }
        var haptics by rememberSaveable { mutableStateOf(true) }
        var remoteViewer by rememberConfigurationState(wall.server, enabled = ready) {
            mutableStateOf<PagedViewerSession?>(null)
        }
        LaunchedEffect(wall.stage, wall.server) {
            if (!ready) {
                remoteViewer = null; libraryTool = null; panel = null; chrome.compact = false
                configurationState.clear()
            }
        }

        if (!ready) {
            ConnectionScreen(wall)
            return@CompositionLocalProvider
        }

        var query by rememberSaveable { mutableStateOf("") }
        var albumQuery by rememberSaveable { mutableStateOf("") }
        val libraryState = rememberLazyListState()
        val searchListState = rememberLazyListState()
        var bulkSelectedId by rememberSaveable { mutableStateOf<String?>(null) }
        var bulkRowKey by rememberSaveable { mutableStateOf<String?>(null) }
        var bulkRowOffset by rememberSaveable { mutableIntStateOf(0) }
        var searchIndex by rememberSaveable { mutableIntStateOf(0) }
        var searchOffset by rememberSaveable { mutableIntStateOf(0) }
        var searchCompact by rememberSaveable { mutableStateOf(false) }
        var restoreSearch by remember { mutableStateOf(false) }
        val focusManager = LocalFocusManager.current
        val scope = rememberCoroutineScope()
        val cornerInsets = rememberCornerInsets()
        val tabHaptics = rememberTabHaptics()
        val scrollModifier = rememberBrowseScrollModifier(chrome)
        val glassStrength = theme.opacity

        fun beginSearch() {
            if (tab == 0) {
                wall.beginSearch()
                searchIndex = libraryState.firstVisibleItemIndex
                searchOffset = libraryState.firstVisibleItemScrollOffset
            }
            searchCompact = chrome.compact
            panel = "search"
        }

        fun endSearch() {
            wall.endSearch(); query = ""; albumQuery = ""; panel = null; restoreSearch = true
        }

        LaunchedEffect(query, albumQuery, panel, restoreSearch) {
            if (restoreSearch) {
                if (tab == 0) libraryState.scrollToItem(searchIndex, searchOffset)
                chrome.compact = searchCompact; restoreSearch = false
            } else if (panel == "search") {
                searchListState.scrollToItem(0)
            }
        }

        val searchMessage = librarySearchMessage(wall, query, panel == "search" && tab == 0)
        fun selectTab(index: Int) {
            if (index != tab && haptics) tabHaptics.tick()
            chrome.compact = false
            tab = index
        }

        fun reselectTab() {
            chrome.requestScrollToTop()
            if (tab == 0) scope.launch { libraryState.animateScrollToItem(0) }
        }

        val toolbarTint = if (dark) Color(0xFF282C36).copy(alpha = (glassStrength + 0.14f).coerceIn(0.28f, 0.56f))
        else Color(0xFFF6F7FA).copy(alpha = (glassStrength + 0.40f).coerceIn(0.56f, 0.82f))

        Box(Modifier.fillMaxSize().background(AppTheme.colors.background).then(if (panel == "filter") Modifier.clearAndSetSemantics {} else Modifier)) {
            Crossfade(
                targetState = tab,
                modifier = Modifier.fillMaxSize().layerBackdrop(backdrop),
                animationSpec = tween(190, easing = FastOutSlowInEasing),
                label = "library-albums",
            ) { visibleTab ->
                if (visibleTab == 0) {
                    RemotePhotoWall(
                        vm = wall,
                        topInset = cornerInsets.top,
                        modifier = scrollModifier.background(AppTheme.colors.background),
                        searchMessage = searchMessage,
                        showSearchMessage = false,
                        listState = if (panel == "search") searchListState else libraryState,
                        onSelect = {
                            val state = if (panel == "search") searchListState else libraryState
                            val visible = state.layoutInfo.visibleItemsInfo
                            val anchor = if (visible.any { it.key == "title" }) null else visible.firstOrNull { it.key.toString().startsWith("row-") }
                            bulkSelectedId = null; bulkRowKey = anchor?.key as? String; bulkRowOffset = anchor?.offset?.let { -it } ?: 0
                            panel = "bulk-assets"
                        },
                        onSelectAsset = { id, key, offset ->
                            bulkSelectedId = id; bulkRowKey = key; bulkRowOffset = offset; panel = "bulk-assets"
                        },
                        viewerSession = remoteViewer,
                        selectionActionVisible = panel != "filter",
                    ) { session -> focusManager.clearFocus(); remoteViewer = session }
                } else {
                    RemoteAlbums(
                        server = wall.server, ready = true, topInset = cornerInsets.top,
                        modifier = scrollModifier.background(AppTheme.colors.background),
                        query = albumQuery, searchActive = panel == "search", revision = albumRevision,
                        onLibraryTool = { libraryTool = it }, createRequested = createAlbum,
                        onCreateConsumed = { createAlbum = false }, onLibraryChanged = wall::refresh,
                        onConnect = { tab = 0; wall.configure() },
                    )
                }
            }

            val statusHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            Box(
                Modifier.fillMaxWidth().height(statusHeight + 24.dp).background(
                    Brush.verticalGradient(
                        0f to AppTheme.colors.background.copy(alpha = 0.94f),
                        0.68f to AppTheme.colors.background.copy(alpha = 0.65f),
                        1f to Color.Transparent,
                    ),
                ),
            )

            Toolbar(
                backdrop = backdrop,
                surfaceColor = toolbarTint,
                modifier = Modifier.align(Alignment.TopCenter).absolutePadding(left = cornerInsets.left, right = cornerInsets.right, top = cornerInsets.top),
                onCreateAlbum = { createAlbum = true },
                filterActive = wall.filters.active,
                isLibrary = tab == 0,
                actionVisible = panel != "filter" && panel != "search",
                onAction = { panel = if (tab == 0) "filter" else "settings" },
            )

            AnimatedVisibility(
                visible = panel != "search",
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                enter = if (reduce) EnterTransition.None else fadeIn(tween(170)) + slideInVertically(GlassSprings.snappyIntOffset()) { it / 2 },
                exit = if (reduce) ExitTransition.None else fadeOut(tween(110)) + slideOutVertically(tween(120)) { it / 2 },
            ) {
                LiquidBrowseDock(
                    selectedTab = tab,
                    onSelectTab = ::selectTab,
                    onReselectTab = ::reselectTab,
                    onSearchClick = ::beginSearch,
                    searchLabel = if (tab == 0) "搜索图库" else "搜索相册",
                    compact = chrome.compact,
                    backdrop = backdrop,
                    insets = cornerInsets,
                    opacity = glassStrength,
                )
            }
        }

        val activeBadge = if (tab == 0 && query.isNotBlank()) when {
            searchMessage != null -> searchMessage
            wall.error != null -> "搜索失败"
            wall.busy -> "搜索中…"
            else -> "${wall.groups.sumOf { it.count }} 项"
        } else null

        SearchDock(
            expanded = panel == "search",
            library = tab == 0,
            value = if (tab == 0) query else albumQuery,
            onValue = { if (tab == 0) query = it else albumQuery = it },
            onClose = ::endSearch,
            backdrop = backdrop,
            insets = cornerInsets,
            opacity = glassStrength,
            statusBadge = activeBadge,
        )

        if (panel == "filter") FilterMenu(backdrop, cornerInsets, glassStrength, wall.filters, wall::updateFilters, { panel = null }, wall.server)
        if (panel == "bulk-assets") wall.server?.let { api ->
            BulkAssetsScreen(api, wall.filters, wall.groups.sumOf { it.count }, wall::refresh, { panel = null },
                wall.groups, wall.pageFlow, bulkRowKey, bulkRowOffset, bulkSelectedId)
        }
        if (panel == "settings") {
            SettingsScreen(
                haptics, { haptics = it }, wall.filters.favorite == true,
                { wall.updateFilters(wall.filters.copy(favorite = if (it) true else null)) }, true, {},
                glassStrength, theme::updateOpacity,
                onServer = { panel = null; tab = 0; wall.configure() },
                onLibraryTool = wall.server?.let { { libraryTool = it } },
                onRemoteSettings = { panel = "server-settings" },
                onAppearance = theme::updateGlass, onVideo = { showVideo = true }, onClose = { panel = null },
            )
        }
        libraryTool?.let { tool -> wall.server?.let { api -> LibraryToolScreen(tool, api, { albumRevision++; wall.refresh() }, { libraryTool = null }) } }
        if (panel == "server-settings") wall.server?.let { api -> SystemSettings(api, { wall.signedOut(); panel = null; tab = 0 }, { panel = "settings" }) }
        if (showVideo) VideoGlassPreview(glassStrength) { showVideo = false }
        remoteViewer?.let { req -> PagedMediaViewer(req, onClose = { remoteViewer = null }, onRemoteChanged = wall::refresh) }
        BackHandler(panel == null && libraryTool == null && remoteViewer == null && (tab != 0 || query.isNotEmpty())) { tab = 0; query = "" }
    }
}

@Composable
private fun Toolbar(
    backdrop: Backdrop, surfaceColor: Color, modifier: Modifier = Modifier,
    isLibrary: Boolean, onCreateAlbum: () -> Unit, filterActive: Boolean = false,
    actionVisible: Boolean = true, onAction: () -> Unit,
) {
    val colors = AppTheme.colors
    Row(modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        if (actionVisible && !isLibrary) {
            LiquidActionGroup(backdrop, surfaceColor, Modifier.height(42.dp).testTag("album-toolbar")) {
                IconButton(onCreateAlbum, Modifier.size(42.dp).testTag("create-album-button")) {
                    Icon(Icons.Rounded.Add, "新建相册", Modifier.size(21.dp), tint = colors.text)
                }
                Spacer(Modifier.width(0.5.dp).height(18.dp).background(colors.separator))
                IconButton(onAction, Modifier.size(42.dp).testTag("settings-button")) {
                    Icon(Icons.Outlined.Settings, "设置", Modifier.size(20.dp), tint = colors.text)
                }
            }
        }
        if (actionVisible && isLibrary) {
            LiquidButton(
                onClick = onAction,
                backdrop = backdrop,
                surfaceColor = if (filterActive) colors.accent.copy(alpha = 0.24f) else surfaceColor,
                shape = CircleShape,
                horizontalPadding = 0.dp,
                minHeight = 42.dp,
                small = true,
                modifier = Modifier.size(42.dp).testTag("filter-button").semantics { contentDescription = "筛选" },
            ) {
                Icon(Icons.Rounded.FilterList, null, Modifier.size(20.dp), tint = if (filterActive) colors.accent else colors.text)
            }
        }
    }
}
