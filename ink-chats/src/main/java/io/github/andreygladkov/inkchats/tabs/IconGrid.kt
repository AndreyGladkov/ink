package io.github.andreygladkov.inkchats.tabs

import android.annotation.SuppressLint
import android.content.Context
import android.widget.LinearLayout
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.inkchats.R

/** All icons of a folder at once; the first cell leaves the tab with letters of its name. */
@SuppressLint("ViewConstructor")
class IconGrid(context: Context, private val onChosen: (String) -> Unit) : LinearLayout(context) {
    private val cells = (listOf(FolderIcons.NONE) + FolderIcons.all.keys).associateWith(::cell)

    var chosen: String = FolderIcons.NONE
        set(value) {
            field = value
            cells.forEach { (name, cell) -> cell.isSelected = name == value }
        }

    init {
        orientation = VERTICAL
        isClickable = true
        setBackgroundColor(InkStyle.of(context).background)
        cells.values.chunked(COLUMNS).forEach { row ->
            addView(LinearLayout(context).apply { row.forEach { addView(it, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)) } }, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun cell(name: String) = InkButton(context).apply {
        isBordered = false
        minHeight = 0
        paddingDp = 0f
        showFolderIcon(name)
        setOnClickListener { onChosen(name) }
    }

    private companion object {
        const val COLUMNS = 6
    }
}

fun InkButton.showFolderIcon(name: String?) {
    icon = FolderIcons.of(name)
    text = if (icon == 0) context.getString(R.string.tab_icon_letters) else ""
    contentDescription = if (icon == 0) context.getString(R.string.tab_icon_none) else context.getString(R.string.tab_icon_named, name)
}
