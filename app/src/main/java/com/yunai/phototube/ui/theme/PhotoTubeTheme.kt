package com.yunai.phototube.ui.theme

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import com.yunai.phototube.glass.GlassAppearance
import com.yunai.phototube.glass.GlassPreset
import com.yunai.phototube.glass.LocalGlassPalette
import com.yunai.phototube.glass.LocalReduceMotion

enum class ThemeMode(val label: String) { SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色") }

enum class ThemeAccent(val label: String, val light: Color, val dark: Color) {
    BLUE("海蓝", Color(0xFF007AFF), Color(0xFF0A84FF)),
    ORANGE("琥珀", Color(0xFFE05500), Color(0xFFFF6200)),
    EMERALD("翡翠", Color(0xFF059669), Color(0xFF10B981)),
    ROSE("绯红", Color(0xFFE11D48), Color(0xFFFF2D55)),
    PURPLE("紫罗兰", Color(0xFF7C3AED), Color(0xFF8B5CF6)),
    GOLD("流金", Color(0xFFC28312), Color(0xFFE8A838)),
}

/** Semantic roles shared by every screen, sheet and custom glass component. */
@Immutable
data class AppColors(
    val background: Color,
    val groupedBackground: Color,
    val group: Color,
    val text: Color,
    val secondary: Color,
    val glass: Color,
    val separator: Color,
    val accent: Color,
    val selected: Color,
    val subtle: Color,
    val destructive: Color,
    val warning: Color,
    val tertiary: Color = secondary,
    val onAccent: Color = Color.White,
    val accentSoft: Color = accent,
    val cardBorderTop: Color = separator,
    val cardBorderMid: Color = separator,
    val cardBorderBottom: Color = separator,
    val rowPress: Color = subtle,
)

val LocalAppColors = staticCompositionLocalOf<AppColors> { error("PhotoTubeTheme missing") }
val LocalThemeController = staticCompositionLocalOf<ThemeController> { error("PhotoTubeTheme missing") }
val LocalDarkTheme = staticCompositionLocalOf { false }

object AppTheme {
    val colors: AppColors @Composable @ReadOnlyComposable get() = LocalAppColors.current
}

/** Media overlays retain crisp OLED contrast against images in either app theme. */
object MediaColors {
    const val readableScrimAlpha = 0.68f
    val destructive = Color(0xFFFF453A)
    val background = Color(0xFF050608)
    val detailPanel = Color(0xFF141416)
    val crystalTint = Color(0xFF14161D).copy(alpha = 0.28f)
    val overlayTint = Color(0xFF14161D).copy(alpha = 0.42f)
    val text = Color.White.copy(alpha = 0.96f)
    val secondary = Color.White.copy(alpha = 0.68f)
    val tertiary = Color.White.copy(alpha = 0.46f)
    val scrim = Color.Black
}

@Stable
class ThemeController(context: Context) {
    private val nightModeManager = context.applicationContext.getSystemService(UiModeManager::class.java)
    private val preferences = context.applicationContext.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val isV2 = preferences.getBoolean("crystal_v2", false)

    var mode by mutableStateOf(ThemeMode.entries.firstOrNull { it.name == preferences.getString("mode", null) } ?: ThemeMode.SYSTEM)
        private set
    var accent by mutableStateOf(ThemeAccent.entries.firstOrNull { it.name == preferences.getString("accent", null) } ?: ThemeAccent.BLUE)
        private set
    var preset by mutableStateOf(GlassPreset.entries.firstOrNull { it.name == preferences.getString("preset", null) } ?: GlassPreset.CRYSTAL)
        private set
    var glass by mutableStateOf(
        if (isV2) GlassAppearance(
            blur = preferences.getFloat("blur", GlassAppearance.Crystal.blur).coerceIn(0f, 24f),
            refractionHeight = preferences.getFloat("height", GlassAppearance.Crystal.refractionHeight).coerceIn(0f, 24f),
            refractionAmount = preferences.getFloat("amount", GlassAppearance.Crystal.refractionAmount).coerceIn(0f, 48f),
            dispersion = preferences.getBoolean("dispersion", true),
            dispersionStrength = preferences.getFloat("dispersion_strength", GlassAppearance.Crystal.dispersionStrength).coerceIn(0f, 1f),
        ) else GlassPreset.CRYSTAL.appearance,
    )
        private set
    var opacity by mutableFloatStateOf(
        if (isV2) preferences.getFloat("opacity", GlassPreset.CRYSTAL.opacity).coerceIn(0.10f, 0.70f)
        else GlassPreset.CRYSTAL.opacity,
    )
        private set

    fun applyPreset(value: GlassPreset) {
        preset = value
        opacity = value.opacity
        glass = value.appearance
        preferences.edit {
            putBoolean("crystal_v2", true)
            putString("preset", value.name)
            putFloat("opacity", value.opacity)
            putFloat("blur", value.appearance.blur)
            putFloat("height", value.appearance.refractionHeight)
            putFloat("amount", value.appearance.refractionAmount)
            putBoolean("dispersion", value.appearance.dispersion)
            putFloat("dispersion_strength", value.appearance.dispersionStrength)
        }
    }

    fun updateGlass(value: GlassAppearance) {
        glass = value
        preferences.edit {
            putBoolean("crystal_v2", true)
            putFloat("blur", value.blur)
            putFloat("height", value.refractionHeight)
            putFloat("amount", value.refractionAmount)
            putBoolean("dispersion", value.dispersion)
            putFloat("dispersion_strength", value.dispersionStrength)
        }
    }

    fun updateOpacity(value: Float) {
        opacity = value.coerceIn(0.10f, 0.70f)
        preferences.edit { putBoolean("crystal_v2", true); putFloat("opacity", opacity) }
    }

    fun updateMode(value: ThemeMode) {
        mode = value
        preferences.edit { putString("mode", value.name) }
        syncNativeMode(value)
    }

    internal fun syncNativeMode(value: ThemeMode = mode) {
        nightModeManager.setApplicationNightMode(
            when (value) {
                ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }

    fun updateAccent(value: ThemeAccent) {
        accent = value
        preferences.edit { putString("accent", value.name) }
    }
}

@Composable
fun PhotoTubeTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val controller = remember { ThemeController(context) }
    LaunchedEffect(controller) { controller.syncNativeMode() }
    val dark = when (controller.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val palette = remember(dark, controller.accent) { createThemePalette(dark, controller.accent) }
    val mediaHandoff = remember { com.yunai.phototube.ui.media.MediaSourceHandoff() }
    CompositionLocalProvider(
        com.yunai.phototube.ui.media.LocalMediaSourceHandoff provides mediaHandoff,
        LocalAppColors provides palette.colors,
        LocalThemeController provides controller,
        LocalDarkTheme provides dark,
        LocalGlassPalette provides palette.glass,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(colorScheme = palette.scheme) {
            ThemeSystemBars()
            content()
        }
    }
}

/** Call inside each fullscreen Dialog as it owns a separate Window. */
@Composable
fun ThemeSystemBars(media: Boolean = false) {
    val view = LocalView.current
    val dark = LocalDarkTheme.current || media
    val context = LocalContext.current
    DisposableEffect(view, dark, context) {
        fun applyAppearance() {
            val window = (view.parent as? DialogWindowProvider)?.window ?: context.activity()?.window
            window?.let {
                WindowCompat.getInsetsController(it, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
                it.isNavigationBarContrastEnforced = false
            }
        }
        val update = Runnable { applyAppearance() }
        val observer = view.viewTreeObserver
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { if (it) view.post(update) }
        observer.addOnWindowFocusChangeListener(listener)
        view.post(update)
        onDispose {
            view.removeCallbacks(update)
            if (observer.isAlive) observer.removeOnWindowFocusChangeListener(listener)
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
