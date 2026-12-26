package io.github.andreygladkov.inkbrowser.settings

import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkSettingsActivity
import io.github.andreygladkov.inkbrowser.Browser
import io.github.andreygladkov.inkbrowser.R

class SettingsActivity : InkSettingsActivity() {
    override val appTab = AppTab(R.string.settings_tab_pages, R.drawable.ic_tabs) {
        section(getString(R.string.settings_tab_pages))
        item {
            val browser = Browser.of(this@SettingsActivity)
            InkSettings.onOff(this@SettingsActivity, R.string.settings_black_and_white, browser.inkDisplay.isOn) { isOn -> browser.changeInkDisplay { this.isOn = isOn } }
        }
        item { InkSettings.hint(this@SettingsActivity, getString(R.string.settings_black_and_white_hint)) }
    }

    override fun aboutNotes() = listOf(getString(R.string.about_license))

    override fun InkPagedItems.addOwnComponents() {
        link(getString(R.string.about_geckoview), "https://www.mozilla.org/MPL/2.0/")
        link(getString(R.string.about_ink_display), "https://opensource.org/license/mit")
    }
}
