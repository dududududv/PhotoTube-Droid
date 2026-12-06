package com.yunai.phototube.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastFirstOrNull
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asComposeShader
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.exp

/**
 * High-tension iOS liquid press controller with decoupled smooth light anchor and 2D elastic
 * rebound. Uses [PointerEventPass.Final] so parent LazyColumn/LazyRow scroll cancels press cleanly.
 */
@Stable
class CrystalPressState(
    private val animationScope: CoroutineScope,
    private val normOverride: (() -> Offset)? = null,
    internal val allowDrift: Boolean = true,
) {
    private val pressSpec = GlassSprings.apple<Float>(0.22f, 0.78f, 0.001f)
    private val scaleSpec = GlassSprings.apple<Float>(0.28f, 0.52f, 0.001f)
    private val dragReboundSpec = GlassSprings.apple<Offset>(0.32f, 0.50f, Offset.VisibilityThreshold)

    private val pressAnim = Animatable(0f, 0.001f)
    private val scaleAnim = Animatable(0f, 0.001f)
    private val dragReboundAnim = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)

    private val _fingerNorm = mutableStateOf(Offset(0.5f, 0.5f))
    private val _dragDelta = mutableStateOf(Offset.Zero)
    private val _dragVel = mutableStateOf(Offset.Zero)
    private var isTouching = false

    private var pressJob: Job? = null
    private var scaleJob: Job? = null
    private var dragJob: Job? = null

    val pressProgress: Float get() = pressAnim.value.fastCoerceIn(0f, 1f)
    val scaleProgress: Float get() = scaleAnim.value
    val offset: Offset get() = _dragDelta.value
    val velocity: Offset get() = if (isTouching) _dragVel.value else dragReboundAnim.velocity
    val fingerNorm: Offset get() = normOverride?.invoke() ?: _fingerNorm.value

    fun steeredAngle(baseAngle: Float): Float {
        val p = pressProgress
        if (p <= 0.001f) return baseAngle
        val norm = fingerNorm
        return blendSpecularAngle(baseAngle, Offset(norm.x - 0.5f, norm.y - 0.5f), p)
    }

    private val causticShader =
        if (isRuntimeShaderSupported()) RuntimeShader(CAUSTIC_SHEEN_SHADER) else null

    fun sheenModifier(dark: Boolean = true): Modifier = Modifier.drawWithContent {
        drawContent()
        val p = pressProgress
        if (p > 0.005f && causticShader != null && !size.isEmpty()) {
            val norm = fingerNorm
            causticShader.apply {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("position", norm.x * size.width, norm.y * size.height)
                setFloatUniform("progress", p)
                setFloatUniform("isDark", if (dark) 1f else 0f)
            }
            drawRect(ShaderBrush(causticShader.asComposeShader()), blendMode = BlendMode.SrcOver)
        }
    }

    private fun startPress(downPos: Offset, width: Float, height: Float) {
        isTouching = true
        _dragVel.value = Offset.Zero
        pressJob?.cancel()
        scaleJob?.cancel()
        dragJob?.cancel()
        _fingerNorm.value = Offset(downPos.x / width.fastCoerceAtLeast(1f), downPos.y / height.fastCoerceAtLeast(1f))
        pressJob = animationScope.launch { pressAnim.animateTo(1f, pressSpec) }
        scaleJob = animationScope.launch { scaleAnim.animateTo(1f, scaleSpec) }
        val currentDrag = _dragDelta.value
        if (currentDrag.getDistanceSquared() > 0.25f) {
            dragJob = animationScope.launch {
                dragReboundAnim.snapTo(currentDrag)
                dragReboundAnim.animateTo(Offset.Zero, dragReboundSpec) { _dragDelta.value = value }
            }
        }
    }

    private fun updateDrag(pos: Offset, startPos: Offset, width: Float, height: Float, dtSec: Float) {
        if (dragJob?.isActive == true) dragJob?.cancel()
        val targetNorm = Offset(pos.x / width.fastCoerceAtLeast(1f), pos.y / height.fastCoerceAtLeast(1f))
        val normAlpha = (1f - exp(-dtSec / 0.022f)).fastCoerceIn(0.12f, 0.85f)
        val curNorm = _fingerNorm.value
        _fingerNorm.value = Offset(
            curNorm.x + (targetNorm.x - curNorm.x) * normAlpha,
            curNorm.y + (targetNorm.y - curNorm.y) * normAlpha,
        )
        if (!allowDrift) return
        val targetDelta = pos - startPos
        val deltaAlpha = (1f - exp(-dtSec / 0.012f)).fastCoerceIn(0.18f, 0.92f)
        val curDelta = _dragDelta.value
        val nextDelta = Offset(
            curDelta.x + (targetDelta.x - curDelta.x) * deltaAlpha,
            curDelta.y + (targetDelta.y - curDelta.y) * deltaAlpha,
        )
        val instVel = Offset((nextDelta.x - curDelta.x) / dtSec, (nextDelta.y - curDelta.y) / dtSec)
        val velAlpha = (1f - exp(-dtSec / 0.028f)).fastCoerceIn(0.12f, 0.80f)
        val prevVel = _dragVel.value
        _dragVel.value = Offset(
            prevVel.x + (instVel.x - prevVel.x) * velAlpha,
            prevVel.y + (instVel.y - prevVel.y) * velAlpha,
        )
        _dragDelta.value = nextDelta
    }

    private fun endPress() {
        isTouching = false
        pressJob?.cancel()
        scaleJob?.cancel()
        dragJob?.cancel()
        pressJob = animationScope.launch { pressAnim.animateTo(0f, pressSpec) }
        scaleJob = animationScope.launch { scaleAnim.animateTo(0f, scaleSpec) }
        val from = _dragDelta.value
        val releaseVel = Offset(
            _dragVel.value.x.fastCoerceIn(-1600f, 1600f),
            _dragVel.value.y.fastCoerceIn(-1600f, 1600f),
        )
        _dragVel.value = Offset.Zero
        if (from.getDistanceSquared() > 0.01f || releaseVel.getDistanceSquared() > 100f) {
            dragJob = animationScope.launch {
                dragReboundAnim.snapTo(from)
                dragReboundAnim.animateTo(Offset.Zero, dragReboundSpec, initialVelocity = releaseVel) {
                    _dragDelta.value = value
                }
            }
        } else {
            _dragDelta.value = Offset.Zero
        }
    }

    val gestureModifier: Modifier = Modifier.pointerInput(animationScope, allowDrift) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            val startPos = down.position
            var lastPos = startPos
            var lastTime = down.uptimeMillis
            startPress(startPos, size.width.toFloat(), size.height.toFloat())
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.fastFirstOrNull { it.id == down.id }
                if (change == null || !change.pressed || change.isConsumed) {
                    endPress()
                    break
                }
                if (change.position != lastPos) {
                    val dtSec = ((change.uptimeMillis - lastTime).coerceAtLeast(4L)) / 1000f
                    lastPos = change.position
                    lastTime = change.uptimeMillis
                    updateDrag(change.position, startPos, size.width.toFloat(), size.height.toFloat(), dtSec)
                }
            }
        }
    }
}
