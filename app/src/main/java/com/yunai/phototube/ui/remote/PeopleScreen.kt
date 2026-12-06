package com.yunai.phototube.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.data.AlbumPagingSource
import com.yunai.phototube.data.PeopleRepository
import com.yunai.phototube.data.PersonNumberPage
import com.yunai.phototube.data.PhotoTubeServer
import com.yunai.phototube.data.RemotePerson
import com.yunai.phototube.data.WallEntry
import com.yunai.phototube.glass.LiquidButton
import com.yunai.phototube.glass.glassClickable
import com.yunai.phototube.ui.GlassActionMenu
import com.yunai.phototube.ui.GlassConfirmation
import com.yunai.phototube.ui.GlassEmptyState
import com.yunai.phototube.ui.GlassErrorBanner
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.ui.GlassPaginationBar
import com.yunai.phototube.ui.GlassPillTab
import com.yunai.phototube.ui.GlassTextField
import com.yunai.phototube.ui.media.BindPagedViewer
import com.yunai.phototube.ui.media.MediaIcon
import com.yunai.phototube.ui.media.MediaSymbol
import com.yunai.phototube.ui.media.PagedMediaViewer
import com.yunai.phototube.ui.media.PagedViewerSession
import com.yunai.phototube.ui.media.mediaBounds
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun PeopleScreen(server: PhotoTubeServer, onChanged: () -> Unit, onClose: () -> Unit) {
    val gridBackdrop = rememberLayerBackdrop()
    val repository = remember(server) { PeopleRepository(server) }
    var keyword by rememberSaveable { mutableStateOf("") }
    var query by remember { mutableStateOf(keyword.trim()) }
    var sort by rememberSaveable { mutableStateOf("newest") }
    var minimum by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(1) }
    var result by remember { mutableStateOf<PersonNumberPage?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by rememberConfigurationState(server) { mutableStateOf<RemotePerson?>(null) }
    var creating by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dark = LocalDarkTheme.current
    val glassTint = if (dark) Color(0xFF14161D).copy(alpha = 0.34f) else Color(0xFFF6F7FA).copy(alpha = 0.64f)

    LaunchedEffect(keyword) { delay(280); if (query != keyword.trim()) { query = keyword.trim(); page = 1; result = null } }
    LaunchedEffect(query, sort, minimum, page, revision, selected?.id) {
        if (selected != null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            busy = true; error = null
            try { result = repository.page(query, page, sort, minimum) }
            catch (c: CancellationException) { throw c }
            catch (e: Exception) { error = e.message }
            finally { busy = false }
            awaitCancellation()
        }
    }

    ManagementPage(
        title = "人物",
        onClose = onClose,
        scrollable = false,
        compactHeader = true,
        trailingActions = { scene ->
            LiquidButton({ name = ""; error = null; creating = true }, scene, Modifier.size(42.dp).semantics { contentDescription = "新建人物" },
                horizontalPadding = 0.dp, minHeight = 42.dp, small = true, enabled = !busy, surfaceColor = glassTint) {
                Icon(Icons.Rounded.Add, null, Modifier.size(20.dp), tint = AppTheme.colors.text)
            }
            LiquidButton({ revision++ }, scene, Modifier.size(42.dp).semantics { contentDescription = "刷新" },
                horizontalPadding = 0.dp, minHeight = 42.dp, small = true, enabled = !busy, surfaceColor = glassTint) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(19.dp), tint = AppTheme.colors.text)
            }
        },
        overlay = { scene ->
            if (creating) GlassConfirmation(
                scene, title = "新建人物", message = "", confirmLabel = "创建", busy = busy,
                confirmEnabled = name.trim().codePointCount(0, name.trim().length) in 1..120,
                closeOnConfirm = false, closeRequested = saved,
                onDismiss = { creating = false; saved = false },
                details = { enabled ->
                    GlassTextField(name, { name = it }, "姓名", enabled = enabled)
                    error?.let { Text(it, color = AppTheme.colors.destructive, fontSize = 13.sp) }
                },
                onConfirm = {
                    busy = true; error = null
                    scope.launch {
                        try { selected = repository.create(name); saved = true; revision++; onChanged() }
                        catch (c: CancellationException) { throw c }
                        catch (e: Exception) { error = e.message }
                        finally { busy = false }
                    }
                },
            )
        },
    ) {
        GlassTextField(
            keyword, { if (it.codePointCount(0, it.length) <= 120) keyword = it },
            label = "", placeholder = "搜索人物",
            leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)) },
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).layerBackdrop(gridBackdrop).testTag("people-list"),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val sorts = listOf("newest" to "最新", "oldest" to "最早", "name_asc" to "姓名 A–Z", "name_desc" to "姓名 Z–A", "most_assets" to "媒体最多")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CompactChoiceMenu(sorts.first { it.first == sort }.second, gridBackdrop, sorts.map { (v, l) ->
                            GlassMenuAction(l, icon = if (sort == v) Icons.Rounded.Check else null) { sort = v; page = 1; result = null }
                        })
                        GlassPillTab("仅有媒体", selected = minimum > 0, onClick = { minimum = if (minimum > 0) 0 else 1; page = 1; result = null })
                    }
                    if (busy) GlassInlineProgress()
                    error?.let { GlassErrorBanner(it, onRetry = { revision++ }) }
                }
            }
            items(result?.items.orEmpty(), key = { it.id }) { person ->
                CircularPersonTile(person, server) { selected = person }
            }
            result?.let { current ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        if (current.items.isEmpty()) GlassEmptyState("没有匹配的人物", icon = Icons.Outlined.Person)
                        else GlassPaginationBar(
                            page = current.page,
                            totalPages = current.totalPages,
                            summary = "共 ${current.total} 人",
                            enabled = !busy,
                            onPrevious = { page = current.page - 1; result = null },
                            onNext = { page = current.page + 1; result = null },
                        )
                    }
                }
            }
        }
    }
    selected?.let { person -> PersonGallery(repository, person, onChanged = { revision++; onChanged() }, onClose = { selected = null }) }
}

@Composable
private fun CircularPersonTile(person: RemotePerson, server: PhotoTubeServer, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    val coverUrl = person.cover?.let(server::thumbnail)
    Column(
        Modifier.fillMaxWidth().glassClickable(role = Role.Button, pressedScale = 0.94f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape)
                .background(colors.subtle)
                .border(0.6.dp, if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (coverUrl != null) {
                AsyncImage(coverUrl, person.name, imageLoader = server.imageLoader, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
            } else {
                Text(person.name.take(1), color = colors.tertiary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(person.name, color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(person.countLabel, color = colors.tertiary, fontSize = 11.5.sp, style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PersonGallery(repository: PeopleRepository, initial: RemotePerson, onChanged: () -> Unit, onClose: () -> Unit) {
    var person by rememberConfigurationState(repository.server to initial.id) { mutableStateOf(initial) }
    var name by rememberSaveable(initial.id) { mutableStateOf(initial.name) }
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var merged by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    val dark = LocalDarkTheme.current
    val glassTint = if (dark) Color(0xFF14161D).copy(alpha = 0.34f) else Color(0xFFF6F7FA).copy(alpha = 0.64f)

    LaunchedEffect(revision) {
        try { person = repository.person(person.id) }
        catch (c: CancellationException) { throw c }
        catch (e: Exception) { error = e.message }
    }
    val flow = remember(repository, person.id, revision) {
        Pager(PagingConfig(100, enablePlaceholders = false, maxSize = 500)) { AlbumPagingSource { repository.assets(person.id, it) } }.flow
    }
    val media = flow.collectAsLazyPagingItems()
    var viewer by rememberConfigurationState(repository.server to person.id) { mutableStateOf<PagedViewerSession?>(null) }
    BindPagedViewer(viewer, media) { it }
    val bounds = remember { mutableMapOf<String, Rect>() }
    val headerPad = (PhotoWallMetrics.headerInset - PhotoWallMetrics.horizontalInset).coerceAtLeast(0.dp)

    ManagementPage(
        title = person.name,
        onClose = onClose,
        scrollable = false,
        compactHeader = true,
        horizontalInset = PhotoWallMetrics.horizontalInset,
        trailingActions = { scene ->
            Box {
                LiquidButton({ menu = true }, scene, Modifier.size(42.dp).semantics { contentDescription = "人物选项" },
                    horizontalPadding = 0.dp, minHeight = 42.dp, small = true, surfaceColor = glassTint) {
                    MediaIcon(MediaSymbol.MORE, AppTheme.colors.text)
                }
                GlassActionMenu(menu, { menu = false }, scene, listOf(
                    GlassMenuAction("改名", icon = Icons.Rounded.Edit) { name = person.name; rename = true },
                    GlassMenuAction("合并人物", icon = Icons.Outlined.Person) { merged = true },
                ))
            }
        },
        overlay = { scene ->
            if (rename) GlassConfirmation(
                scene, title = "修改姓名", message = "", confirmLabel = "保存", busy = busy,
                confirmEnabled = name.trim().codePointCount(0, name.trim().length) in 1..120,
                closeOnConfirm = false, closeRequested = saved,
                onDismiss = { rename = false; saved = false },
                details = { enabled ->
                    GlassTextField(name, { name = it }, "姓名", enabled = enabled)
                    error?.let { Text(it, color = AppTheme.colors.destructive, fontSize = 13.sp) }
                },
                onConfirm = {
                    busy = true; error = null
                    scope.launch {
                        try { person = repository.rename(person.id, name); saved = true; onChanged() }
                        catch (c: CancellationException) { throw c }
                        catch (e: Exception) { error = e.message }
                        finally { busy = false }
                    }
                },
            )
        },
    ) {
        Text(person.countLabel, color = AppTheme.colors.tertiary, fontSize = 13.sp, style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.padding(horizontal = headerPad))
        error?.let { GlassErrorBanner(it, Modifier.padding(horizontal = headerPad)) }
        BoxWithConstraints(Modifier.weight(1f)) {
            val width = maxWidth.value
            val rows = remember(media.itemSnapshotList, width) {
                photoWallRows(media.itemSnapshotList.items.map { WallEntry.Asset(it) }, width, width / 3, PhotoWallMetrics.gap.value).filterIsInstance<PhotoWallRow.Photos>()
            }
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap)) {
                items(rows, key = { it.key }) { row ->
                    if (viewer == null) row.photos.lastOrNull()?.let { media[it.index] }
                    Row(Modifier.fillMaxWidth().height(row.height.dp), horizontalArrangement = Arrangement.spacedBy(PhotoWallMetrics.gap)) {
                        row.photos.forEach { tile ->
                            AssetThumbnail(
                                tile.asset, repository.server,
                                Modifier.width((row.height * tile.ratio).dp).fillMaxHeight()
                                    .mediaBounds(tile.asset.id, bounds)
                                    .clickable { viewer = PagedViewerSession.create(media, { it }, repository.server, tile.asset, bounds) },
                            )
                        }
                    }
                }
                item {
                    val fail = (media.loadState.refresh as? LoadState.Error) ?: (media.loadState.append as? LoadState.Error)
                    if (fail != null) GlassErrorBanner(fail.error.message ?: "读取失败", Modifier.padding(headerPad), onRetry = media::retry)
                    if (media.loadState.refresh is LoadState.Loading || media.loadState.append is LoadState.Loading) GlassInlineProgress(Modifier.padding(headerPad))
                    if (media.loadState.refresh is LoadState.NotLoading && media.itemCount == 0) GlassEmptyState("暂无关联媒体", icon = Icons.Outlined.Person)
                }
            }
        }
    }
    viewer?.let { PagedMediaViewer(it, onClose = { viewer = null }, onRemoteChanged = { media.refresh(); revision++; onChanged() }) }
    if (merged) MergePeopleScreen(repository, person, onMerged = { person = it; merged = false; revision++; onChanged() }, onClose = { merged = false })
}
