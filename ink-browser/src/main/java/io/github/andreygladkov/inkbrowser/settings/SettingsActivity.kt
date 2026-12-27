package io.github.andreygladkov.inkbrowser.settings

import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkSettingsActivity
import io.github.andreygladkov.ink.ui.confirmBeforeAction
import io.github.andreygladkov.inkbrowser.Browser
import io.github.andreygladkov.inkbrowser.R
import io.github.andreygladkov.inkbrowser.SearchEngine

class SettingsActivity : InkSettingsActivity() {
    private val browser by lazy { Browser.of(this) }

    override val appTab = AppTab(R.string.settings_tab_pages, R.drawable.ic_tabs) {
        section(getString(R.string.settings_tab_pages))
        item {
            InkChoiceRow(this@SettingsActivity, getString(R.string.settings_site_text), Browser.TEXT_PERCENTS.map { it to getString(R.string.settings_percent, it) }, browser.textPercent) { browser.textPercent = it }
        }
        item {
            InkSettings.onOff(this@SettingsActivity, R.string.settings_black_and_white, browser.inkDisplay.isOn) { isOn -> browser.changeInkDisplay { this.isOn = isOn } }
        }
        item { InkSettings.hint(this@SettingsActivity, getString(R.string.settings_black_and_white_hint)) }
        item {
            InkChoiceRow(this@SettingsActivity, getString(R.string.settings_search), SearchEngine.entries.map { it to getString(it.title) }, browser.searchEngine) { browser.searchEngine = it }
        }
        section(getString(R.string.settings_site_data))
        item { clearing() }
        item { InkSettings.hint(this@SettingsActivity, getString(R.string.settings_site_data_hint)) }
    }

    private fun clearing() = InkSettings.rowButton(this, getString(R.string.settings_site_data_clear)) {}.apply {
        val clear = {
            setOnClickListener(null)
            setText(R.string.settings_site_data_clearing)
            browser.clearSiteData { isCleared -> setText(if (isCleared) R.string.settings_site_data_cleared else R.string.settings_site_data_failed) }
        }
        if (browser.isClearing) clear() else confirmBeforeAction(R.string.settings_site_data_confirm, action = clear)
    }

    override fun aboutNotes() = listOf(getString(R.string.about_license))

    override fun InkPagedItems.addOwnComponents() {
        link(getString(R.string.about_geckoview), "https://www.mozilla.org/MPL/2.0/")
        link(getString(R.string.about_ink_display), "https://opensource.org/license/mit")
    }
}
