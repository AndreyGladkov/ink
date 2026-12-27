package io.github.andreygladkov.inkchats.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.ui.InkAbout
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkSettingsActivity
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.proxy.ProxiesActivity
import io.github.andreygladkov.inkchats.service.ConnectionService
import io.github.andreygladkov.inkchats.session
import org.drinkless.tdlib.TdApi

class SettingsActivity : InkSettingsActivity() {
    private val runsInDoze get() = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    private val showsConnection get() = ConnectionService.isWanted(this) && ConnectionService.isNotificationShown(this)

    override val appTab = AppTab(R.string.settings_tab_chats, R.drawable.ic_tab_chats) {
        section(getString(R.string.settings_connection))
        item { InkSettings.rowButton(this@SettingsActivity, getString(R.string.proxies)) { startActivity(Intent(this@SettingsActivity, ProxiesActivity::class.java)) } }
        item { backgroundRow() }
        item { InkSettings.hint(this@SettingsActivity, getString(R.string.settings_background_hint)) }
        if (showsConnection) {
            item { InkSettings.rowButton(this@SettingsActivity, getString(R.string.settings_hide_connection, getString(R.string.service_running))) { startActivity(ConnectionService.notificationSettings(this@SettingsActivity)) } }
            item { InkSettings.hint(this@SettingsActivity, getString(R.string.settings_hide_connection_hint, getString(R.string.channel_connection))) }
        }
        if (!runsInDoze) item { InkSettings.rowButton(this@SettingsActivity, getString(R.string.settings_allow_doze), ::askToRunInDoze) }
        if (session.isReady) {
            section(getString(R.string.settings_account))
            item { logOutRow() }
        }
    }

    override fun outsideState(): Any = listOf(runsInDoze, showsConnection, session.isReady)

    override fun aboutNotes() = listOf(getString(R.string.about_api), getString(R.string.about_license))

    override fun InkPagedItems.addOwnComponents() {
        link(getString(R.string.about_tdlib), "https://github.com/tdlib/td")
        license(getString(R.string.about_tdlib_license), "BSL-1.0.txt")
        license(getString(R.string.about_openssl), InkAbout.APACHE)
    }

    private fun backgroundRow(): View = InkSettings.onOff(this, R.string.settings_background, inkPrefs().getBoolean(ConnectionService.PREF_BACKGROUND, true)) { isOn ->
        inkPrefs().edit { putBoolean(ConnectionService.PREF_BACKGROUND, isOn) }
        if (isOn) ConnectionService.startIfWanted(this) else ConnectionService.stop(this)
        window.decorView.post(::rebuildIfChanged)
    }

    // Google Play limits this dialog; the app is not published there, and Doze would cut its only way to get messages.
    @SuppressLint("BatteryLife")
    private fun askToRunInDoze() = startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$packageName".toUri()))

    private fun logOutRow(): View {
        var isArmed = false
        val row = InkSettings.rowButton(this, getString(R.string.settings_log_out)) { }
        row.setOnClickListener {
            if (isArmed) {
                session.send(TdApi.LogOut())
                finish()
            }
            isArmed = true
            row.setText(R.string.settings_log_out_confirm)
        }
        return row
    }
}
