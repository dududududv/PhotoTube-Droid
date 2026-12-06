package com.yunai.phototube.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme

/** Single-target checkable row matching Findroid's crisp circular check language. */
@Composable
internal fun GlassOptionRow(
    label: String,
    selected: Boolean,
    onSelected: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.12f) else colors.subtle)
            .toggleable(selected, enabled = enabled, role = Role.Checkbox, onValueChange = onSelected)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassSelectionMark(selected)
        Text(label, Modifier.weight(1f), color = colors.text, fontSize = 15.sp, lineHeight = 20.sp)
    }
}

/** Razor-sharp circular checkbox indicator matching Findroid's SettingsCheckCircle. */
@Composable
internal fun GlassSelectionMark(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    onMedia: Boolean = false,
) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current || onMedia
    val borderColor = if (dark) Color.White.copy(alpha = if (onMedia) 0.72f else 0.28f) else Color.Black.copy(alpha = 0.26f)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (selected) colors.accent else if (onMedia) Color.Black.copy(alpha = 0.28f) else Color.Transparent)
            .border(width = if (selected) 0.dp else 1.4.dp, color = if (selected) Color.Transparent else borderColor, shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Canvas(Modifier.fillMaxSize()) {
                val w = this.size.width; val h = this.size.height
                drawPath(
                    path = Path().apply {
                        moveTo(w * 0.28f, h * 0.52f)
                        lineTo(w * 0.44f, h * 0.68f)
                        lineTo(w * 0.74f, h * 0.34f)
                    },
                    color = colors.onAccent,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}
