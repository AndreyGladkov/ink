package io.github.andreygladkov.inkmusic

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.ui.InkTab

enum class Tab(@StringRes override val title: Int, @DrawableRes override val icon: Int) : InkTab {
    FOLDERS(R.string.tab_folders, R.drawable.ic_tab_folders),
    ARTISTS(R.string.tab_artists, R.drawable.ic_tab_artists),
    ALBUMS(R.string.tab_albums, R.drawable.ic_tab_albums),
    BOOKS(R.string.tab_books, R.drawable.ic_tab_books),
}
