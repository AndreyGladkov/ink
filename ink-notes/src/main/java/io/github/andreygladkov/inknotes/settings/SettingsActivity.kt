package io.github.andreygladkov.inknotes.settings

import android.content.Context
import android.content.Intent
import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkSettingsActivity
import io.github.andreygladkov.inknotes.R
import io.github.andreygladkov.inknotes.note.render.ReadingStyle
import io.github.andreygladkov.inknotes.vault.Vault
import kotlin.math.roundToInt

class SettingsActivity : InkSettingsActivity() {
    private val vault by lazy { Vault(this) }
    private var noPicker = false

    override val appTab = AppTab(R.string.settings_tab_notes, R.drawable.ic_tab_notes) {
        addVault()
        addReading()
    }

    override fun outsideState(): Any? = vault.tree?.uri

    override fun aboutNotes() = listOf(getString(R.string.about_license), getString(R.string.about_privacy))

    override fun InkPagedItems.addOwnComponents() {
        license(getString(R.string.about_commonmark), COMMONMARK)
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

    private fun InkPagedItems.addReading() {
        val activity = this@SettingsActivity
        val reading = ReadingStyle.of(activity)
        section(getString(R.string.settings_reading))
        item {
            InkChoiceRow(activity, getString(R.string.note_text_size), ReadingStyle.TEXT_SIZES_SP.map { it to it.roundToInt().toString() }, reading.textSizeSp) {
                ReadingStyle.setTextSize(activity, it)
                rebuild()
            }
        }
        item {
            InkChoiceRow(activity, getString(R.string.line_spacing), listOf(false to getString(R.string.spacing_normal), true to getString(R.string.spacing_loose)), reading.isLoose) {
                ReadingStyle.setLoose(activity, it)
                rebuild()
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
        private const val COMMONMARK = "BSD-2-Clause-commonmark.txt"

        fun intent(context: Context) = Intent(context, SettingsActivity::class.java)
    }
}
