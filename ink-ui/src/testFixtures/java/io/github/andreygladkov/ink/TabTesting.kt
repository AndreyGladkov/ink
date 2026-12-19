package io.github.andreygladkov.ink

import android.app.Activity
import android.os.Looper
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTabBar
import org.robolectric.Shadows.shadowOf
import java.time.Duration

fun tabBar(activity: Activity): InkTabBar<*> = contentRoot(activity).find<InkTabBar<*>>().single()

fun selectedTab(activity: Activity): String = tabBar(activity).find<InkButton>().single { it.isSelected }.tabName()

/** Taps the tab and lets the bar show its content, which it does a frame after the tap is drawn. */
fun openTab(activity: Activity, label: String) {
    tabBar(activity).find<InkButton>().single { it.tabName() == label }.performClick()
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
}

fun tabLabels(activity: Activity): List<String> = tabBar(activity).find<InkButton>().map { it.tabName() }

/** A tab shown as an icon is named by its description, one shown as a word by its text. */
private fun InkButton.tabName() = (contentDescription ?: text).toString()

/** Opens every tab in turn and gathers what [onTab] finds there; the last tab is left open. */
fun <T> acrossTabs(activity: Activity, onTab: () -> List<T>): List<T> = tabLabels(activity).flatMap { label ->
    openTab(activity, label)
    onTab()
}
