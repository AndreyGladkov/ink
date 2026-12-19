package io.github.andreygladkov.inkphone

import android.view.View
import io.github.andreygladkov.ink.ui.PickingBar

interface TabScreen {
    /** The row with the page buttons and the screen's actions, shown under the tabs at the very bottom. */
    val pageRow: View

    /** Laid over the tabs, which it hides while the screen shows it. */
    val overTabs: PickingBar? get() = null
    fun onResume() {}
    fun onShown() {}
    fun onHidden() {}
    fun onBackPressed(): Boolean = false
    fun onPermissionsResult() {}
}
