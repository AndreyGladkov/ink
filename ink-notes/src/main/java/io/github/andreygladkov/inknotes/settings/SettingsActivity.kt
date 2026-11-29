package io.github.andreygladkov.inknotes.settings

import android.content.Context
import android.content.Intent
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.inknotes.R
import io.github.andreygladkov.inknotes.vault.Vault
import io.github.andreygladkov.ink.R as InkR

class SettingsActivity : InkPagedActivity() {
    private val vault by lazy { Vault(this) }
    private var noPicker = false

    override fun headerTitle(): String = getString(InkR.string.settings)

    override fun outsideState(): Any? = vault.tree?.uri

    override fun InkPagedItems.build() {
        val activity = this@SettingsActivity
        addVault()
        section(getString(InkR.string.settings_display))
        listOf(InkSettings::textSize, InkSettings::weight, InkSettings::lists, InkSettings::cornerRadius, InkSettings::colors, InkSettings::tabLabels)
            .forEach { item { it(activity) } }
        InkSettings.addHaptics(activity, this, listOf(HapticChannel.BUTTONS to getString(InkR.string.settings_haptic_buttons)))
        InkSettings.addA9(activity, this)
        InkSettings.addAbout(activity, this, AboutActivity::class.java)
    }

    private fun InkPagedItems.addVault() {
        val activity = this@SettingsActivity
        val tree = vault.tree
        section(getString(R.string.settings_vault))
        val name = tree?.takeIf { it.isGranted }?.name
        val place = when {
            tree == null -> getString(R.string.vault_needed)
            name == null -> getString(R.string.vault_unavailable)
            else -> getString(R.string.vault_folder, name)
        }
        item { InkSettings.hint(activity, place) }
        item { InkSettings.hint(activity, getString(R.string.vault_hint)) }
        if (noPicker) item { InkSettings.hint(activity, getString(R.string.no_picker)) }
        item {
            InkSettings.rowButton(activity, getString(if (tree == null) R.string.choose_vault else R.string.choose_other_vault)) {
                noPicker = !VaultPicker.open(activity)
                if (noPicker) rebuild()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (VaultPicker.choseVault(this, requestCode, resultCode, data)) rebuild()
    }

    companion object {
        fun intent(context: Context) = Intent(context, SettingsActivity::class.java)
    }
}
