package io.github.andreygladkov.inkchats.tabs

import android.content.Context
import androidx.core.content.edit
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.inkchats.td.ChatStore

/** Which tabs are shown and in what order, kept on this phone alone. */
object TabOrder {
    private const val PREF_ORDER = "tab_order"
    private const val PREF_HIDDEN = "hidden_tabs"
    private const val SEPARATOR = ","

    fun shown(context: Context, store: ChatStore): List<ChatTab> = all(context, store).filterNot { isHidden(context, it) }

    fun all(context: Context, store: ChatStore): List<ChatTab> {
        val tabs = ChatTab.all(store).associateBy { it.key }
        return order(saved(context), tabs.keys.toList()).mapNotNull(tabs::get)
    }

    /** One tab has to stay for the app to open on, and only this one is never empty. */
    fun canHide(tab: ChatTab) = tab != ChatTab.Kind.ALL

    fun isHidden(context: Context, tab: ChatTab) = canHide(tab) && tab.key in hidden(context)

    fun setHidden(context: Context, tab: ChatTab, isHidden: Boolean) =
        context.inkPrefs().edit { putStringSet(PREF_HIDDEN, if (isHidden) hidden(context) + tab.key else hidden(context) - tab.key) }

    fun moveUp(context: Context, store: ChatStore, tab: ChatTab) {
        val present = all(context, store).map { it.key }
        val above = present.getOrNull(present.indexOf(tab.key) - 1) ?: return
        val moved = order(saved(context), present).map {
            when (it) {
                tab.key -> above
                above -> tab.key
                else -> it
            }
        }
        context.inkPrefs().edit { putString(PREF_ORDER, moved.joinToString(SEPARATOR)) }
    }

    fun clear(context: Context) = context.inkPrefs().edit {
        remove(PREF_ORDER)
        remove(PREF_HIDDEN)
    }

    /** A tab not yet in [saved] follows the one it follows in [present]; a saved one that is missing, such as a folder TDLib has yet to tell of, keeps its place. */
    private fun order(saved: List<String>, present: List<String>): List<String> {
        val keys = saved.toMutableList()
        present.forEachIndexed { index, key ->
            if (key !in keys) keys.add(if (index == 0) 0 else keys.indexOf(present[index - 1]) + 1, key)
        }
        return keys
    }

    private fun saved(context: Context) = context.inkPrefs().getString(PREF_ORDER, null)?.split(SEPARATOR).orEmpty()

    private fun hidden(context: Context): Set<String> = context.inkPrefs().getStringSet(PREF_HIDDEN, null).orEmpty()
}
