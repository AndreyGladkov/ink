package io.github.andreygladkov.ink.eink

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.VisibleForTesting
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.inkPrefs
import kotlin.math.roundToInt

/**
 * A pixel look an app may take up at start with [attach]: titles and figures in a pixel face, icons drawn as square
 * pixels. The user can turn it off in the display settings; apps that never attach keep their usual face and icons.
 */
object InkPixels {
    const val PREF_PIXELS = "style_pixels"

    var face: Typeface? = null

    var isAvailable: Boolean = false
        private set

    /** How many of the face's pixels make up its size. */
    var faceGrid: Int = 8

    val isOn: Boolean get() = face != null

    fun attach(context: Context) {
        isAvailable = true
        refresh(context)
    }

    @VisibleForTesting
    fun detach() {
        isAvailable = false
        face = null
    }

    fun refresh(context: Context) {
        face = if (isAvailable && context.inkPrefs().getBoolean(PREF_PIXELS, true)) context.resources.getFont(R.font.press_start_2p) else null
    }

    /** The face is wide and heavy, so a title at the text size already outweighs the list below it. */
    const val TITLE_SCALE = 1f

    /**
     * At a size of whole multiples of [faceGrid] every pixel of a glyph covers the same screen pixels, which keeps
     * the strokes even with no antialiasing to blur them.
     */
    fun sizePx(px: Float): Float = ((px / faceGrid).roundToInt().coerceAtLeast(1) * faceGrid).toFloat()

    /** A rounded corner of the pixel look: the corner square of side [cut] is left out, as in old game screens. */
    fun drawRect(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, cut: Float, paint: Paint,
                 cutsLeft: Boolean = true, cutsRight: Boolean = true) {
        canvas.drawRect(left + if (cutsLeft) cut else 0f, top, right - if (cutsRight) cut else 0f, bottom, paint)
        canvas.drawRect(left, top + cut, right, bottom - cut, paint)
    }
}
