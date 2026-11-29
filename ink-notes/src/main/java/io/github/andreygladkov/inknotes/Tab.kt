package io.github.andreygladkov.inknotes

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.andreygladkov.ink.ui.InkTab

enum class Tab(@StringRes override val title: Int, @DrawableRes override val icon: Int) : InkTab {
    FOLDERS(R.string.tab_folders, R.drawable.ic_tab_folders),
    RECENT(R.string.tab_recent, R.drawable.ic_tab_recent),
}
