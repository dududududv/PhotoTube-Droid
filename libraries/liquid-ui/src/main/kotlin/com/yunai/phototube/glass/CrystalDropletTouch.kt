package com.yunai.phototube.glass

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastFirstOrNull
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.tanh

internal fun Modifier.dropletTabGestures(
    tabsCount: Int,
    isLtr: Boolean,
    droplet: CrystalDropletMotion2D,
    navWidthPxState: State<Float>,
    haptics: HapticFeedback,
    selectCallback: State<(Int) -> Unit>,
    reselectCallback: State<() -> Unit>,
): Modifier = pointerInput(tabsCount, isLtr, droplet) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val barW = size.width.toFloat().fastCoerceAtLeast(1f)
        val navW = navWidthPxState.value.fastCoerceIn(1f, barW)
        val inNav = if (isLtr) down.position.x <= navW else down.position.x >= barW - navW
        if (!inNav) return@awaitEachGesture
        val barH = size.height.toFloat().fastCoerceAtLeast(1f)
        val insetPx = 4.dp.toPx()
        val innerW = (navW - insetPx * 2f).fastCoerceAtLeast(1f)
        val tabW = innerW / tabsCount.coerceAtLeast(1)

        fun tabAt(x: Float, w: Float, iw: Float): Int {
            val lx = if (isLtr) x - insetPx else w - insetPx - x
            return (lx * tabsCount / iw).toInt().coerceIn(0, (tabsCount - 1).coerceAtLeast(0))
        }

        val origin = droplet.committedIndex
        val downPos = down.position
        var lastDetent = tabAt(downPos.x, barW, innerW)
        var detentHit = false
        var dragged = false
        val slop = viewConfiguration.touchSlop
        val maxOverX = 14.dp.toPx()
        val maxDropY = 11.dp.toPx()
        val maxTray = 9.dp.toPx()
        val commitX = 56.dp.toPx()
        val commitY = 92.dp.toPx()
        var prevPos = downPos
        var prevTime = down.uptimeMillis

        val initLog = if (isLtr) (downPos.x - insetPx) / tabW - 0.5f else (barW - insetPx - downPos.x) / tabW - 0.5f
        droplet.onDown(initLog, Offset(downPos.x / barW, downPos.y / barH))

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.fastFirstOrNull { it.id == down.id }
            if (change == null || change.isConsumed || event.changes.size > 1) {
                droplet.settleTo(origin, tabW, isLtr)
                break
            }
            val pos = change.position
            val lw = size.width.toFloat().fastCoerceAtLeast(1f)
            val lnw = navWidthPxState.value.fastCoerceIn(1f, lw)
            val lh = size.height.toFloat().fastCoerceAtLeast(1f)
            val liw = (lnw - insetPx * 2f).fastCoerceAtLeast(1f)
            val ltw = liw / tabsCount.coerceAtLeast(1)

            if (!change.pressed) {
                change.consume()
                val left = if (isLtr) 0f else lw - lnw
                val right = if (isLtr) lnw else lw
                val outX = max(0f, max(left - pos.x, pos.x - right))
                val outY = max(0f, max(-pos.y, pos.y - lh))
                if (outX <= commitX && outY <= commitY) {
                    val target = tabAt(pos.x, lw, liw)
                    droplet.settleTo(target, ltw, isLtr)
                    if (target != origin) {
                        if (!detentHit || target != lastDetent) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectCallback.value(target)
                    } else if (!dragged) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        reselectCallback.value()
                    }
                } else droplet.settleTo(origin, ltw, isLtr)
                break
            }

            if (!dragged && (pos - downPos).getDistance() > slop) dragged = true
            if (dragged) change.consume()

            val rawLog = if (isLtr) (pos.x - insetPx) / ltw - 0.5f else (lw - insetPx - pos.x) / ltw - 0.5f
            val clamped = rawLog.fastCoerceIn(0f, (tabsCount - 1).coerceAtLeast(0).toFloat())
            val physOver = (if (isLtr) rawLog - clamped else clamped - rawLog) * ltw
            val overPx = if (abs(physOver) > 0.25f) maxOverX * tanh(physOver / (ltw * 0.80f).fastCoerceAtLeast(1f)) else 0f
            val dy = pos.y - lh * 0.5f
            val dropY = maxDropY * tanh(dy / (lh * 0.95f).fastCoerceAtLeast(1f))
            val trayX = if (abs(physOver) > 0.25f) maxTray * tanh(physOver / (ltw * 1.25f).fastCoerceAtLeast(1f)) else 0f
            val deadY = lh * 0.20f
            val trayDy = if (abs(dy) > deadY) sign(dy) * (abs(dy) - deadY) else 0f
            val trayY = if (trayDy != 0f) maxTray * tanh(trayDy / (lh * 1.45f).fastCoerceAtLeast(1f)) else 0f

            val dt = ((change.uptimeMillis - prevTime).coerceAtLeast(4L)) / 1000f
            val vx = (pos.x - prevPos.x) / dt
            val vy = (pos.y - prevPos.y) / dt
            prevPos = pos; prevTime = change.uptimeMillis

            if (dragged) {
                val hover = tabAt(pos.x, lw, liw)
                if (hover != lastDetent) {
                    lastDetent = hover; detentHit = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    droplet.pulseWobble(0.032f)
                }
            }
            droplet.onDragSync(rawLog, overPx, dropY, Offset(trayX, trayY), Offset(pos.x / lw, pos.y / lh), vx, vy, dt)
        }
    }
}
