package com.yunai.phototube.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.GlassHairlineDivider
import com.yunai.phototube.ui.SettingsGroupCard

@Composable
fun ThemeSettingsControls() {
    val controller = LocalThemeController.current
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current

    SettingsGroupCard(title = "显示模式") {
        Column(Modifier.selectableGroup()) {
            ThemeMode.entries.forEachIndexed { index, mode ->
                if (index > 0) GlassHairlineDivider()
                val active = controller.mode == mode
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(active, role = Role.RadioButton, onClick = { controller.updateMode(mode) })
                        .testTag("theme-mode-${mode.name}")
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(mode.label, color = colors.text, fontSize = 15.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                    if (active) Icon(Icons.Outlined.Check, null, tint = colors.accent, modifier = Modifier.size(19.dp))
                }
            }
        }
    }

    Spacer(Modifier.height(18.dp))

    SettingsGroupCard(title = "主题色") {
        Row(
            Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ThemeAccent.entries.forEach { accent ->
                val selected = controller.accent == accent
                val swatch = if (dark) accent.dark else accent.light
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .selectable(selected, role = Role.RadioButton, onClick = { controller.updateAccent(accent) })
                        .semantics { contentDescription = "主题色：${accent.label}" }
                        .testTag("theme-accent-${accent.name}")
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .border(if (selected) 2.dp else 0.dp, if (selected) swatch else Color.Transparent, CircleShape)
                            .padding(3.5.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(0.6.dp, Color.White.copy(alpha = if (dark) 0.30f else 0.20f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                    Text(
                        accent.label,
                        color = if (selected) colors.text else colors.tertiary,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}
