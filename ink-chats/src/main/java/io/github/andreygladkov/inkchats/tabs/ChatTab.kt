package io.github.andreygladkov.inkchats.tabs

import android.content.Context
import io.github.andreygladkov.ink.ui.InkTab
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.td.ChatStore
import org.drinkless.tdlib.TdApi

sealed interface ChatTab : InkTab {
    /** The list TDLib pages through to fill the tab. */
    val source: TdApi.ChatList get() = TdApi.ChatListMain()

    /** Names the tab in saved state. */
    val key: String

    fun chats(store: ChatStore, favorites: Set<Long>): List<TdApi.Chat>

    enum class Kind(override val title: Int, override val icon: Int) : ChatTab {
        ALL(R.string.tab_all, R.drawable.ic_tab_all),
        FAVORITES(R.string.tab_favorites, R.drawable.ic_tab_favorites),
        PRIVATE(R.string.tab_private, R.drawable.ic_tab_contacts),
        GROUPS(R.string.tab_groups, R.drawable.ic_tab_groups),
        CHANNELS(R.string.tab_channels, R.drawable.ic_tab_channels);

        override val key get() = name

        override fun chats(store: ChatStore, favorites: Set<Long>) = store.mainList().filter { chat ->
            when (this) {
                ALL -> true
                FAVORITES -> chat.id in favorites || store.isSaved(chat)
                PRIVATE -> chat.type is TdApi.ChatTypePrivate && !store.isBot(chat) && !store.isSaved(chat)
                GROUPS -> store.isGroup(chat)
                CHANNELS -> store.isChannel(chat)
            }
        }
    }

    /** A Telegram folder: the user's own tab, the same on all their devices. */
    data class Folder(val id: Int, val name: String, override val icon: Int = 0) : ChatTab {
        override val title get() = R.string.tab_own
        override val key get() = "folder$id"
        override val source: TdApi.ChatList get() = TdApi.ChatListFolder(id)

        override fun label(context: Context) = name

        override fun shortLabel(context: Context): String {
            if (icon != 0) return ""
            val end = name.offsetByCodePoints(0, minOf(SHORT_LENGTH, name.codePointCount(0, name.length)))
            return name.substring(0, end).trim()
        }

        override fun chats(store: ChatStore, favorites: Set<Long>) = store.list(source)
    }

    companion object {
        private const val SHORT_LENGTH = 3

        fun all(store: ChatStore): List<ChatTab> =
            listOf(Kind.ALL, Kind.FAVORITES, Kind.PRIVATE) + store.folders.map { Folder(it.id, it.name.text.text, FolderIcons.of(it.icon?.name)) } + listOf(Kind.GROUPS, Kind.CHANNELS)
    }
}
