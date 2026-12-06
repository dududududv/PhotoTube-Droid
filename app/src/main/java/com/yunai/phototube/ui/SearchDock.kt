package com.yunai.phototube.ui

import android.view.WindowInsets as AndroidWindowInsets
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.isRenderEffectSupported
import com.yunai.phototube.glass.GlassMaterial
import com.yunai.phototube.glass.GlassSprings
import com.yunai.phototube.glass.LocalGlassAppearance
import com.yunai.phototube.glass.LocalGlassPalette
import com.yunai.phototube.glass.LocalGlassTilt
import com.yunai.phototube.glass.LocalReduceMotion
import com.yunai.phototube.glass.crystalGlassEffects
import com.yunai.phototube.glass.crystalHighlight
import com.yunai.phototube.glass.drawCrystalGlassSurface
import com.yunai.phototube.ui.theme.AppTheme
import kotlinx.coroutines.delay

/**
 * Expanded Liquid Glass search bar above the IME.
 * Zero permanently-floating instructional bubbles; shows a subtle status pill only when active.
 */
@Composable
internal fun SearchDock(
    expanded: Boolean,
    library: Boolean,
    value: String,
    onValue: (String) -> Unit,
    onClose: () -> Unit,
    backdrop: Backdrop,
    insets: CornerInsets,
    opacity: Float,
    statusBadge: String? = null,
) {
    val colors = AppTheme.colors
    val palette = LocalGlassPalette.current
    val dark = palette.isDark
    val glass = LocalGlassAppearance.current
    val tilt = LocalGlassTilt.current
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val label = if (library) "搜索图库" else "搜索相册"
    val placeholder = if (library) "搜索文件名" else "搜索相册"
    var closing by remember(expanded) { mutableStateOf(false) }

    fun close() {
        if (!expanded || closing) return
        closing = true
        focus.clearFocus()
        keyboard?.hide()
        onClose()
    }

    LaunchedEffect(expanded, closing) {
        if (expanded && !closing) {
            delay(100)
            requester.requestFocus()
            keyboard?.show()
        } else {
            focus.clearFocus()
            keyboard?.hide()
        }
    }

    BackHandler(expanded) {
        if (view.rootWindowInsets?.isVisible(AndroidWindowInsets.Type.ime()) == true) {
            focus.clearFocus()
            keyboard?.hide()
        } else close()
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        val bottom = if (expanded && imeBottom > 0) 10.dp else insets.bottom
        AnimatedVisibility(
            visible = expanded,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = insets.left, end = insets.right, bottom = bottom),
            enter = if (reduce) EnterTransition.None else fadeIn(tween(150)) + scaleIn(
                initialScale = 0.90f,
                transformOrigin = TransformOrigin(0.92f, 0.5f),
                animationSpec = GlassSprings.apple(0.28f, 0.80f),
            ),
            exit = if (reduce) ExitTransition.None else fadeOut(tween(110, easing = FastOutSlowInEasing)) + scaleOut(
                targetScale = 0.92f,
                transformOrigin = TransformOrigin(0.92f, 0.5f),
                animationSpec = tween(120, easing = FastOutSlowInEasing),
            ),
        ) {
            val useGlass = !reduce && isRenderEffectSupported()
            val surface = if (dark) Color(0xFF1A1D26).copy(alpha = (opacity + 0.42f).coerceIn(0.56f, 0.82f))
            else Color(0xFFFAFAFC).copy(alpha = (opacity + 0.54f).coerceIn(0.76f, 0.92f))

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                if (!statusBadge.isNullOrBlank()) {
                    Text(
                        text = statusBadge,
                        color = colors.secondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .padding(bottom = 8.dp, end = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (dark) Color(0xFF181B24).copy(alpha = 0.86f) else Color.White.copy(alpha = 0.92f))
                            .border(0.5.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                val barModifier = if (useGlass) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop, shape = { CircleShape },
                        effects = {
                            crystalGlassEffects(
                                GlassMaterial.Regular, appearanceBlur = maxOf(14f, glass.blur),
                                refractionHeightDp = glass.refractionHeight, refractionAmountDp = glass.refractionAmount * 0.8f,
                                dispersionStrength = glass.effectiveDispersion * 0.65f, lightAngleDeg = tilt.angle,
                            )
                        },
                        highlight = { crystalHighlight(dark, tilt.angle, intensity = if (dark) 0.72f else 0.88f, small = true) },
                        shadow = null,
                        layerBlock = {
                            shape = CircleShape
                            shadowElevation = 14.dp.toPx()
                            val st = Color.Black.copy(alpha = if (dark) 0.48f else 0.16f)
                            ambientShadowColor = st; spotShadowColor = st
                        },
                        onDrawSurface = { drawCrystalGlassSurface(surface, dark = dark) },
                    )
                } else {
                    Modifier.clip(CircleShape).background(palette.fallbackSurface).border(0.6.dp, palette.borderSubtle, CircleShape)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(50.dp).then(barModifier).clip(CircleShape).testTag("search-dock"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(44.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Search, null, Modifier.size(19.dp), tint = colors.secondary)
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = { onValue(it.take(255)) },
                        modifier = Modifier.weight(1f).focusRequester(requester).testTag("search-input")
                            .semantics { contentDescription = label },
                        singleLine = true,
                        enabled = expanded && !closing,
                        textStyle = TextStyle(color = colors.text, fontSize = 15.5.sp),
                        cursorBrush = SolidColor(colors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); keyboard?.hide() }),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (value.isEmpty()) Text(placeholder, color = colors.tertiary, fontSize = 15.5.sp)
                                inner()
                            }
                        },
                    )
                    if (value.isNotEmpty()) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .clickable(enabled = expanded && !closing, role = Role.Button) { onValue("") }
                                .semantics { contentDescription = "清除搜索" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Outlined.Close, null, Modifier.size(17.dp), tint = colors.secondary) }
                    }
                    Box(
                        Modifier.fillMaxHeight().widthIn(min = 48.dp)
                            .clickable(enabled = expanded && !closing, role = Role.Button, onClick = ::close)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("取消", color = colors.accent, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
                }
            }
        }
    }
}
