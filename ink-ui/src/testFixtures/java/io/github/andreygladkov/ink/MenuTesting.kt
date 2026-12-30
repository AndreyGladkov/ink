package io.github.andreygladkov.ink

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import io.github.andreygladkov.ink.ui.InkButton
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.Duration

fun ViewGroup.menuButton(name: String): InkButton = find<InkButton>().single { it.isShown && it.contentDescription == name }

/** Opens the block of actions of the button called [name] and returns its rows. */
fun ViewGroup.openMenu(name: String = "Действия"): List<InkButton> {
    menuButton(name).performClick()
    return (shadowOf(RuntimeEnvironment.getApplication()).latestPopupWindow.contentView as ViewGroup).find<InkButton>()
}

fun ViewGroup.menuItem(label: String, name: String = "Действия"): InkButton = openMenu(name).single { it.text.toString() == label }

/** An action that asks first takes a second tap only once its question could be read. */
fun letQuestionBeRead() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

fun View.windowLeft(): Int = IntArray(2).also(::getLocationInWindow)[0]
