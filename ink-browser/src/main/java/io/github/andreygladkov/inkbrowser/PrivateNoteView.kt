package io.github.andreygladkov.inkbrowser

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import io.github.andreygladkov.ink.ui.InkTextView
import kotlin.math.roundToInt

/** What a private tab keeps and forgets, in a text that shrinks to stay whole over the keyboard. */
@SuppressLint("ViewConstructor")
class PrivateNoteView(context: Context) : InkTextView(context) {
    init {
        setText(R.string.private_note)
        gravity = Gravity.CENTER_VERTICAL
        val density = resources.displayMetrics.density
        val side = (SIDE_DP * density).roundToInt()
        val edge = (EDGE_DP * density).roundToInt()
        setPadding(side, edge, side, edge)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val room = MeasureSpec.getSize(heightMeasureSpec)
            val fitted = SCALES.firstOrNull { heightAt(it, widthMeasureSpec) <= room } ?: SCALES.last()
            if (textScale != fitted) textScale = fitted
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /** Another pass of its own measuring, which `measure` would skip for the same width. */
    @SuppressLint("WrongCall")
    private fun heightAt(scale: Float, widthMeasureSpec: Int): Int {
        if (textScale != scale) textScale = scale
        super.onMeasure(widthMeasureSpec, MeasureSpec.UNSPECIFIED)
        return measuredHeight
    }

    private companion object {
        const val SIDE_DP = 24f
        const val EDGE_DP = 12f
        val SCALES = (20 downTo 10).map { it / 20f }
    }
}
