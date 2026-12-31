package io.github.andreygladkov.inkbrowser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.ViewConfiguration
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.PanZoomController

@SuppressLint("ViewConstructor")
class PageView(context: Context, private val onTurn: (Int) -> Unit) : GeckoView(context) {
    private val swipe = PageSwipe(ViewConfiguration.get(context).scaledTouchSlop.toFloat(), MIN_SWIPE_DP * resources.displayMetrics.density)
    private var touch = 0

    /** Android leaves a view without an id out of what it shows the password manager, and the sign-in form of the page with it. */
    init {
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_YES
    }

    /** Off on a page zoomed in, where a drag is the way to its edges, and on one that cannot be turned. */
    var canTurnBySwipe = false

    /** On while the page's own question is on the screen. */
    var isAsking = false

    /** GeckoView tells the page of a lost focus, at which a site's date, time or list field takes back the very question being typed into. */
    @SuppressLint("MissingSuperCall")
    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        if (gainFocus || !isAsking) super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return begin(event)
            MotionEvent.ACTION_POINTER_DOWN -> swipe.leaveToPage()
            MotionEvent.ACTION_MOVE -> if (swipe.move(event.x, event.y)) takeFromPage(event)
        }
        if (swipe.phase == PageSwipe.Phase.PAGE) return super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP) swipe.up(event.y).takeIf { it != 0 }?.let(onTurn)
        return true
    }

    private fun begin(event: MotionEvent): Boolean {
        val begun = ++touch
        swipe.down(event.x, event.y, canTurnBySwipe)
        onTouchEventForDetailResult(event).accept { result ->
            if (begun == touch && result?.handledResult() == PanZoomController.INPUT_RESULT_HANDLED_CONTENT) swipe.leaveToPage()
        }
        return true
    }

    private fun takeFromPage(event: MotionEvent) {
        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        super.onTouchEvent(cancel)
        cancel.recycle()
    }

    private companion object {
        const val MIN_SWIPE_DP = 40f
    }
}
