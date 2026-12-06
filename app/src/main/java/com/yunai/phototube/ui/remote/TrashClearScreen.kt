package com.yunai.phototube.ui.remote

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yunai.phototube.data.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.GlassInlineProgress
import com.yunai.phototube.ui.GlassPrimaryButton
import com.yunai.phototube.ui.GlassSecondaryButton

@Composable
internal fun TrashClearScreen(server:PhotoTubeServer,onChanged:()->Unit,onClose:()->Unit) {
    val context=LocalContext.current.applicationContext
    val controller=remember(server) {TrashClearController(context,TrashRepository(server),onChanged)}
    val state by controller.status.collectAsState()
    var confirm by remember {mutableStateOf(false)}
    var stopping by remember {mutableStateOf(false)}
    var closeRequested by remember {mutableStateOf(false)}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    DisposableEffect(controller,lifecycle) {
        val observer=LifecycleEventObserver {_,event -> if(event==Lifecycle.Event.ON_PAUSE) {
            confirm=false
            if(state.phase==TrashClearPhase.CLEARING) {controller.stopAfterBatch();stopping=true}
        }}
        lifecycle.addObserver(observer)
        onDispose {lifecycle.removeObserver(observer);controller.close()}
    }
    val running=state.phase==TrashClearPhase.CLEARING
    ManagementPage("清理全部回收站记录",onClose,dismissEnabled=!running,closeRequested=closeRequested,compactHeader=true,overlay={scene ->
        if(confirm) com.yunai.phototube.ui.GlassConfirmation(scene,title="清除 ${state.stats.total} 项记录？",
            message="不删原文件，已收集记录与缓存不可恢复。",
            confirmLabel="确认清除全部已收集记录",destructive=true,
            onConfirm={confirm=false;controller.execute()},onDismiss={confirm=false})
    }) {
        Text("仅清除记录与缓存，保留 NAS 原文件",color=AppTheme.colors.tertiary,fontSize=13.sp)
        ManagementGroup(when(state.phase) {TrashClearPhase.COLLECTING->"正在统计";TrashClearPhase.READY->if(state.stats.total==0L) "无需清理" else "待确认范围";TrashClearPhase.CLEARING->"正在分批清理";else->"处理结果"}) {
            Text("已收集 ${state.stats.total} 项",color=AppTheme.colors.text,fontSize=15.sp,style=TextStyle(fontFeatureSettings="tnum"))
            if(state.phase==TrashClearPhase.COLLECTING) GlassInlineProgress()
            if(running || state.phase==TrashClearPhase.FINISHED) {
                val progress by animateFloatAsState(if(state.stats.total>0) state.stats.processed.toFloat()/state.stats.total else 0f,tween(300),label="trash-clear-progress")
                GlassInlineProgress(progress={progress})
                Text("已清除 ${state.stats.succeeded} · 失败 ${state.stats.failed} · 未确认 ${state.stats.unknown} · 待处理 ${state.stats.pending}",color=AppTheme.colors.secondary,fontSize=13.sp,style=TextStyle(fontFeatureSettings="tnum"))
            }
            state.message?.let {Text(it,color=AppTheme.colors.text,fontSize=13.5.sp)}
            if(state.phase==TrashClearPhase.READY) Text(if(state.stats.total==0L) "回收站是空的" else "仅处理本次收集项，后续新增不受影响",color=AppTheme.colors.tertiary,fontSize=12.5.sp)
        }
        state.failures.forEach {failure -> ManagementGroup(failure.name) {Text(failure.reason,color=AppTheme.colors.secondary,fontSize=13.sp)} }
        if(state.stats.failed+state.stats.unknown>state.failures.size && state.failures.isNotEmpty()) Text("仅显示前 ${state.failures.size} 项失败",color=AppTheme.colors.tertiary,fontSize=12.5.sp)
        when(state.phase) {
            TrashClearPhase.COLLECTING -> GlassSecondaryButton("取消统计", {controller.close();closeRequested=true}, Modifier.fillMaxWidth(), enabled=!closeRequested)
            TrashClearPhase.READY -> if (state.stats.total == 0L) GlassSecondaryButton("返回回收站", {closeRequested=true}, Modifier.fillMaxWidth(), enabled=!closeRequested)
                else GlassPrimaryButton("清除这 ${state.stats.total} 项记录", {confirm=true}, Modifier.fillMaxWidth(), enabled=!closeRequested, destructive=true)
            TrashClearPhase.CLEARING -> GlassSecondaryButton(if(stopping) "正在结束当前批次…" else "停止后续批次", {stopping=true;controller.stopAfterBatch()}, Modifier.fillMaxWidth(), enabled=!stopping)
            TrashClearPhase.ERROR -> GlassPrimaryButton("重新统计", {controller.collect()}, Modifier.fillMaxWidth(), enabled=!closeRequested)
            TrashClearPhase.FINISHED -> GlassPrimaryButton("返回回收站核对", {closeRequested=true}, Modifier.fillMaxWidth(), enabled=!closeRequested)
        }
    }
}
