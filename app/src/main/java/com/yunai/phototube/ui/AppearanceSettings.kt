package com.yunai.phototube.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.yunai.phototube.R
import com.yunai.phototube.glass.GlassAppearance
import com.yunai.phototube.glass.GlassPreset
import com.yunai.phototube.glass.LiquidButton
import com.yunai.phototube.glass.LiquidSlider
import com.yunai.phototube.glass.LiquidToggle
import com.yunai.phototube.glass.LocalGlassAppearance
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme
import com.yunai.phototube.ui.theme.LocalThemeController
import com.yunai.phototube.ui.theme.ThemeSettingsControls
import com.yunai.phototube.ui.theme.cardBorderBrush
import kotlin.math.roundToInt

@Composable
internal fun AppearanceSettingsContent(
    opacity: Float,
    onOpacity: (Float) -> Unit,
    onAppearance: (GlassAppearance) -> Unit,
    onBack: () -> Unit,
) {
    val controller = LocalThemeController.current
    val appearance = LocalGlassAppearance.current
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    val preview = rememberLayerBackdrop()
    val page = rememberLayerBackdrop()
    var advancedOpen by rememberSaveable { mutableStateOf(false) }
    val previewShape = RoundedCornerShape(22.dp)
    val glassTint = if (dark) Color(0xFF14161D).copy(alpha = 0.34f) else Color(0xFFF6F7FA).copy(alpha = 0.64f)

    Box(Modifier.fillMaxSize().background(colors.groupedBackground).testTag("appearance-screen")) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .layerBackdrop(page)
                .padding(horizontal = 18.dp)
                .testTag("appearance-scroll"),
        ) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Spacer(Modifier.height(58.dp))
            Text("外观", fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp, color = colors.text)
            Spacer(Modifier.height(18.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(previewShape)
                    .border(0.5.dp, colors.cardBorderBrush(), previewShape)
                    .testTag("appearance-preview"),
            ) {
                Image(painterResource(R.drawable.lake), null, Modifier.matchParentSize().layerBackdrop(preview), contentScale = ContentScale.Crop)
                val pillSurface = if (dark) Color(0xFF14161D).copy(alpha = opacity) else Color(0xFFF6F7FA).copy(alpha = (opacity + 0.34f).coerceIn(0.45f, 0.80f))
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    LiquidButton({}, preview, Modifier.height(48.dp), horizontalPadding = 22.dp, surfaceColor = pillSurface) {
                        Text(controller.preset.label, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    LiquidButton({}, preview, Modifier.size(48.dp), horizontalPadding = 0.dp, small = true, surfaceColor = pillSurface) {
                        Icon(Icons.Outlined.FavoriteBorder, null, Modifier.size(20.dp), tint = colors.accent)
                    }
                    LiquidButton({}, preview, Modifier.size(48.dp), horizontalPadding = 0.dp, small = true, surfaceColor = pillSurface) {
                        Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = colors.text)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            ThemeSettingsControls()
            Spacer(Modifier.height(18.dp))

            SettingsGroupCard(title = "玻璃质感") {
                Box(Modifier.padding(10.dp)) {
                    GlassSegmentedControl(
                        options = GlassPreset.entries.map { it to it.label },
                        selected = controller.preset,
                        onSelect = controller::applyPreset,
                    )
                }
                GlassHairlineDivider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { advancedOpen = !advancedOpen }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("appearance-advanced-toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("高级微调", color = colors.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    SettingsChevron(Modifier.graphicsLayer { rotationZ = if (advancedOpen) 90f else 0f })
                }
                AnimatedVisibility(advancedOpen, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    val sliderBackdrop = rememberLayerBackdrop()
                    Box(Modifier.fillMaxWidth()) {
                        Box(Modifier.matchParentSize().layerBackdrop(sliderBackdrop).background(colors.group))
                        CompositionLocalProvider(LocalGlassAppearance provides GlassAppearance.Default) {
                            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                                GlassHairlineDivider()
                                SliderParameter("深浅", "${(opacity * 100).roundToInt()}%", "opacity", opacity, 0.10f..0.70f, sliderBackdrop, onOpacity)
                                SliderParameter("模糊", "${appearance.blur.roundToInt()} dp", "blur", appearance.blur, 0f..24f, sliderBackdrop) { onAppearance(appearance.copy(blur = it)) }
                                SliderParameter("折射范围", "${appearance.refractionHeight.roundToInt()} dp", "height", appearance.refractionHeight, 0f..24f, sliderBackdrop) { onAppearance(appearance.copy(refractionHeight = it)) }
                                SliderParameter("折射强度", "${appearance.refractionAmount.roundToInt()} dp", "amount", appearance.refractionAmount, 0f..48f, sliderBackdrop) { onAppearance(appearance.copy(refractionAmount = it)) }
                                SliderParameter("色散强度", "${(appearance.dispersionStrength * 100).roundToInt()}%", "dispersion-strength", appearance.dispersionStrength, 0f..1f, sliderBackdrop) {
                                    onAppearance(appearance.copy(dispersion = it > 0.01f, dispersionStrength = it))
                                }
                                GlassHairlineDivider()
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("棱镜色散", color = colors.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    LiquidToggle({ appearance.dispersion }, { onAppearance(appearance.copy(dispersion = it)) }, modifier = Modifier.semantics { contentDescription = "色散" })
                                }
                                GlassHairlineDivider()
                                Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    GlassSecondaryButton("恢复默认", { controller.applyPreset(GlassPreset.CRYSTAL) }, Modifier.fillMaxWidth(), height = 40.dp)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }

        Box(
            Modifier.fillMaxWidth().background(
                Brush.verticalGradient(0f to colors.groupedBackground.copy(alpha = 0.90f), 1f to Color.Transparent),
            ).statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            LiquidButton(
                onBack, page,
                Modifier.size(42.dp).semantics { contentDescription = "返回设置" },
                shape = CircleShape, horizontalPadding = 0.dp, minHeight = 42.dp, small = true, surfaceColor = glassTint,
            ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = colors.text, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun SliderParameter(
    title: String,
    valueLabel: String,
    tag: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    backdrop: com.kyant.backdrop.Backdrop,
    onChange: (Float) -> Unit,
) {
    val colors = AppTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = colors.text, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
            Text(valueLabel, color = colors.tertiary, fontSize = 13.sp, style = TextStyle(fontFeatureSettings = "tnum"))
        }
        Spacer(Modifier.height(12.dp))
        LiquidSlider({ value }, onChange, range, 0.001f, backdrop, Modifier.testTag("appearance-$tag").semantics { contentDescription = title })
    }
}
