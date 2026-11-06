package com.yunai.phototube.ui.remote

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Add
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.paging.*
import androidx.paging.compose.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.yunai.phototube.data.*
import com.yunai.phototube.ui.*
import com.yunai.phototube.ui.media.*
import com.yunai.phototube.ui.state.rememberConfigurationState
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.*
import java.util.UUID

@Composable
internal fun PeopleScreen(server:PhotoTubeServer,onChanged:()->Unit,onClose:()->Unit) {
    val scene=rememberLayerBackdrop()
    val repository=remember(server) {PeopleRepository(server)}
    var keyword by rememberSaveable {mutableStateOf("")}
    var query by remember {mutableStateOf(keyword.trim())}
    var sort by rememberSaveable {mutableStateOf("newest")}
    var minimum by rememberSaveable {mutableIntStateOf(0)}
    var page by rememberSaveable {mutableIntStateOf(1)}
    var result by remember {mutableStateOf<PersonNumberPage?>(null)}
    var revision by remember {mutableIntStateOf(0)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var selected by rememberConfigurationState(server) {mutableStateOf<RemotePerson?>(null)}
    var creating by remember {mutableStateOf(false)}
    var name by rememberSaveable {mutableStateOf("")}
    var saved by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(keyword) {delay(300);if(query!=keyword.trim()) {query=keyword.trim();page=1;result=null}}
    LaunchedEffect(query,sort,minimum,page,revision,selected?.id) {
        if(selected!=null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            busy=true;error=null
            try {result=repository.page(query,page,sort,minimum)} catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}
            awaitCancellation()
        }
    }
    ManagementPage("人物",onClose,scrollable=false,compactHeader=true,overlay={scene ->
        ManagementRefreshAction(scene,!busy,compact=true) {revision++}
        if(creating) GlassConfirmation(scene,title="新建人物",message="人物名称可以重复，请按实际人物区分。",confirmLabel="创建",busy=busy,
            confirmEnabled=name.trim().codePointCount(0,name.trim().length) in 1..120,closeOnConfirm=false,closeRequested=saved,
            onDismiss={creating=false;saved=false},details={enabled ->
                GlassTextField(name,{name=it},"姓名",enabled=enabled)
                error?.let {Text(it,color=AppTheme.colors.text)}
            },onConfirm={busy=true;error=null;scope.launch {
                try {selected=repository.create(name);saved=true;revision++;onChanged()}
                catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}
            }})
    }) {
        GlassTextField(keyword,{if(it.codePointCount(0,it.length)<=120) keyword=it},"搜索人物")
        LazyColumn(Modifier.weight(1f).layerBackdrop(scene).testTag("people-list"),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item {
                val sorts=listOf("newest" to "最新", "oldest" to "最早", "name_asc" to "姓名升序", "name_desc" to "姓名降序", "most_assets" to "媒体最多")
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    CompactChoiceMenu(sorts.first {it.first==sort}.second,scene,buildList {
                        sorts.forEach {(value,label) ->add(GlassMenuAction(label,section="排序",icon=if(sort==value) Icons.Rounded.Check else null) {sort=value;page=1;result=null})}
                        add(GlassMenuAction("仅显示有媒体的人物",section="筛选",icon=if(minimum>0) Icons.Rounded.Check else null) {minimum=if(minimum>0) 0 else 1;page=1;result=null})
                    })
                    if(minimum>0) Text("有媒体",color=AppTheme.colors.secondary,style=MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.weight(1f))
                    IconButton({name="";error=null;creating=true},enabled=!busy) {Icon(Icons.Rounded.Add,"新建人物",tint=AppTheme.colors.accent)}
                }
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let {Text(it,color=AppTheme.colors.text);GlassSettingsAction("重试",{revision++},enabled=!busy)}
            }
            items(result?.items.orEmpty(),key={it.id}) {person ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(AppTheme.colors.group).clickable {selected=person}.padding(12.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(AppTheme.colors.subtle),contentAlignment=Alignment.Center) {
                        person.cover?.let {AssetThumbnail(it,server,Modifier.fillMaxSize())} ?: Text(person.name.take(1),color=AppTheme.colors.secondary)
                    }
                    Column(Modifier.weight(1f)) {Text(person.name,color=AppTheme.colors.text);Text(person.countLabel,color=AppTheme.colors.secondary,style=MaterialTheme.typography.bodySmall)}
                }
            }
            result?.let {current -> item {
                if(current.items.isEmpty()) Text("没有匹配的人物",color=AppTheme.colors.secondary)
                Text("共 ${current.total} 人 · 第 ${current.page} / ${current.totalPages.coerceAtLeast(1)} 页",color=AppTheme.colors.secondary)
                if(current.totalPages>1) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {GlassSettingsAction("上一页",{page=current.page-1;result=null},enabled=!busy && current.page>1)}
                    Box(Modifier.weight(1f)) {GlassSettingsAction("下一页",{page=current.page+1;result=null},enabled=!busy && current.page<current.totalPages)}
                }
            } }
        }
    }
    selected?.let {person -> PersonGallery(repository,person,onChanged={revision++;onChanged()},onClose={selected=null})}
}

@Composable
private fun PersonGallery(repository:PeopleRepository,initial:RemotePerson,onChanged:()->Unit,onClose:()->Unit) {
    var person by rememberConfigurationState(repository.server to initial.id) {mutableStateOf(initial)}
    var name by rememberSaveable(initial.id) {mutableStateOf(initial.name)}
    var rename by remember {mutableStateOf(false)}
    var merged by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var saved by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    var revision by remember {mutableIntStateOf(0)}
    LaunchedEffect(revision) {try {person=repository.person(person.id)} catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} }
    val flow=remember(repository,person.id,revision) {Pager(PagingConfig(100,enablePlaceholders=false,maxSize=500)) {AlbumPagingSource {repository.assets(person.id,it)}}.flow}
    val media=flow.collectAsLazyPagingItems()
    var viewer by rememberConfigurationState(repository.server to person.id) {mutableStateOf<PagedViewerSession?>(null)}
    BindPagedViewer(viewer,media) {it}
    val bounds=remember {mutableMapOf<String,Rect>()}
    ManagementPage(person.name,onClose,scrollable=false,compactHeader=true,overlay={scene ->
        if(rename) GlassConfirmation(scene,title="修改姓名",message="仅修改显示姓名，不改变来源身份。",confirmLabel="保存",busy=busy,
            confirmEnabled=name.trim().codePointCount(0,name.trim().length) in 1..120,closeOnConfirm=false,closeRequested=saved,
            onDismiss={rename=false;saved=false},details={enabled ->GlassTextField(name,{name=it},"姓名",enabled=enabled);error?.let {Text(it,color=AppTheme.colors.text)}},onConfirm={
                busy=true;error=null;scope.launch {try {person=repository.rename(person.id,name);saved=true;onChanged()}
                    catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}}
            })
    }) {
        Text(person.countLabel,color=AppTheme.colors.secondary)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {GlassSettingsAction("改名",{name=person.name;rename=true})}
            Box(Modifier.weight(1f)) {GlassSettingsAction("合并人物",{merged=true})}
        }
        error?.let {Text(it,color=AppTheme.colors.text)}
        BoxWithConstraints(Modifier.weight(1f)) {
            val width=maxWidth.value
            val rows=remember(media.itemSnapshotList,width) {photoWallRows(media.itemSnapshotList.items.map {WallEntry.Asset(it)},width,width/3,PhotoWallMetrics.gap.value).filterIsInstance<PhotoWallRow.Photos>()}
            LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(PhotoWallMetrics.gap)) {
                items(rows,key={it.key}) {row ->
                    // Access the paging item so approaching the last visible row requests the next page.
                    if(viewer==null) row.photos.lastOrNull()?.let {media[it.index]}
                    Row(Modifier.fillMaxWidth().height(row.height.dp),horizontalArrangement=Arrangement.spacedBy(PhotoWallMetrics.gap)) {
                        row.photos.forEach {tile -> AssetThumbnail(tile.asset,repository.server,Modifier.width((row.height*tile.ratio).dp).fillMaxHeight()
                            .mediaBounds(tile.asset.id,bounds).clickable {viewer=PagedViewerSession.create(media,{it},repository.server,tile.asset,bounds)}) }
                    }
                }
                item {
                    val failure=(media.loadState.refresh as? LoadState.Error) ?: (media.loadState.append as? LoadState.Error)
                    if(failure!=null) {Text(failure.error.message ?: "读取失败",color=AppTheme.colors.text);GlassSettingsAction("重试",media::retry)}
                    if(media.loadState.refresh is LoadState.Loading || media.loadState.append is LoadState.Loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(media.loadState.refresh is LoadState.NotLoading && media.itemCount==0) Text("还没有关联的照片或视频",color=AppTheme.colors.secondary)
                }
            }
        }
    }
    viewer?.let {PagedMediaViewer(it,onClose={viewer=null},onRemoteChanged={media.refresh();revision++;onChanged()})}
    if(merged) MergePeopleScreen(repository,person,onMerged={person=it;merged=false;revision++;onChanged()},onClose={merged=false})
}

/** Bounded picker preserves selections outside the visible search/page. */
@Composable
internal fun PeoplePicker(repository:PeopleRepository,selected:Set<String>,enabled:Boolean,excluded:Set<String> = emptySet(),onPick:(RemotePerson)->Unit) {
    var keyword by rememberSaveable {mutableStateOf("")}
    var query by remember {mutableStateOf(keyword.trim())}
    LaunchedEffect(keyword) {delay(250);query=keyword.trim()}
    val flow=remember(repository,query) {Pager(PagingConfig(100,enablePlaceholders=false,maxSize=500)) {AlbumPagingSource {repository.list(query,it)}}.flow}
    val rows=flow.collectAsLazyPagingItems()
    Column(Modifier.fillMaxSize()) {
        GlassTextField(keyword,{if(it.codePointCount(0,it.length)<=120) keyword=it},"搜索人物",enabled=enabled)
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(vertical=8.dp)) {
            items(rows.itemCount,key=rows.itemKey {it.id}) {index -> rows[index]?.takeIf {it.id !in excluded}?.let {person ->
                GlassOptionRow("${person.name} · ${person.countLabel}",person.id in selected,{onPick(person)},enabled=enabled)
            } }
            item {
                val error=(rows.loadState.refresh as? LoadState.Error) ?: (rows.loadState.append as? LoadState.Error)
                if(error!=null) {Text(error.error.message ?: "读取失败",color=AppTheme.colors.text);GlassSettingsAction("重试",rows::retry)}
                if(rows.loadState.refresh is LoadState.Loading || rows.loadState.append is LoadState.Loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(rows.loadState.refresh is LoadState.NotLoading && rows.itemCount==0) Text("没有匹配的人物",color=AppTheme.colors.secondary)
            }
        }
    }
}

@Composable
private fun MergePeopleScreen(repository:PeopleRepository,target:RemotePerson,onMerged:(RemotePerson)->Unit,onClose:()->Unit) {
    var sources by rememberConfigurationState(repository.server to target.id) {mutableStateOf<Map<String,RemotePerson>>(emptyMap())}
    var requestId by rememberSaveable(target.id) {mutableStateOf(UUID.randomUUID().toString())}
    var attempted by rememberSaveable {mutableStateOf(false)}
    var confirm by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var result by remember {mutableStateOf<RemotePerson?>(null)}
    val scope=rememberCoroutineScope()
    ManagementPage("合并人物",onClose,dismissEnabled=!busy,scrollable=false,compactHeader=true,overlay={scene ->
        if(confirm) GlassConfirmation(scene,title="合并到“${target.name}”？",message="来源：${sources.values.joinToString("、") {it.name}}。目标姓名保留，关联媒体与来源身份去重合并。目前不能撤销。",
            confirmLabel="确认合并",busy=busy,closeOnConfirm=false,closeRequested=result!=null,
            onDismiss={confirm=false;result?.let(onMerged)},details={error?.let {Text(it,color=AppTheme.colors.text)}},onConfirm={
                attempted=true;busy=true;error=null;scope.launch {try {result=repository.merge(target.id,sources.keys,requestId)}
                    catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message} finally {busy=false}}
            })
    }) {
        Text("保留人物：${target.name}",color=AppTheme.colors.text)
        Text("已选择 ${sources.size} 人（最多 50）。选择要归入此人的其他记录。",color=AppTheme.colors.secondary)
        GlassSettingsAction(if(attempted) "重试同一次合并" else "合并所选人物",{confirm=true},enabled=!busy && sources.isNotEmpty())
        if(attempted) Text("上一次结果尚未确认，保持选择不变。可返回人物列表刷新核对。",color=AppTheme.colors.secondary)
        Box(Modifier.weight(1f)) {PeoplePicker(repository,sources.keys,!busy && !attempted,setOf(target.id)) {person ->
            if(person.id in sources) sources=sources-person.id else if(sources.size<50) sources=sources+(person.id to person)
            requestId=UUID.randomUUID().toString()
        } }
    }
}
