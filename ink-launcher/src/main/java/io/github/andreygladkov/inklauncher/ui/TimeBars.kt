package io.github.andreygladkov.inklauncher.ui

import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.withClip
import io.github.andreygladkov.inklauncher.screentime.TimeKind

/**
 * The panel has no colour, so each kind of time has a fill of its own: black for drifting, an outline for time on
 * purpose, stripes across for time not counted (like its mark, a dash) and stripes aslant for the total.
 */
fun Canvas.drawTimeBar(left: Float, top: Float, right: Float, bottom: Float, kind: TimeKind, borderPx: Int, ink: Int, paper: Int, paint: Paint) {
    paint.color = ink
    paint.style = Paint.Style.FILL
    drawRect(left, top, right, bottom, paint)
    if (kind == TimeKind.DRIFTING) return
    val innerLeft = left + borderPx
    val innerTop = top + borderPx
    val innerRight = right - borderPx
    val innerBottom = bottom - borderPx
    if (innerRight <= innerLeft || innerBottom <= innerTop) return
    paint.color = paper
    drawRect(innerLeft, innerTop, innerRight, innerBottom, paint)
    paint.color = ink
    val step = borderPx * STRIPE_STEP_BORDERS
    when (kind) {
        TimeKind.UNCOUNTED -> {
            var y = innerBottom - step
            while (y > innerTop) {
                drawRect(innerLeft, y, innerRight, y + borderPx, paint)
                y -= step
            }
        }
        TimeKind.TOTAL -> withClip(innerLeft, innerTop, innerRight, innerBottom) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = borderPx.toFloat()
            var x = innerLeft - (innerBottom - innerTop)
            while (x < innerRight) {
                drawLine(x, innerBottom, x + (innerBottom - innerTop), innerTop, paint)
                x += step
            }
            paint.style = Paint.Style.FILL
        }
        TimeKind.DRIFTING, TimeKind.ON_PURPOSE -> Unit
    }
}

private const val STRIPE_STEP_BORDERS = 4
