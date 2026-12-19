package io.github.andreygladkov.inklauncher.ui

import android.content.Context
import io.github.andreygladkov.ink.ui.iconButton

interface SideScreen {
    fun refresh() = Unit

    /** True when the screen used the back press itself. */
    fun onBack(): Boolean = false
}

fun footerButton(context: Context, icon: Int, description: Int, onClick: () -> Unit) = iconButton(context, icon, context.getString(description)).apply {
    setOnClickListener { onClick() }
}
