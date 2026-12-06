package com.yunai.phototube.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.tanh

/**
 * 360° omnidirectional 2D liquid crystal droplet physics engine for floating tab bars:
 * zero-churn synchronous drag, rubber-band overscroll, vertical lift, and tap-flight optics.
 */
@Stable
internal class CrystalDropletMotion2D(
    private val scope: CoroutineScope,
    initialIndex: Int,
    private val tabsCount: Int,
) {
    private val settleXSpec = GlassSprings.apple<Float>(0.30f, 0.76f, 0.0005f)
    private val reboundPxSpec = GlassSprings.apple<Float>(0.30f, 0.72f, 0.1f)
    private val reboundOffsetSpec = GlassSprings.apple<Offset>(0.30f, 0.74f, Offset.VisibilityThreshold)
    private val pressSpec = GlassSprings.apple<Float>(0.20f, 0.84f, 0.001f)
    private val flightSpec = GlassSprings.apple<Float>(0.22f, 0.88f, 0.001f)
    private val scaleSpec = GlassSprings.apple<Float>(0.26f, 0.72f, 0.001f)
    private val trayScaleSpec = GlassSprings.apple<Float>(0.28f, 0.78f, 0.001f)
    private val wobbleSpec = GlassSprings.apple<Float>(0.26f, 0.68f, 0.0005f)

    private val valueAnim = Animatable(initialIndex.toFloat(), 0.0005f)
    private val overscrollXAnim = Animatable(0f, 0.1f)
    private val dropletYAnim = Animatable(0f, 0.1f)
    private val trayOffsetAnim = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)
    private val pressAnim = Animatable(0f, 0.001f)
    private val flightAnim = Animatable(0f, 0.001f)
    private val scaleAnim = Animatable(1f, 0.001f)
    private val trayScaleAnim = Animatable(0f, 0.001f)
    private val wobbleAnim = Animatable(0f, 0.0005f)

    private val _value = mutableFloatStateOf(initialIndex.toFloat())
    private val _overscrollX = mutableFloatStateOf(0f)
    private val _dropletY = mutableFloatStateOf(0f)
    private val _trayOffset = mutableStateOf(Offset.Zero)
    private val _fingerNorm = mutableStateOf(Offset(0.5f, 0.5f))

    private var valueJob: Job? = null
    private var overscrollJob: Job? = null
    private var dropletYJob: Job? = null
    private var trayJob: Job? = null
    private var pressJob: Job? = null
    private var flightJob: Job? = null
    private var scaleJob: Job? = null
    private var trayScaleJob: Job? = null
    private var wobbleJob: Job? = null

    var committedIndex: Int = initialIndex
    var isTouching: Boolean = false
    var didDragThisGesture: Boolean = false
    var dragVelX by mutableFloatStateOf(0f)
    var dragVelY by mutableFloatStateOf(0f)

    val value: Float get() = _value.floatValue
    val valueVelocity: Float get() = valueAnim.velocity
    val overscrollX: Float get() = _overscrollX.floatValue
    val overscrollXVelocity: Float get() = overscrollXAnim.velocity
    val dropletY: Float get() = _dropletY.floatValue
    val dropletYVelocity: Float get() = dropletYAnim.velocity
    val trayOffset: Offset get() = _trayOffset.value
    val fingerNorm: Offset get() = _fingerNorm.value
    val pressProgress: Float get() = pressAnim.value.fastCoerceIn(0f, 1f)
    val flightProgress: Float get() = flightAnim.value.fastCoerceIn(0f, 1f)
    val opticalActivity: Float get() = max(pressProgress, flightProgress)
    val baseScale: Float get() = scaleAnim.value
    val trayScaleProgress: Float get() = trayScaleAnim.value
    val aspectWobble: Float get() = wobbleAnim.value

    fun pulseWobble(impulse: Float = 0.045f) {
        wobbleJob?.cancel()
        wobbleJob = scope.launch { wobbleAnim.animateTo(0f, wobbleSpec, initialVelocity = impulse * 14f) }
    }

    fun steeredAngle(baseAngle: Float, velocityHintX: Float = 0f): Float {
        val p = pressProgress
        if (p > 0.001f) {
            val norm = fingerNorm
            return blendSpecularAngle(baseAngle, Offset(norm.x - 0.5f, norm.y - 0.5f), p)
        }
        val f = flightProgress
        if (f > 0.001f && abs(velocityHintX) > 20f) {
            val lead = tanh((velocityHintX / 900f).fastCoerceIn(-2f, 2f)) * 0.42f
            return blendSpecularAngle(baseAngle, Offset(lead, -0.18f), f * 0.85f)
        }
        return baseAngle
    }

    private fun releaseFlightOptics() {
        if (isTouching) return
        flightJob?.cancel(); flightJob = scope.launch { flightAnim.animateTo(0f, flightSpec) }
        scaleJob?.cancel(); scaleJob = scope.launch { scaleAnim.animateTo(1f, scaleSpec) }
    }

    private fun launchGlide(target: Float, initialVel: Float? = null, snapFrom: Float? = null, awakeFlight: Boolean = false) {
        valueJob?.cancel()
        var released = !awakeFlight
        if (awakeFlight) {
            flightJob?.cancel()
            val handoff = max(flightAnim.value, pressAnim.value)
            flightJob = scope.launch {
                if (flightAnim.value < handoff) flightAnim.snapTo(handoff)
                flightAnim.animateTo(1f, pressSpec)
            }
            scaleJob?.cancel(); scaleJob = scope.launch { scaleAnim.animateTo(1.13f, scaleSpec) }
        }
        valueJob = scope.launch {
            if (snapFrom != null) valueAnim.snapTo(snapFrom)
            val threshold = (abs(target - valueAnim.value) * 0.24f).fastCoerceIn(0.14f, 0.26f)
            val block: Animatable<Float, *>.() -> Unit = {
                _value.floatValue = value
                if (!released && abs(target - value) <= threshold) { released = true; releaseFlightOptics() }
            }
            if (initialVel != null) valueAnim.animateTo(target, settleXSpec, initialVelocity = initialVel, block = block)
            else valueAnim.animateTo(target, settleXSpec, block = block)
            if (!released) { released = true; releaseFlightOptics() }
        }
    }

    private fun reboundFloat(anim: Animatable<Float, *>, cur: Float, vel: Float, forceSnap: Boolean, assign: (Float) -> Unit): Job? {
        if (abs(cur) <= 0.1f && abs(vel) <= 120f) { assign(0f); return null }
        return scope.launch {
            if (forceSnap || abs(anim.value - cur) > 0.5f) anim.snapTo(cur)
            anim.animateTo(0f, reboundPxSpec, initialVelocity = vel) { assign(value) }
        }
    }

    fun onDown(logicalX: Float, fingerNorm: Offset) {
        isTouching = true; didDragThisGesture = false; dragVelX = 0f; dragVelY = 0f
        listOf(pressJob, flightJob, scaleJob, trayScaleJob, valueJob, overscrollJob, dropletYJob, trayJob).forEach { it?.cancel() }
        _fingerNorm.value = fingerNorm
        pressJob = scope.launch { pressAnim.animateTo(1f, pressSpec) }
        scaleJob = scope.launch { scaleAnim.animateTo(1.16f, scaleSpec) }
        trayScaleJob = scope.launch { trayScaleAnim.animateTo(1f, trayScaleSpec) }
        pulseWobble(0.04f)
        val clamped = logicalX.fastCoerceIn(0f, (tabsCount - 1).coerceAtLeast(0).toFloat())
        val cur = _value.floatValue
        launchGlide(clamped, snapFrom = if (abs(valueAnim.value - cur) > 0.002f) cur else null)
        overscrollJob = reboundFloat(overscrollXAnim, _overscrollX.floatValue, 0f, false) { _overscrollX.floatValue = it }
        dropletYJob = reboundFloat(dropletYAnim, _dropletY.floatValue, 0f, false) { _dropletY.floatValue = it }
        val startTray = _trayOffset.value
        if (startTray.getDistanceSquared() > 0.25f) {
            trayJob = scope.launch {
                if ((trayOffsetAnim.value - startTray).getDistanceSquared() > 0.25f) trayOffsetAnim.snapTo(startTray)
                trayOffsetAnim.animateTo(Offset.Zero, reboundOffsetSpec) { _trayOffset.value = value }
            }
        }
    }

    fun onDragSync(logicalX: Float, overPx: Float, yPx: Float, trayPx: Offset, norm: Offset, vx: Float, vy: Float, dt: Float) {
        didDragThisGesture = true
        valueJob?.cancel(); overscrollJob?.cancel(); dropletYJob?.cancel(); trayJob?.cancel()
        val clamped = logicalX.fastCoerceIn(0f, (tabsCount - 1).coerceAtLeast(0).toFloat())
        val cur = _value.floatValue
        val alpha = (1f - exp(-dt / 0.016f)).fastCoerceIn(0.20f, 0.85f)
        _value.floatValue = if (abs(clamped - cur) > 0.18f) cur + (clamped - cur) * alpha else clamped
        _overscrollX.floatValue = overPx
        _dropletY.floatValue = yPx
        if (trayPx != _trayOffset.value) _trayOffset.value = trayPx
        val nAlpha = (1f - exp(-dt / 0.022f)).fastCoerceIn(0.12f, 0.85f)
        val cn = _fingerNorm.value
        _fingerNorm.value = Offset(cn.x + (norm.x - cn.x) * nAlpha, cn.y + (norm.y - cn.y) * nAlpha)
        val vAlpha = (1f - exp(-dt / 0.026f)).fastCoerceIn(0.12f, 0.80f)
        dragVelX += (vx - dragVelX) * vAlpha; dragVelY += (vy - dragVelY) * vAlpha
    }

    fun settleTo(targetIndex: Int, tabWidthPx: Float = 1f, isLtr: Boolean = true) {
        val wasDrag = didDragThisGesture
        val vx = dragVelX.fastCoerceIn(-1800f, 1800f); val vy = dragVelY.fastCoerceIn(-1600f, 1600f)
        isTouching = false; didDragThisGesture = false; dragVelX = 0f; dragVelY = 0f
        committedIndex = targetIndex.coerceIn(0, (tabsCount - 1).coerceAtLeast(0))
        listOf(valueJob, overscrollJob, dropletYJob, trayJob, pressJob, flightJob, scaleJob, trayScaleJob).forEach { it?.cancel() }
        val startVal = _value.floatValue; val targetF = committedIndex.toFloat()
        val hasFlight = abs(targetF - startVal) > 0.16f
        val logVx = (if (isLtr) vx else -vx) / tabWidthPx.fastCoerceAtLeast(1f)
        launchGlide(
            target = targetF,
            initialVel = if (wasDrag) logVx * 0.45f else null,
            snapFrom = if (wasDrag || abs(valueAnim.value - startVal) > 0.002f) startVal else null,
            awakeFlight = hasFlight,
        )
        overscrollJob = reboundFloat(overscrollXAnim, _overscrollX.floatValue, if (wasDrag) vx * 0.32f else overscrollXAnim.velocity, wasDrag) { _overscrollX.floatValue = it }
        dropletYJob = reboundFloat(dropletYAnim, _dropletY.floatValue, if (wasDrag) vy * 0.38f else dropletYAnim.velocity, wasDrag) { _dropletY.floatValue = it }
        val st = _trayOffset.value
        if (st.getDistanceSquared() > 0.04f) {
            trayJob = scope.launch {
                if (wasDrag || (trayOffsetAnim.value - st).getDistanceSquared() > 0.25f) trayOffsetAnim.snapTo(st)
                val initV = if (wasDrag) Offset(vx * 0.16f, vy * 0.18f) else trayOffsetAnim.velocity
                trayOffsetAnim.animateTo(Offset.Zero, reboundOffsetSpec, initialVelocity = initV) { _trayOffset.value = value }
            }
        } else _trayOffset.value = Offset.Zero
        pressJob = scope.launch { pressAnim.animateTo(0f, pressSpec) }
        if (!hasFlight) {
            flightJob = scope.launch { flightAnim.animateTo(0f, flightSpec) }
            scaleJob = scope.launch { scaleAnim.animateTo(1f, scaleSpec) }
        }
        trayScaleJob = scope.launch { trayScaleAnim.animateTo(0f, trayScaleSpec) }
        pulseWobble(if (hasFlight) 0.05f else -0.045f)
    }

    fun syncExternal(index: Int) {
        val clamped = index.coerceIn(0, (tabsCount - 1).coerceAtLeast(0))
        if (clamped == committedIndex && !isTouching) return
        committedIndex = clamped
        if (!isTouching) {
            val s = _value.floatValue; val t = clamped.toFloat()
            launchGlide(t, snapFrom = if (abs(valueAnim.value - s) > 0.002f) s else null, awakeFlight = abs(t - s) > 0.16f)
        }
    }
}
