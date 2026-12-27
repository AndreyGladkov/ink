package io.github.andreygladkov.inkchats.tabs

import androidx.annotation.DrawableRes
import io.github.andreygladkov.inkchats.R

/** Pictures for the icons Telegram lets a folder have, by the names TDLib gives them in ChatFolderIcon. */
object FolderIcons {
    /** Every folder has this icon until another is chosen, so it tells nothing and letters of the name stand for the tab. */
    const val NONE = "Custom"

    val all: Map<String, Int> = linkedMapOf(
        "All" to R.drawable.ic_tab_all,
        "Unread" to R.drawable.ic_folder_unread,
        "Unmuted" to R.drawable.ic_folder_unmuted,
        "Bots" to R.drawable.ic_folder_bots,
        "Channels" to R.drawable.ic_tab_channels,
        "Groups" to R.drawable.ic_tab_groups,
        "Private" to R.drawable.ic_tab_contacts,
        "Setup" to R.drawable.ic_folder_setup,
        "Cat" to R.drawable.ic_folder_cat,
        "Crown" to R.drawable.ic_folder_crown,
        "Favorite" to R.drawable.ic_tab_favorites,
        "Flower" to R.drawable.ic_folder_flower,
        "Game" to R.drawable.ic_folder_game,
        "Home" to R.drawable.ic_folder_home,
        "Love" to R.drawable.ic_folder_love,
        "Mask" to R.drawable.ic_folder_mask,
        "Party" to R.drawable.ic_folder_party,
        "Sport" to R.drawable.ic_folder_sport,
        "Study" to R.drawable.ic_folder_study,
        "Trade" to R.drawable.ic_folder_trade,
        "Travel" to R.drawable.ic_folder_travel,
        "Work" to R.drawable.ic_folder_work,
        "Airplane" to R.drawable.ic_folder_airplane,
        "Book" to R.drawable.ic_folder_book,
        "Light" to R.drawable.ic_folder_light,
        "Like" to R.drawable.ic_folder_like,
        "Money" to R.drawable.ic_folder_money,
        "Note" to R.drawable.ic_folder_note,
        "Palette" to R.drawable.ic_folder_palette,
    )

    /** 0 for a tab without an icon. */
    @DrawableRes
    fun of(name: String?): Int = all[name] ?: 0
}
