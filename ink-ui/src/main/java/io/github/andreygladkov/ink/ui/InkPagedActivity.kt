package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import io.github.andreygladkov.ink.shared.SharedSettings

/**
 * A nested screen of rows, paged or scrolled like the app's lists, that keeps its place when recreated. It has no
 * header: the start of the page row holds [startAction], and the way back is the system's.
 */
abstract class InkPagedActivity : Activity() {
    private lateinit var list: InkPagedList
    private lateinit var items: InkPagedItems
    private var shownState: Any? = null
    private lateinit var look: List<Any>

    protected abstract fun InkPagedItems.build()

    /** What the rows show from outside the app's preferences; the screen is built again on return only when it changed. */
    protected open fun outsideState(): Any? = null

    /** The screen's main action, such as editing what it shows, at the start of the page row. */
    protected open fun startAction(): View? = null

    /** What else can be done here, such as deleting what it shows, at the end of the page row. */
    protected open fun endAction(): View? = null

    /** A bar under the rows, such as tabs, made once when the screen is created. */
    protected open fun bottomBar(): View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = SharedSettings.look(this)
        // A page shrunk for the keyboard is laid out again with new views, and the field being typed into loses
        // focus, so the window pans to the field instead.
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
        list = InkPagedList(this, dividers = false)
        startAction()?.let { list.addFooterView(it, atStart = true) }
        endAction()?.let(list::addFooterView)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            bottomBar()?.let {
                if (it is InkTabBar<*>) addView(InkTabRow(this@InkPagedActivity, it), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                else addView(it, InkFloatingBar.layoutParams(this@InkPagedActivity))
                addView(list.detachFooter(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }, padForKeyboard = false)
        shownState = outsideState()
        items = items()
        list.setAdapter(items, savedInstanceState?.getString(STATE_KEY)?.let(items::positionOf) ?: 0)
    }

    override fun onResume() {
        super.onResume()
        if (SharedSettings.look(this) != look) return recreate()
        rebuildIfChanged()
    }

    protected fun rebuildIfChanged() {
        if (outsideState() != shownState) rebuild()
    }

    protected fun rebuild() {
        shownState = outsideState()
        val key = items.keyAt(list.firstPosition)
        items = items()
        list.replaceAdapter(items, key?.let(items::positionOf) ?: list.firstPosition.coerceAtMost(items.count - 1).coerceAtLeast(0))
    }

    protected fun rebuildFromTop() {
        shownState = outsideState()
        items = items()
        list.setAdapter(items)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        items.keyAt(list.firstPosition)?.let { outState.putString(STATE_KEY, it) }
    }

    private fun items() = InkPagedItems(this).apply { build() }

    private companion object {
        const val STATE_KEY = "paged_key"
    }
}
