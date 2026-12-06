package com.yunai.phototube.ui.remote

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kyant.backdrop.Backdrop
import com.yunai.phototube.ui.GlassActionMenu
import com.yunai.phototube.ui.GlassMenuAction
import com.yunai.phototube.ui.GlassPillTab

/** Sleek pill selector anchored to a Findroid-style AGSL popover menu. */
@Composable
internal fun CompactChoiceMenu(
    label: String,
    backdrop: Backdrop,
    actions: List<GlassMenuAction>,
    active: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        GlassPillTab(
            text = label,
            selected = active || expanded,
            onClick = { expanded = true },
            trailingIcon = Icons.Rounded.KeyboardArrowDown,
            compact = true,
        )
        GlassActionMenu(expanded, { expanded = false }, backdrop, actions)
    }
}
