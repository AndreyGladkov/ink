package io.github.andreygladkov.inkphone

import android.view.View

interface TabScreen {
    /** The row with the page buttons and the screen's actions, shown under the tabs at the very bottom. */
    val pageRow: View
    fun onResume() {}
    fun onShown() {}
    fun onHidden() {}
    fun onBackPressed(): Boolean = false
    fun onPermissionsResult() {}
}
