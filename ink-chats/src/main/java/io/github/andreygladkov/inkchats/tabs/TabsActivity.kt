package io.github.andreygladkov.inkchats.tabs

import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkToggleRow
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi

class TabsActivity : InkPagedActivity() {
    private val observer: (TdApi.Object) -> Unit = { if (it is TdApi.UpdateChatFolders) rebuildIfChanged() }

    override fun outsideState(): Any = TabOrder.all(this, session.chats)

    override fun startAction(): View = InkHeader.button(this, R.drawable.ic_add, getString(R.string.tab_new)) {
        startActivity(TabEditActivity.create(this))
    }

    override fun endAction(): View = InkHeader.back(this, ::finish)

    override fun onResume() {
        super.onResume()
        session.observe(observer)
    }

    override fun onPause() {
        super.onPause()
        session.stopObserving(observer)
    }

    override fun InkPagedItems.build() {
        section(getString(R.string.tabs))
        TabOrder.all(this@TabsActivity, session.chats).forEachIndexed { index, tab -> item { row(tab, isFirst = index == 0) } }
    }

    private fun row(tab: ChatTab, isFirst: Boolean) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(iconButton(this@TabsActivity, R.drawable.ic_arrow_upward, getString(R.string.tab_move_up, tab.label(context))).apply {
            visibility = if (isFirst) View.INVISIBLE else View.VISIBLE
            setOnClickListener {
                TabOrder.moveUp(this@TabsActivity, session.chats, tab)
                rebuildIfChanged()
            }
        })
        addView(name(tab), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    }

    private fun name(tab: ChatTab): View {
        val label = tab.label(this)
        if (!TabOrder.canHide(tab)) return InkTextView(this).apply { text = label }
        return InkToggleRow(this, label, !TabOrder.isHidden(this, tab)) { isShown -> TabOrder.setHidden(this, tab, !isShown) }
    }
}
