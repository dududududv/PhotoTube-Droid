package com.yunai.phototube.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.yunai.phototube.glass.LiquidButton
import com.yunai.phototube.glass.LiquidToggle
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.MediaColors
import com.yunai.phototube.ui.theme.cardBorderBrush

/** Razor-sharp Apple / Findroid rounded-cap disclosure chevron (`›`). */
@Composable
internal fun SettingsChevron(
    modifier: Modifier = Modifier,
    color: Color? = null,
) {
    val dark = LocalDarkTheme.current
    val strokeColor = color ?: AppTheme.colors.text.copy(alpha = if (dark) 0.28f else 0.24f)
    Canvas(modifier = modifier.width(7.dp).height(12.dp)) {
        val stroke = 1.65.dp.toPx()
        val pad = stroke * 0.55f
        val midY = size.height * 0.5f
        drawLine(strokeColor, Offset(pad, pad), Offset(size.width - pad, midY), stroke, StrokeCap.Round)
        drawLine(strokeColor, Offset(size.width - pad, midY), Offset(pad, size.height - pad), stroke, StrokeCap.Round)
    }
}

/** Findroid-style OLED / light grouped settings card with vertical hairline top glaze border. */
@Composable
internal fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                color = colors.tertiary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.25.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 7.dp),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.group)
                .border(0.5.dp, colors.cardBorderBrush(), shape),
            content = content,
        )
    }
}

@Composable
internal fun GlassHairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 16.dp,
    endIndent: Dp = 16.dp,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = endIndent)
            .height(0.5.dp)
            .background(AppTheme.colors.separator),
    )
}

/** Clean left-label / right-value row with optional status dot and tabular numerals. */
@Composable
internal fun SettingsKeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    valueColor: Color = AppTheme.colors.secondary,
) {
    val colors = AppTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, color = colors.text, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (dotColor != null) Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
            Text(
                value,
                color = valueColor,
                fontSize = 14.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
internal fun GlassSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).heightIn(min = 48.dp).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), color = AppTheme.colors.text, fontSize = 15.5.sp)
        LiquidToggle(
            selected = { checked },
            onSelect = onCheckedChange,
            modifier = Modifier.heightIn(min = 44.dp).semantics(mergeDescendants = true) { contentDescription = label },
            enabled = enabled,
        )
    }
}

@Composable
internal fun GlassChoiceRow(label: String, selected: Boolean, onSelect: () -> Unit, enabled: Boolean = true) {
    val colors = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
            .background(if (selected) colors.subtle else Color.Transparent)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 46.dp).padding(horizontal = 12.dp, vertical = 10.dp).alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), color = colors.text, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        if (selected) Icon(Icons.Outlined.Check, null, Modifier.size(19.dp), tint = colors.accent)
        else Spacer(Modifier.size(19.dp))
    }
}

/** Compatible action pill button: uses real AGSL refraction when [sourceBackdrop] is passed, crisp pill otherwise. */
@Composable
internal fun GlassSettingsAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    media: Boolean = false,
    sourceBackdrop: Backdrop? = null,
    primary: Boolean = false,
) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current || media
    if (sourceBackdrop != null) {
        val surface = if (media) MediaColors.crystalTint else if (dark) Color(0xFF14161D).copy(alpha = 0.30f) else Color(0xFFF6F7FA).copy(alpha = 0.58f)
        LiquidButton(
            onClick = onClick,
            backdrop = sourceBackdrop,
            modifier = modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.42f),
            surfaceColor = surface,
            enabled = enabled,
            small = true,
            minHeight = 42.dp,
            horizontalPadding = 12.dp,
            darkOverride = if (media) true else null,
        ) {
            Text(
                label,
                color = if (destructive) (if (media) MediaColors.destructive else colors.destructive) else if (media) MediaColors.text else colors.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    } else if (primary) {
        GlassPrimaryButton(label, onClick, modifier.fillMaxWidth(), enabled = enabled, destructive = destructive)
    } else {
        GlassSecondaryButton(label, onClick, modifier.fillMaxWidth(), enabled = enabled, destructive = destructive, media = media)
    }
}

@Composable
internal fun GlassChoiceChip(label: String, selected: Boolean, onSelect: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.42f)
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accent.copy(alpha = if (dark) 0.20f else 0.12f) else colors.subtle)
            .border(0.6.dp, if (selected) colors.accent.copy(alpha = 0.42f) else Color.Transparent, CircleShape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) colors.accentSoft else colors.secondary,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SettingsNavigationRow(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    media: Boolean = false,
    destructive: Boolean = false,
    value: String? = null,
    inlineValue: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = AppTheme.colors
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val titleColor = when {
        destructive -> if (media) MediaColors.destructive else colors.destructive
        media -> MediaColors.text
        else -> colors.text
    }
    val subColor = if (media) MediaColors.secondary else colors.tertiary
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .clickable(enabled = enabled, role = Role.Button) { focus.clearFocus(); keyboard?.hide(); onClick() }
            .heightIn(min = 50.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = titleColor, fontSize = 15.5.sp, fontWeight = FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            value?.takeUnless { inlineValue }?.let {
                Text(it, color = subColor, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (inlineValue && value != null) {
            Text(value, color = subColor, fontSize = 14.sp, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SettingsChevron(color = if (media) Color.White.copy(alpha = 0.34f) else null)
    }
}

@Composable
internal fun GlassToggleChip(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (checked) colors.accent.copy(alpha = if (dark) 0.20f else 0.12f) else colors.subtle)
            .border(0.6.dp, if (checked) colors.accent.copy(alpha = 0.42f) else Color.Transparent, CircleShape)
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .heightIn(min = 38.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .alpha(if (enabled) 1f else 0.45f),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (checked) colors.accentSoft else colors.secondary,
            fontSize = 13.5.sp,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}
