package com.yunai.phototube.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yunai.phototube.data.*
import com.yunai.phototube.glass.LocalGlassPalette
import com.yunai.phototube.ui.GlassSettingsAction
import com.yunai.phototube.ui.remote.PeoplePicker
import com.yunai.phototube.ui.theme.*
import kotlinx.coroutines.*

/** Edits MANUAL evidence only and stays inside the existing media detail window. */
@Composable
internal fun AssetPeoplePanel(source:RemoteMedia,onBusy:(Boolean)->Unit,onChanged:()->Unit) {
    val repository=remember(source.server) {PeopleRepository(source.server)}
    var people by remember(source.asset.id) {mutableStateOf<List<AssetPerson>?>(null)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var mustReload by remember {mutableStateOf(false)}
    var revision by remember {mutableIntStateOf(0)}
    val scope=rememberCoroutineScope()
    SideEffect {onBusy(busy)}
    DisposableEffect(Unit) {onDispose {onBusy(false)}}
    LaunchedEffect(source.asset.id,revision) {
        busy=true;error=null
        try {people=repository.assetPeople(source.asset.id);mustReload=false}
        catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message;mustReload=true;people=null} finally {busy=false}
    }
    fun toggle(id:String) {
        val current=people ?: return
        if(busy || mustReload) return
        val manual=manualPersonIds(current)
        val next=if(id in manual) manual-id else manual+id
        if(next.size>50) {error="最多人工关联 50 人";return}
        busy=true;error=null;scope.launch {
            try {people=repository.setPeople(source.asset.id,next);onChanged()}
            catch(c:CancellationException) {throw c} catch(e:Exception) {error=e.message;mustReload=true;people=null}
            finally {busy=false}
        }
    }
    val palette=createThemePalette(true,LocalThemeController.current.accent)
    CompositionLocalProvider(LocalAppColors provides palette.colors,LocalDarkTheme provides true,LocalGlassPalette provides palette.glass) {
        MaterialTheme(colorScheme=palette.scheme) {
            Column(Modifier.fillMaxSize().background(MediaColors.background).navigationBarsPadding().imePadding().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("选择或移除人工关联。文件名提取的关系保留，需在相册内调整提取规则。",color=MediaColors.secondary,style=MaterialTheme.typography.bodySmall)
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let {Text(it,color=MediaColors.text)}
                if(mustReload) GlassSettingsAction("重新读取关联",{revision++},enabled=!busy)
                if(!people.isNullOrEmpty()) LazyColumn(Modifier.fillMaxWidth().heightIn(max=168.dp)) {
                    items(people.orEmpty(),key={it.person.id}) {entry ->
                        Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(vertical=8.dp)) {
                                Text(entry.person.name,color=MediaColors.text)
                                Text(entry.sources.joinToString(" · ") {if(it=="MANUAL") "人工关联" else "文件名提取"},color=MediaColors.secondary,style=MaterialTheme.typography.bodySmall)
                            }
                            if("MANUAL" in entry.sources) TextButton({toggle(entry.person.id)},enabled=!busy && !mustReload) {Text("移除人工关联")}
                        }
                    }
                }
                Box(Modifier.weight(1f)) {PeoplePicker(repository,manualPersonIds(people.orEmpty()),!busy && people!=null && !mustReload) {toggle(it.id)}}
            }
        }
    }
}
