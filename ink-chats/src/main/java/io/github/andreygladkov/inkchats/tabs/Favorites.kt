package io.github.andreygladkov.inkchats.tabs

import android.content.Context
import androidx.core.content.edit
import io.github.andreygladkov.ink.inkPrefs

object Favorites {
    private const val PREF = "favorite_chats"

    fun get(context: Context): Set<Long> = context.inkPrefs().getStringSet(PREF, null).orEmpty().mapNotNull(String::toLongOrNull).toSet()

    fun set(context: Context, ids: Set<Long>) = context.inkPrefs().edit { putStringSet(PREF, ids.map(Long::toString).toSet()) }
}
