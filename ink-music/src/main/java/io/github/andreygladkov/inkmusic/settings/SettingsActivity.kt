package io.github.andreygladkov.inkmusic.settings

import android.content.Context
import android.content.Intent
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.ink.R as InkR

class SettingsActivity : InkPagedActivity() {
    private val folder by lazy { MusicFolder(this) }
    private var noPicker = false

    override fun headerTitle(): String = getString(InkR.string.settings)

    override fun outsideState(): Any? = folder.tree?.uri

    override fun InkPagedItems.build() {
        val activity = this@SettingsActivity
        addFolder()
        section(getString(InkR.string.settings_display))
        listOf(InkSettings::textSize, InkSettings::weight, InkSettings::lists, InkSettings::cornerRadius, InkSettings::colors, InkSettings::tabLabels)
            .forEach { item { it(activity) } }
        InkSettings.addHaptics(activity, this, listOf(HapticChannel.BUTTONS to getString(InkR.string.settings_haptic_buttons)))
        InkSettings.addA9(activity, this)
        InkSettings.addAbout(activity, this, AboutActivity::class.java)
    }

    private fun InkPagedItems.addFolder() {
        val activity = this@SettingsActivity
        val tree = folder.tree
        section(getString(R.string.settings_folder))
        val name = tree?.takeIf { it.isGranted }?.name
        val place = when {
            tree == null -> getString(R.string.folder_needed)
            name == null -> getString(R.string.folder_unavailable)
            else -> getString(R.string.folder_name, name)
        }
        item { InkSettings.hint(activity, place) }
        item { InkSettings.hint(activity, getString(R.string.folder_hint)) }
        if (noPicker) item { InkSettings.hint(activity, getString(R.string.no_picker)) }
        item {
            InkSettings.rowButton(activity, getString(if (tree == null) R.string.choose_folder else R.string.choose_other_folder)) {
                noPicker = !FolderPicker.open(activity)
                if (noPicker) rebuild()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (FolderPicker.choseFolder(this, requestCode, resultCode, data)) rebuild()
    }

    companion object {
        fun intent(context: Context) = Intent(context, SettingsActivity::class.java)
    }
}
