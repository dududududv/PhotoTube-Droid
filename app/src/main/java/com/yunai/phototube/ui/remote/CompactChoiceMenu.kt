package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.yunai.phototube.ui.GlassActionMenu
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.ui.theme.AppTheme

/** Small anchored selector; options appear only while making a choice. */
@Composable
internal fun CompactChoiceMenu(label:String,backdrop:Backdrop,actions:List<GlassMenuAction>) {
    var expanded by remember {mutableStateOf(false)}
    Box {
        TextButton({expanded=true},contentPadding=PaddingValues(horizontal=8.dp,vertical=6.dp)) {
            Text(label,color=AppTheme.colors.accent,fontSize=14.sp)
            Icon(Icons.Rounded.KeyboardArrowDown,null,Modifier.padding(start=4.dp).size(16.dp),tint=AppTheme.colors.accent)
        }
        GlassActionMenu(expanded,{expanded=false},backdrop,actions)
    }
}
