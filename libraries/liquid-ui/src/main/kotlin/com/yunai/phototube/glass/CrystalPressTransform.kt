package com.yunai.phototube.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.fastCoerceIn
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.tanh

internal fun GraphicsLayerScope.applyCrystalPressTransform(
    press: CrystalPressState,
    maxDriftDp: Float = 7.0f,
    maxScaleXCap: Float = 0.11f,
    maxScaleYCap: Float = 0.11f,
) {
    val sp = press.scaleProgress
    val off = press.offset
    val vel = press.velocity
    if ((abs(sp) <= 0.0005f && off.getDistanceSquared() <= 0.01f && vel.getDistanceSquared() <= 25f) || size.isEmpty()) {
        return
    }
    if (press.allowDrift) {
        val maxDrift = maxDriftDp.dp.toPx()
        translationX = maxDrift * tanh(off.x / (maxDrift * 4.2f).fastCoerceAtLeast(1f))
        translationY = maxDrift * tanh(off.y / (maxDrift * 4.2f).fastCoerceAtLeast(1f))
        val ux = tanh(off.x / (size.width * 0.72f).fastCoerceAtLeast(1f))
        val uy = tanh(off.y / (size.height * 0.72f).fastCoerceAtLeast(1f))
        val nvx = tanh((vel.x / 1350f).fastCoerceIn(-3f, 3f))
        val nvy = tanh((vel.y / 1350f).fastCoerceIn(-3f, 3f))
        val net = ((ux * ux * 0.12f + nvx * nvx * 0.09f) - (uy * uy * 0.12f + nvy * nvy * 0.09f)).fastCoerceIn(-0.13f, 0.13f)
        val maxScaleX = (maxDrift / size.width).fastCoerceAtMost(maxScaleXCap)
        val maxScaleY = ((maxDriftDp * 0.83f).dp.toPx() / size.height).fastCoerceAtMost(maxScaleYCap)
        scaleX = (1f + maxScaleX * sp) * exp(net)
        scaleY = (1f + maxScaleY * sp) * exp(-net)
    } else {
        scaleX = 1f + (5.5f.dp.toPx() / size.width).fastCoerceAtMost(0.065f) * sp
        scaleY = 1f + (4.5f.dp.toPx() / size.height).fastCoerceAtMost(0.065f) * sp
    }
}

@Composable
fun rememberCapsulePress(enabled: Boolean = true, allowDrift: Boolean = true): CrystalPressState? {
    if (!enabled || LocalReduceMotion.current) return null
    val scope = rememberCoroutineScope()
    return remember(scope, allowDrift) { CrystalPressState(scope, allowDrift = allowDrift) }
}

@Composable
fun Modifier.capsulePress(enabled: Boolean = true, allowDrift: Boolean = false): Modifier {
    val touch = rememberCapsulePress(enabled, allowDrift = allowDrift) ?: return this
    return then(touch.gestureModifier).deformOnPress(touch)
}

fun Modifier.deformOnPress(
    touch: CrystalPressState?,
    maxDriftDp: Float = 5.5f,
    maxScaleXCap: Float = 0.095f,
    maxScaleYCap: Float = 0.095f,
): Modifier {
    if (touch == null) return this
    return drawWithContent {
        val sp = touch.scaleProgress
        val off = touch.offset
        val vel = touch.velocity
        if ((abs(sp) <= 0.0005f && off.getDistanceSquared() <= 0.01f && vel.getDistanceSquared() <= 25f) || size.isEmpty()) {
            drawContent()
            return@drawWithContent
        }
        if (touch.allowDrift) {
            val maxDrift = maxDriftDp.dp.toPx()
            val tx = maxDrift * tanh(off.x / (maxDrift * 4.2f).fastCoerceAtLeast(1f))
            val ty = maxDrift * tanh(off.y / (maxDrift * 4.2f).fastCoerceAtLeast(1f))
            val ux = tanh(off.x / (size.width * 0.72f).fastCoerceAtLeast(1f))
            val uy = tanh(off.y / (size.height * 0.72f).fastCoerceAtLeast(1f))
            val nvx = tanh((vel.x / 1350f).fastCoerceIn(-3f, 3f))
            val nvy = tanh((vel.y / 1350f).fastCoerceIn(-3f, 3f))
            val net = ((ux * ux * 0.12f + nvx * nvx * 0.09f) - (uy * uy * 0.12f + nvy * nvy * 0.09f)).fastCoerceIn(-0.13f, 0.13f)
            val sx = (1f + (maxDrift / size.width).fastCoerceAtMost(maxScaleXCap) * sp) * exp(net)
            val sy = (1f + ((maxDriftDp * 0.83f).dp.toPx() / size.height).fastCoerceAtMost(maxScaleYCap) * sp) * exp(-net)
            withTransform({ translate(tx, ty); scale(sx, sy, center) }) {
                this@drawWithContent.drawContent()
            }
        } else {
            val sx = 1f + (5.5.dp.toPx() / size.width).fastCoerceAtMost(0.065f) * sp
            val sy = 1f + (4.5.dp.toPx() / size.height).fastCoerceAtMost(0.065f) * sp
            withTransform({ scale(sx, sy, center) }) {
                this@drawWithContent.drawContent()
            }
        }
    }
}
