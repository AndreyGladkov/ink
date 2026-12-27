package io.github.andreygladkov.inkchats.tabs

import org.drinkless.tdlib.TdApi

object FolderEdit {
    private const val NO_COLOR = -1

    fun create(name: String, chats: Set<Long>, icon: String? = null) = TdApi.ChatFolder().apply {
        this.name = named(name)
        this.icon = icon?.let(TdApi::ChatFolderIcon)
        colorId = NO_COLOR
        pinnedChatIds = longArrayOf()
        includedChatIds = chats.toLongArray()
        excludedChatIds = longArrayOf()
    }

    /**
     * A copy of [folder] with [changes], a chat to whether it is to be in; the server may refuse it. A folder made in another app may take in chats
     * by a rule, such as all groups; a chat taken out of such a folder has to be excluded by name. Without [icon] it keeps its own.
     */
    fun apply(folder: TdApi.ChatFolder, name: String, changes: Map<Long, Boolean>, icon: String? = null): TdApi.ChatFolder {
        val added = changes.filterValues { it }.keys
        val removed = changes.filterValues { !it }.keys
        return TdApi.ChatFolder(
            if (name == folder.name.text.text) folder.name else named(name), icon?.let(TdApi::ChatFolderIcon) ?: folder.icon, folder.colorId, folder.isShareable,
            (folder.pinnedChatIds.toList() - removed).toLongArray(),
            (folder.includedChatIds.toList() - removed + (added - folder.pinnedChatIds.toSet())).distinct().toLongArray(),
            (folder.excludedChatIds.toList() - added + if (hasRule(folder)) removed else emptySet()).distinct().toLongArray(),
            folder.excludeMuted, folder.excludeRead, folder.excludeArchived,
            folder.includeContacts, folder.includeNonContacts, folder.includeBots, folder.includeGroups, folder.includeChannels,
        )
    }

    /** True when the folder takes in chats by itself, whether or not there are any now. */
    fun hasRule(folder: TdApi.ChatFolder) =
        folder.includeContacts || folder.includeNonContacts || folder.includeBots || folder.includeGroups || folder.includeChannels

    private fun named(name: String) = TdApi.ChatFolderName(TdApi.FormattedText(name, emptyArray()), false)
}
