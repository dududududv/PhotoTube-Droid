package com.yunai.phototube.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yunai.phototube.glass.glassClickable
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme

/** Calm centered empty state matching Findroid's CinemaEmptyState. */
@Composable
internal fun GlassEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.045f))
                    .border(0.5.dp, if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(24.dp), tint = colors.tertiary)
            }
        }
        Text(title, color = colors.secondary, fontSize = 15.5.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, color = colors.tertiary, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            GlassSecondaryButton(actionLabel, onAction, height = 40.dp)
        }
    }
}

/** Compact error card with optional retry pill and selectable log ID. */
@Composable
internal fun GlassErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    logId: String? = null,
    retryLabel: String = "重试",
    onRetry: (() -> Unit)? = null,
) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.destructive.copy(alpha = 0.11f))
            .border(0.5.dp, colors.destructive.copy(alpha = 0.28f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(message, color = colors.text, fontSize = 13.5.sp, lineHeight = 18.sp)
            if (!logId.isNullOrBlank()) {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(logId, color = colors.tertiary, fontSize = 11.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                }
            }
        }
        if (onRetry != null) {
            GlassSecondaryButton(retryLabel, onRetry, height = 34.dp)
        }
    }
}

/** Small tinted semantic status pill badge (e.g. 进行中 / 已完成 / 失败). */
@Composable
internal fun GlassStatusBadge(
    text: String,
    color: Color = AppTheme.colors.secondary,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .border(0.5.dp, color.copy(alpha = 0.26f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (showDot) Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(text, color = color, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Slim rounded progress bar replacing chunky stock Material 3 LinearProgressIndicator. */
@Composable
internal fun GlassInlineProgress(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
) {
    val colors = AppTheme.colors
    if (progress != null) {
        LinearProgressIndicator(
            progress = progress,
            modifier = modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
            color = colors.accent,
            trackColor = colors.subtle,
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
    } else {
        LinearProgressIndicator(
            modifier = modifier.fillMaxWidth().height(2.5.dp).clip(CircleShape),
            color = colors.accent,
            trackColor = colors.subtle,
            strokeCap = StrokeCap.Round,
        )
    }
}

/** Compact pagination pill (`<  1 / 5  >`) replacing paired full-width buttons. */
@Composable
internal fun GlassPaginationBar(
    page: Int,
    totalPages: Int,
    summary: String,
    enabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val safeTotal = totalPages.coerceAtLeast(1)
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(summary, color = colors.tertiary, fontSize = 12.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
        if (safeTotal > 1) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PageStepButton("上一页", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, enabled && page > 1, onPrevious)
                Text(
                    "$page / $safeTotal",
                    color = colors.secondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                PageStepButton("下一页", Icons.AutoMirrored.Rounded.KeyboardArrowRight, enabled && page < safeTotal, onNext)
            }
        }
    }
}

@Composable
private fun PageStepButton(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Box(
        modifier = Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .background(colors.subtle)
            .glassClickable(enabled = enabled, role = Role.Button, pressedScale = 0.90f, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = colors.text)
    }
}
