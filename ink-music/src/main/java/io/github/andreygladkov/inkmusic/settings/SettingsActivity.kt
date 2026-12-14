package io.github.andreygladkov.inkmusic.settings

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.ui.InkAbout
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.ink.ui.InkSettingsActivity
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.inkmusic.library.MusicFolder

class SettingsActivity : InkSettingsActivity() {
    private var noPicker = false

    override val appTab = AppTab(R.string.settings_tab_music, R.drawable.ic_tab_music) {
        addFolder(MusicFolder.Kind.MUSIC, R.string.settings_folder, R.string.folder_needed, R.string.folder_unavailable, R.string.folder_hint)
        addFolder(MusicFolder.Kind.BOOKS, R.string.settings_books, R.string.books_needed, R.string.books_unavailable, R.string.books_hint)
        if (noPicker) item { InkSettings.hint(this@SettingsActivity, getString(R.string.no_picker)) }
    }

    override fun outsideState(): Any = MusicFolder.Kind.entries.map { MusicFolder(this, it).tree?.uri }

    override fun aboutNotes() = listOf(getString(R.string.about_license), getString(R.string.about_privacy))

    override fun InkPagedItems.addOwnComponents() {
        license(getString(R.string.about_media3), InkAbout.APACHE)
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
