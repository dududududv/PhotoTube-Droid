package com.yunai.phototube.ui.remote

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.glass.GlassSprings
import com.yunai.phototube.glass.LiquidButton
import com.yunai.phototube.glass.LocalReduceMotion
import com.yunai.phototube.ui.media.MediaIcon
import com.yunai.phototube.ui.media.MediaSymbol
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.ThemeSystemBars
import com.yunai.phototube.ui.theme.cardBorderBrush

/** Findroid-aligned fullscreen management sheet with floating AGSL header & smooth top fade. */
@Composable
internal fun ManagementPage(
    title: String,
    onClose: () -> Unit,
    dismissEnabled: Boolean = true,
    scrollable: Boolean = true,
    secure: Boolean = false,
    onNavigateUp: (() -> Unit)? = null,
    closeRequested: Boolean = false,
    showTitle: Boolean = true,
    compactHeader: Boolean = false,
    horizontalInset: Dp = 18.dp,
    contentTopInset: Dp? = null,
    showBackButton: Boolean = true,
    scaleTransition: Boolean = true,
    onCloseAttempt: (() -> Boolean)? = null,
    trailingActions: (@Composable RowScope.(Backdrop) -> Unit)? = null,
    overlay: @Composable (Backdrop) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduce = LocalReduceMotion.current
    var presented by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (presented || reduce) 1f else 0f) }
    val latestOnClose by rememberUpdatedState(onClose)
    var closing by rememberSaveable { mutableStateOf(false) }

    fun close() {
        if (!dismissEnabled || closing) return
        if (onCloseAttempt?.invoke() == false) return
        if (onNavigateUp != null) { onNavigateUp(); return }
        closing = true
    }

    LaunchedEffect(closeRequested, dismissEnabled) { if (closeRequested && dismissEnabled) close() }

    Dialog(
        onDismissRequest = ::close,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = if (secure) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit,
        ),
    ) {
        ThemeSystemBars()
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.apply { setDimAmount(0f); setWindowAnimations(0) } }
        LaunchedEffect(closing) {
            if (closing) {
                if (!reduce) progress.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
                latestOnClose()
            } else if (!presented) {
                presented = true
                if (!reduce) {
                    withFrameNanos { }
                    progress.animateTo(1f, GlassSprings.criticalScale())
                }
            }
        }
        val colors = AppTheme.colors
        val dark = LocalDarkTheme.current
        val scene = rememberLayerBackdrop()
        val glassTint = if (dark) Color(0xFF14161D).copy(alpha = 0.34f) else Color(0xFFF6F7FA).copy(alpha = 0.64f)

        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = progress.value.coerceIn(0f, 1f)
                val s = if (scaleTransition) 0.955f + 0.045f * progress.value else 1f
                scaleX = s; scaleY = s
            }.background(colors.groupedBackground),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(scene)
                    .background(colors.groupedBackground)
                    .then(
                        if (contentTopInset == null) {
                            Modifier.statusBarsPadding().padding(top = if (compactHeader) 62.dp else 68.dp)
                        } else Modifier.padding(top = contentTopInset),
                    )
                    .navigationBarsPadding()
                    .imePadding()
                    .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = horizontalInset)
                    .padding(bottom = if (compactHeader) 18.dp else 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (showTitle && !compactHeader) ManagementTitle(title)
                CompositionLocalProvider(LocalContentColor provides colors.text) { content() }
            }

            if (showBackButton || trailingActions != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0.0f to colors.groupedBackground.copy(alpha = 0.94f),
                                0.70f to colors.groupedBackground.copy(alpha = 0.68f),
                                1.0f to Color.Transparent,
                            ),
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = if (compactHeader) 8.dp else 10.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (showBackButton) {
                            LiquidButton(
                                onClick = ::close,
                                backdrop = scene,
                                modifier = Modifier.size(42.dp).semantics { contentDescription = if (onNavigateUp != null) "返回上一级" else "返回" },
                                shape = CircleShape,
                                horizontalPadding = 0.dp,
                                minHeight = 42.dp,
                                small = true,
                                surfaceColor = glassTint,
                            ) { MediaIcon(MediaSymbol.BACK, colors.text) }
                        }
                        if (compactHeader && showTitle) {
                            Spacer(Modifier.width(12.dp))
                            Text(
                                title,
                                modifier = Modifier.weight(1f),
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (trailingActions != null) {
                            Spacer(Modifier.width(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) { trailingActions(scene) }
                        }
                    }
                }
            }
        }
        overlay(scene)
    }
}

/** OLED / Apple grouped card with quiet label placed outside above the hairline-bordered container. */
@Composable
internal fun ManagementGroup(title: String, compact: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth()) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                color = colors.tertiary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.25.sp,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 7.dp),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.group)
                .border(0.5.dp, colors.cardBorderBrush(), shape)
                .padding(if (compact) 10.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp),
            content = content,
        )
    }
}

@Composable
internal fun ManagementTitle(title: String) {
    Text(
        title,
        fontSize = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        color = AppTheme.colors.text,
    )
}

@Composable
internal fun ManagementIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    backdrop: Backdrop,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = AppTheme.colors.text,
) {
    val dark = LocalDarkTheme.current
    val glassTint = if (dark) Color(0xFF14161D).copy(alpha = 0.34f) else Color(0xFFF6F7FA).copy(alpha = 0.64f)
    LiquidButton(
        onClick = onClick,
        backdrop = backdrop,
        modifier = Modifier.size(42.dp).alpha(if (enabled) 1f else 0.42f).semantics { this.contentDescription = contentDescription },
        shape = CircleShape,
        horizontalPadding = 0.dp,
        minHeight = 42.dp,
        small = true,
        enabled = enabled,
        surfaceColor = glassTint,
    ) {
        Icon(icon, null, Modifier.size(19.dp), tint = tint)
    }
}

@Composable
internal fun ManagementRefreshAction(backdrop: Backdrop, enabled: Boolean, compact: Boolean = false, onRefresh: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 10.dp),
        contentAlignment = Alignment.TopEnd,
    ) {
        ManagementIconButton(Icons.Rounded.Refresh, "刷新", backdrop, onRefresh, enabled = enabled)
    }
}
