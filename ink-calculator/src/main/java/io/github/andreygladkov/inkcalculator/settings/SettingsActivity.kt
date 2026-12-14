package io.github.andreygladkov.inkcalculator.settings

import android.content.Context
import android.content.Intent
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.ui.InkSettingsActivity
import io.github.andreygladkov.inkcalculator.R
import io.github.andreygladkov.ink.R as InkR

class SettingsActivity : InkSettingsActivity() {
    override fun hapticChannels() = listOf(
        HapticChannel.KEYS to getString(R.string.settings_haptic_keys),
        HapticChannel.BUTTONS to getString(InkR.string.settings_haptic_buttons),
    )

    override fun aboutNotes() = listOf(getString(R.string.about_license), getString(R.string.about_privacy))

    companion object {
        fun intent(context: Context) = Intent(context, SettingsActivity::class.java)
    }
}
