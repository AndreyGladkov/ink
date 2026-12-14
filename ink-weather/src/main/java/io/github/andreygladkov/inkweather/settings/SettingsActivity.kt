package io.github.andreygladkov.inkweather.settings

import android.content.Context
import android.content.Intent
import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettingsActivity
import io.github.andreygladkov.inkweather.R
import io.github.andreygladkov.inkweather.forecast.Source
import io.github.andreygladkov.inkweather.forecast.Weather
import io.github.andreygladkov.inkweather.widget.RefreshJob

class SettingsActivity : InkSettingsActivity() {
    override val appTab = AppTab(R.string.settings_tab_weather, R.drawable.ic_sky_partly) {
        section(getString(R.string.settings_forecast))
        item { InkChoiceRow(this@SettingsActivity, getString(R.string.settings_source), Source.entries.map { it to it.title }, Source.of(this@SettingsActivity), onChoose = ::choose) }
    }

    override fun aboutNotes() = listOf(getString(R.string.about_license), getString(R.string.about_privacy))

    override fun InkPagedItems.addOwnComponents() {
        link(getString(R.string.about_met_no), "https://api.met.no/doc/License")
        link(getString(R.string.about_open_meteo), "https://open-meteo.com/en/license")
    }

    /** Widgets show the new source's forecast at once instead of waiting up to an hour for the refresh job. */
    private fun choose(source: Source) {
        if (source == Source.of(this)) return
        Source.choose(this, source)
        val context = applicationContext
        Weather.fetches.execute { RefreshJob.refreshWidgets(context) }
    }

    companion object {
        fun intent(context: Context) = Intent(context, SettingsActivity::class.java)
    }
}
