package io.github.andreygladkov.inkmusic.settings

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.library.MusicFolder
import io.github.andreygladkov.ink.R as InkR

class SettingsActivity : InkPagedActivity() {
    private var noPicker = false

    override fun headerTitle(): String = getString(InkR.string.settings)

    override fun outsideState(): Any = MusicFolder.Kind.entries.map { MusicFolder(this, it).tree?.uri }

    override fun InkPagedItems.build() {
        val activity = this@SettingsActivity
        addFolder(MusicFolder.Kind.MUSIC, R.string.settings_folder, R.string.folder_needed, R.string.folder_unavailable, R.string.folder_hint)
        addFolder(MusicFolder.Kind.BOOKS, R.string.settings_books, R.string.books_needed, R.string.books_unavailable, R.string.books_hint)
        if (noPicker) item { InkSettings.hint(activity, getString(R.string.no_picker)) }
        section(getString(InkR.string.settings_display))
        listOf(InkSettings::textSize, InkSettings::weight, InkSettings::lists, InkSettings::cornerRadius, InkSettings::colors, InkSettings::tabLabels)
            .forEach { item { it(activity) } }
        InkSettings.addHaptics(activity, this, listOf(HapticChannel.BUTTONS to getString(InkR.string.settings_haptic_buttons)))
        InkSettings.addA9(activity, this)
        InkSettings.addAbout(activity, this, AboutActivity::class.java)
    }

    private fun InkPagedItems.addFolder(kind: MusicFolder.Kind, @StringRes title: Int, @StringRes needed: Int, @StringRes unavailable: Int, @StringRes hint: Int) {
        val activity = this@SettingsActivity
        val tree = MusicFolder(activity, kind).tree
        section(getString(title))
        val name = tree?.takeIf { it.isGranted }?.name
        val place = when {
            tree == null -> getString(needed)
            name == null -> getString(unavailable)
            else -> getString(R.string.folder_name, name)
        }
        item { InkSettings.hint(activity, place) }
        item { InkSettings.hint(activity, getString(hint)) }
        item {
            InkSettings.rowButton(activity, getString(if (tree == null) R.string.choose_folder else R.string.choose_other_folder)) {
                noPicker = !FolderPicker.open(activity, kind)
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
