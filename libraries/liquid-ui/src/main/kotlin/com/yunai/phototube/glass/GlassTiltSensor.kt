package com.yunai.phototube.glass

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.fastCoerceIn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tanh

/** Zero-recomposition specular tilt angle holder driven by low-power gravity sensor EMA. */
@Stable
class GlassTiltState(initialAngle: Float = 45f) {
    private val _angle = mutableFloatStateOf(initialAngle)
    val angle: Float get() = _angle.floatValue

    internal fun updateIfSignificant(newAngle: Float) {
        if (abs(newAngle - _angle.floatValue) >= 0.25f) {
            _angle.floatValue = newAngle
        }
    }

    internal fun reset() {
        if (_angle.floatValue != 45f) _angle.floatValue = 45f
    }
}

val LocalGlassTilt = staticCompositionLocalOf { GlassTiltState(45f) }

/** Singularity-free 2D unit-vector specular light steering without ±180° flips. */
internal fun blendSpecularAngle(
    baseAngleDeg: Float,
    normalizedOffsetFromCenter: Offset,
    strength: Float,
): Float {
    val s = strength.fastCoerceIn(0f, 1f)
    if (s <= 0.001f) return baseAngleDeg
    val nx = normalizedOffsetFromCenter.x * 2.2f
    val ny = normalizedOffsetFromCenter.y * 2.2f
    val r = hypot(nx, ny)
    val radial = if (r > 1e-4f) tanh(r) / r else 1f
    val baseRad = baseAngleDeg * (PI / 180.0).toFloat()
    val vx = cos(baseRad) + nx * radial * 0.45f * s
    val vy = sin(baseRad) + ny * radial * 0.45f * s
    return (atan2(vy.toDouble(), vx.toDouble()) * 180.0 / PI).toFloat()
}

/** Binds low-power gravity specular tilt while host Activity is resumed and motion is enabled. */
@Composable
fun BindGlassTiltSensor(tiltState: GlassTiltState, enabled: Boolean = !LocalReduceMotion.current) {
    val context = LocalContext.current
    DisposableEffect(context, tiltState, enabled) {
        if (!enabled) {
            tiltState.reset()
            return@DisposableEffect onDispose {}
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) {
            tiltState.reset()
            return@DisposableEffect onDispose {}
        }
        var filteredX = 0f
        var initialized = false
        var registered = false
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val gx = event.values.getOrNull(0) ?: return
                filteredX = if (!initialized) { initialized = true; gx } else filteredX + 0.08f * (gx - filteredX)
                tiltState.updateIfSignificant(45f + (filteredX / 9.81f).coerceIn(-1f, 1f) * 28f)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        fun register() {
            if (!registered) registered = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        fun unregister() {
            if (registered) { manager.unregisterListener(listener); registered = false }
        }
        val hostActivity = context.findActivity()
        val app = context.applicationContext as? Application
        val lifecycleCallbacks = if (hostActivity != null && app != null) {
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) { if (activity === hostActivity) register() }
                override fun onActivityPaused(activity: Activity) { if (activity === hostActivity) unregister() }
                override fun onActivityCreated(a: Activity, b: Bundle?) = Unit
                override fun onActivityStarted(a: Activity) = Unit
                override fun onActivityStopped(a: Activity) = Unit
                override fun onActivitySaveInstanceState(a: Activity, b: Bundle) = Unit
                override fun onActivityDestroyed(a: Activity) = Unit
            }.also(app::registerActivityLifecycleCallbacks)
        } else null
        register()
        onDispose {
            lifecycleCallbacks?.let { app?.unregisterActivityLifecycleCallbacks(it) }
            unregister()
            tiltState.reset()
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
