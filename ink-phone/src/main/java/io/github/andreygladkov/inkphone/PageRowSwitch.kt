package io.github.andreygladkov.inkphone

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isInvisible
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.iconButton

class PageRowSwitch(private val context: Context, list: InkPagedList, start: Option, end: Option, private val onSelect: () -> Unit) {
    class Option(@DrawableRes val icon: Int, @StringRes val title: Int)

    private val startButton = button(start)
    private val endButton = button(end)

    val isEndSelected get() = endButton.isSelected

    var isHidden = false
        set(value) {
            field = value
            startButton.isInvisible = value
            endButton.isInvisible = value
        }

    init {
        startButton.isSelected = true
        list.addFooterView(startButton, atStart = true)
        list.addFooterView(endButton)
    }

    private fun button(option: Option) = iconButton(context, option.icon, context.getString(option.title)).apply {
        setOnClickListener { select(this) }
    }

    private fun select(button: InkButton) {
        if (button.isSelected) return
        startButton.isSelected = button === startButton
        endButton.isSelected = button === endButton
        onSelect()
    }
}
