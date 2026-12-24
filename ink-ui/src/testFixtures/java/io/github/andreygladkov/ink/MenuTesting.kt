package io.github.andreygladkov.ink

import android.view.View
import android.view.ViewGroup
import io.github.andreygladkov.ink.ui.InkButton
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

fun ViewGroup.menuButton(name: String): InkButton = find<InkButton>().single { it.isShown && it.contentDescription == name }

/** Opens the block of actions of the button called [name] and returns its rows. */
fun ViewGroup.openMenu(name: String = "Действия"): List<InkButton> {
    menuButton(name).performClick()
    return (shadowOf(RuntimeEnvironment.getApplication()).latestPopupWindow.contentView as ViewGroup).find<InkButton>()
}

fun ViewGroup.menuItem(label: String, name: String = "Действия"): InkButton = openMenu(name).single { it.text.toString() == label }

fun View.windowLeft(): Int = IntArray(2).also(::getLocationInWindow)[0]
