package io.github.andreygladkov.inknotes.browse

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView

class EntryList(private val context: Context, @param:StringRes private val empty: Int) {
    class Entry(val key: String, val text: CharSequence, val open: () -> Unit)

    val list = InkPagedList(context)
    private val emptyLabel = InkTextView(context).apply {
        gravity = Gravity.CENTER
        visibility = View.GONE
    }
    private var entries: List<Entry>? = null
    private val rows = object : InkPagedList.Adapter {
        override val count: Int get() = entries.orEmpty().size
        override fun itemId(position: Int) = position.toLong()
        override fun createView(position: Int) = row(entries.orEmpty()[position])
    }

    val view = FrameLayout(context).apply {
        addView(list)
        addView(emptyLabel, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
    }

    fun show(entries: List<Entry>, @StringRes empty: Int = this.empty) {
        emptyLabel.setText(empty)
        emptyLabel.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        val previous = this.entries
        if (previous != null && previous.map { it.key to it.text.toString() } == entries.map { it.key to it.text.toString() }) return
        val firstKey = previous?.getOrNull(list.firstPosition)?.key
        this.entries = entries
        list.replaceAdapter(rows, entries.indexOfFirst { it.key == firstKey }.coerceAtLeast(0))
    }

    private fun row(entry: Entry) = InkButton(context).apply {
        text = entry.text
        isBordered = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setOnClickListener { entry.open() }
    }
}
