package com.yunai.phototube.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.R
import com.yunai.phototube.data.PlaybackPreferences
import com.yunai.phototube.glass.GlassAppearance
import com.yunai.phototube.glass.LiquidButton
import com.yunai.phototube.glass.LiquidToggle
import com.yunai.phototube.ui.icons.LibraryFolder
import com.yunai.phototube.ui.icons.SettingsDrawableSlot
import com.yunai.phototube.ui.icons.SettingsGlyph
import com.yunai.phototube.ui.icons.SettingsIconSlot
import com.yunai.phototube.ui.remote.LibraryTool
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.LocalThemeController
import com.yunai.phototube.ui.theme.SettingsSymbol
import com.yunai.phototube.ui.theme.ThemeSystemBars

@Composable
internal fun SettingsScreen(
    haptics: Boolean,
    onHaptics: (Boolean) -> Unit,
    favoritesOnly: Boolean,
    onFavorites: (Boolean) -> Unit,
    newestFirst: Boolean,
    onNewestFirst: (Boolean) -> Unit,
    glassStrength: Float,
    onGlassStrength: (Float) -> Unit,
    onAppearance: (GlassAppearance) -> Unit,
    onVideo: () -> Unit = {},
    onClose: () -> Unit,
    onServer: (() -> Unit)? = null,
    onRemoteSettings: (() -> Unit)? = null,
    onLibraryTool: ((LibraryTool) -> Unit)? = null,
) {
    val context = LocalContext.current
    val playbackPrefs = remember(context) { PlaybackPreferences(context) }
    var autoPlay by remember { mutableStateOf(playbackPrefs.autoPlay) }
    var appearanceOpen by rememberSaveable { mutableStateOf(false) }
    val theme = LocalThemeController.current
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current

    Dialog(
        onDismissRequest = { if (appearanceOpen) appearanceOpen = false else onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        ThemeSystemBars()
        if (appearanceOpen) {
            AppearanceSettingsContent(glassStrength, onGlassStrength, onAppearance) { appearanceOpen = false }
            return@Dialog
        }
        val scene = rememberLayerBackdrop()
        val state = rememberLazyListState()
        val condensed by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 90 } }
        val titleAlpha by animateFloatAsState(if (condensed) 1f else 0f, label = "settings-title")
        val glassTint = if (dark) Color(0xFF14161D).copy(alpha = 0.34f) else Color(0xFFF6F7FA).copy(alpha = 0.64f)

        Box(Modifier.fillMaxSize().background(colors.groupedBackground).testTag("settings-screen")) {
            LazyColumn(
                Modifier.fillMaxSize().layerBackdrop(scene).testTag("settings-list"),
                state = state,
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item {
                    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                    Spacer(Modifier.height(58.dp))
                    Text("设置", color = colors.text, fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp)
                }
                if (onServer != null) item {
                    SettingsGroupCard(title = "服务器") {
                        SettingsNavigationRow("切换服务器", onServer, leading = { SettingsGlyph(SettingsSymbol.SERVER) })
                        if (onRemoteSettings != null) {
                            GlassHairlineDivider(startIndent = 50.dp)
                            SettingsNavigationRow("服务与 AI", onRemoteSettings, leading = { SettingsGlyph(SettingsSymbol.AI) })
                        }
                    }
                }
                item {
                    SettingsGroupCard(title = "偏好") {
                        Row(
                            Modifier.fillMaxWidth().clickable { appearanceOpen = true }.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SettingsGlyph(SettingsSymbol.APPEARANCE)
                            Text("外观", color = colors.text, fontSize = 15.5.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                            Box(
                                Modifier.size(12.dp).clip(CircleShape).background(colors.accent)
                                    .border(0.6.dp, Color.White.copy(alpha = if (dark) 0.4f else 0.0f), CircleShape),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(theme.preset.label, color = colors.tertiary, fontSize = 14.sp)
                            Spacer(Modifier.width(8.dp))
                            SettingsChevron()
                        }
                        GlassHairlineDivider(startIndent = 50.dp)
                        SettingsToggleRow("触感反馈", SettingsSymbol.HAPTICS, haptics, onHaptics)
                        GlassHairlineDivider(startIndent = 50.dp)
                        SettingsToggleRow("自动播放视频", SettingsSymbol.VIDEO, autoPlay) {
                            autoPlay = it; playbackPrefs.autoPlay = it
                        }
                    }
                }
                if (onLibraryTool != null) item {
                    val tools = LibraryTool.entries.filter { it != LibraryTool.FAVORITES }
                    SettingsGroupCard(title = "资料库") {
                        tools.forEachIndexed { index, tool ->
                            if (index > 0) GlassHairlineDivider(startIndent = 50.dp)
                            SettingsNavigationRow(tool.title, { onLibraryTool(tool) }, leading = { ToolIconSlot(tool) })
                        }
                    }
                }
                item {
                    SettingsGroupCard {
                        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            SettingsGlyph(SettingsSymbol.ABOUT)
                            Text("PhotoTube", color = colors.text, fontSize = 15.5.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                            Text("1.0", color = colors.tertiary, fontSize = 14.sp)
                        }
                    }
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }

            Box(
                Modifier.fillMaxWidth().testTag("settings-toolbar").background(
                    Brush.verticalGradient(
                        0f to colors.groupedBackground.copy(alpha = 0.94f * maxOf(titleAlpha, 0.72f)),
                        0.72f to colors.groupedBackground.copy(alpha = 0.72f * titleAlpha),
                        1f to Color.Transparent,
                    ),
                ),
            ) {
                Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).height(44.dp)) {
                    Text(
                        "设置",
                        color = colors.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.Center).testTag("settings-toolbar-title").graphicsLayer { alpha = titleAlpha },
                    )
                    LiquidButton(
                        onClick = onClose,
                        backdrop = scene,
                        modifier = Modifier.size(42.dp).align(Alignment.CenterStart).semantics { contentDescription = "返回相册" },
                        shape = CircleShape,
                        horizontalPadding = 0.dp,
                        minHeight = 42.dp,
                        small = true,
                        surfaceColor = glassTint,
                    ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = colors.text, modifier = Modifier.size(20.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(title: String, symbol: SettingsSymbol, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsGlyph(symbol)
        Text(title, color = AppTheme.colors.text, fontSize = 15.5.sp, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
        LiquidToggle({ value }, onChange, modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun ToolIconSlot(tool: LibraryTool) {
    when (tool) {
        LibraryTool.FAVORITES -> SettingsDrawableSlot(R.drawable.ic_album_heart)
        LibraryTool.DIRECTORIES -> SettingsIconSlot(Icons.Rounded.LibraryFolder)
        LibraryTool.TAGS -> SettingsDrawableSlot(R.drawable.ic_album_tag)
        LibraryTool.PEOPLE -> SettingsDrawableSlot(R.drawable.ic_album_contact_round)
        LibraryTool.MEMORIES -> SettingsIconSlot(Icons.Outlined.DateRange)
        LibraryTool.DUPLICATES -> SettingsIconSlot(Icons.Outlined.Star)
        LibraryTool.TASKS -> SettingsDrawableSlot(R.drawable.ic_album_list_checks)
        LibraryTool.TRASH -> SettingsDrawableSlot(R.drawable.ic_album_trash_2)
        LibraryTool.PRIVATE -> SettingsDrawableSlot(R.drawable.ic_album_lock_keyhole)
    }
}
