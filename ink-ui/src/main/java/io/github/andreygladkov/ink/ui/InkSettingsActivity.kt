package io.github.andreygladkov.ink.ui

import android.os.Bundle
import android.view.View
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.inkPrefs

/**
 * Settings laid out alike in every ink app: the app's own tab first, then tabs that are the same everywhere, so
 * shared settings are always found in the same place. Apps never add rows to the shared tabs beyond what the hooks
 * here let them.
 */
abstract class InkSettingsActivity : InkPagedActivity() {
    class AppTab(@StringRes val title: Int, @DrawableRes val icon: Int, val build: InkPagedItems.() -> Unit)

    private enum class Kind { APP, GENERAL, A9, ABOUT }

    private class Tab(val kind: Kind, override val title: Int, override val icon: Int, val build: InkPagedItems.() -> Unit) : InkTab

    /** Null for an app without settings of its own. */
    protected open val appTab: AppTab? = null

    protected open fun hapticChannels(): List<Pair<HapticChannel, String>> =
        listOf(HapticChannel.BUTTONS to getString(R.string.settings_haptic_buttons))

    protected open fun a9Rows(): List<() -> View> = emptyList()

    protected abstract fun aboutNotes(): List<String>

    /** Components only this app uses, listed before the ones every ink app has. */
    protected open fun InkPagedItems.addOwnComponents() = Unit

    private lateinit var tabs: List<Tab>
    private lateinit var tab: Tab

    override fun onCreate(savedInstanceState: Bundle?) {
        tabs = tabs()
        val saved = savedInstanceState?.getString(STATE_TAB)
        tab = tabs.find { it.kind.name == saved } ?: tabs.first()
        super.onCreate(savedInstanceState)
    }

    override fun headerTitle(): String = getString(R.string.settings)

    override fun InkPagedItems.build() = tab.build(this)

    override val backInPageRow = true

    override fun bottomBar(): View = InkTabBar(this, tabs, inkPrefs().getBoolean(InkTabBar.PREF_LABELS, InkTabBar.LABELS_BY_DEFAULT), onSelect = { chosen ->
        if (chosen != tab) {
            tab = chosen
            rebuildFromTop()
        }
    }, floating = true).apply { select(tab) }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TAB, tab.kind.name)
    }

    protected fun InkPagedItems.license(label: String, asset: String) = InkAbout.license(this, this@InkSettingsActivity, label, asset)

    protected fun InkPagedItems.link(label: String, url: String) = InkAbout.link(this, this@InkSettingsActivity, label, url)

    private fun tabs() = listOfNotNull(
        appTab?.let { Tab(Kind.APP, it.title, it.icon, it.build) },
        Tab(Kind.GENERAL, R.string.settings_general, R.drawable.ic_tab_general) { addGeneral() },
        Tab(Kind.A9, R.string.settings_tab_a9, R.drawable.ic_tab_a9) { InkSettings.addA9(this@InkSettingsActivity, this, a9Rows()) }
            .takeIf { A9Panel.isInstalled(this) },
        Tab(Kind.ABOUT, R.string.about, R.drawable.ic_tab_about) { InkAbout.addTo(this, this@InkSettingsActivity, aboutNotes()) { addOwnComponents() } },
    )

    private fun InkPagedItems.addGeneral() {
        val activity = this@InkSettingsActivity
        section(getString(R.string.settings_display))
        listOf(InkSettings::textSize, InkSettings::weight, InkSettings::lists, InkSettings::cornerRadius, InkSettings::colors, InkSettings::tabLabels,
            InkSettings::tabChosenName, InkSettings::pageNumberIcon)
            .forEach { item { it(activity) } }
        InkSettings.addHaptics(activity, this, hapticChannels())
    }

    private companion object {
        const val STATE_TAB = "settings_tab"
    }
}
