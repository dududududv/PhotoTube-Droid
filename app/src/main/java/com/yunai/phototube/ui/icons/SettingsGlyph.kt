package com.yunai.phototube.ui.icons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.SettingsSymbol

/**
 * Minimal Apple / Findroid bare monochrome icon slot — zero box, zero border, zero rainbow tint.
 * Aligns every leading glyph on a crisp 24dp vertical optical axis.
 */
@Composable
fun SettingsGlyph(
    symbol: SettingsSymbol,
    modifier: Modifier = Modifier,
    tintOverride: Color? = null,
) {
    val icon = when (symbol) {
        SettingsSymbol.FAVORITES -> Icons.Outlined.FavoriteBorder
        SettingsSymbol.CALENDAR -> Icons.Outlined.DateRange
        SettingsSymbol.HAPTICS -> Icons.Outlined.Notifications
        SettingsSymbol.APPEARANCE -> Icons.Outlined.Tune
        SettingsSymbol.VIDEO -> Icons.Outlined.PlayArrow
        SettingsSymbol.ABOUT -> Icons.Outlined.Info
        SettingsSymbol.SERVER -> Icons.Outlined.Settings
        SettingsSymbol.AI -> Icons.Outlined.Star
    }
    SettingsIconSlot(icon = icon, modifier = modifier, tintOverride = tintOverride)
}

@Composable
fun SettingsIconSlot(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tintOverride: Color? = null,
) {
    val dark = LocalDarkTheme.current
    val tint = tintOverride ?: AppTheme.colors.text.copy(alpha = if (dark) 0.76f else 0.72f)
    Box(modifier = modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SettingsDrawableSlot(
    resId: Int,
    modifier: Modifier = Modifier,
    tintOverride: Color? = null,
) {
    val dark = LocalDarkTheme.current
    val tint = tintOverride ?: AppTheme.colors.text.copy(alpha = if (dark) 0.76f else 0.72f)
    Box(modifier = modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Icon(painterResource(resId), contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
    }
}
