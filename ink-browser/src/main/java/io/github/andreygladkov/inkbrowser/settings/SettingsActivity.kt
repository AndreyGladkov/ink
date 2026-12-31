package io.github.andreygladkov.inkbrowser.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.net.toUri
import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkSettingsActivity
import io.github.andreygladkov.ink.ui.confirmBeforeAction
import io.github.andreygladkov.inkbrowser.AdBlocker
import io.github.andreygladkov.inkbrowser.Blocking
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
        section(getString(R.string.settings_blocking))
        item { blocking() }
        section(getString(R.string.settings_passwords))
        item { InkSettings.rowButton(this@SettingsActivity, getString(R.string.settings_passwords_choose), ::choosePasswordManager) }
        item { InkSettings.hint(this@SettingsActivity, getString(R.string.settings_passwords_hint)) }
        section(getString(R.string.settings_site_data))
        item { clearing() }
        item { InkSettings.hint(this@SettingsActivity, getString(R.string.settings_site_data_hint)) }
    }

    override fun onStart() {
        super.onStart()
        browser.onAdBlocker = ::rebuild
    }

    override fun onStop() {
        super.onStop()
        browser.onAdBlocker = null
    }

    override fun outsideState() = browser.adBlocker

    /** One row with its hint, which tells how the download goes and so has to stay on the page of the choice. */
    private fun blocking() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(InkChoiceRow(this@SettingsActivity, getString(R.string.settings_block), Blocking.entries.map { it to getString(it.title) }, browser.blocking) {
            browser.blocking = it
            rebuild()
        })
        addView(InkSettings.hint(this@SettingsActivity, getString(blockingHint())))
    }

    private fun blockingHint() = when (browser.adBlocker.takeIf { browser.blocking.hasAdBlocker }) {
        AdBlocker.State.LOADING -> R.string.blocking_ads_loading
        AdBlocker.State.FAILED -> R.string.blocking_ads_failed
        else -> browser.blocking.hint
    }

    private fun choosePasswordManager() = try {
        startActivity(Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, "package:$packageName".toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.prompt_no_app, Toast.LENGTH_LONG).show()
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
        link(getString(R.string.about_ublock), "https://github.com/gorhill/uBlock")
        link(getString(R.string.about_ink_display), "https://opensource.org/license/mit")
    }
}
