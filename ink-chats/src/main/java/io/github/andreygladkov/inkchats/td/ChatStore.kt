package io.github.andreygladkov.inkchats.td

import org.drinkless.tdlib.TdApi

/** What TDLib has told about chats and people so far; it sends every one of them before first naming its id. */
class ChatStore {
    private val chats = HashMap<Long, TdApi.Chat>()
    private val users = HashMap<Long, TdApi.User>()
    private val supergroups = HashMap<Long, TdApi.Supergroup>()
    private val files = HashMap<Int, TdApi.File>()
    private val scopes = HashMap<Int, TdApi.ScopeNotificationSettings>()
    private val basicGroups = HashMap<Long, TdApi.BasicGroup>()

    var myId = 0L
        private set
    var folders: List<TdApi.ChatFolderInfo> = emptyList()
        private set

    fun file(id: Int): TdApi.File? = files[id]

    fun keep(file: TdApi.File) {
        files[file.id] = file
    }

    fun chat(id: Long): TdApi.Chat? = chats[id]

    fun me(): TdApi.User? = users[myId]

    /** Null when [chat] is not with a bot. */
    fun botId(chat: TdApi.Chat): Long? = (chat.type as? TdApi.ChatTypePrivate)?.userId?.takeIf { isBot(chat) }

    fun userName(id: Long): String = users[id]?.let { "${it.firstName} ${it.lastName}".trim() }.orEmpty()

    fun username(id: Long): String = users[id]?.usernames?.activeUsernames?.firstOrNull().orEmpty()

    fun senderName(sender: TdApi.MessageSender): String = when (sender) {
        is TdApi.MessageSenderUser -> userName(sender.userId)
        is TdApi.MessageSenderChat -> chats[sender.chatId]?.title.orEmpty()
        else -> ""
    }

    fun mainList(): List<TdApi.Chat> = list(TdApi.ChatListMain())

    fun list(list: TdApi.ChatList): List<TdApi.Chat> = chats.values
        .mapNotNull { chat -> chat.positions.find { isSameList(it.list, list) && it.order != 0L }?.let { chat to it.order } }
        .sortedWith(compareByDescending<Pair<TdApi.Chat, Long>> { it.second }.thenByDescending { it.first.id })
        .map { it.first }

    fun isGroup(chat: TdApi.Chat): Boolean = when (val type = chat.type) {
        is TdApi.ChatTypeBasicGroup -> true
        is TdApi.ChatTypeSupergroup -> !type.isChannel
        else -> false
    }

    fun isChannel(chat: TdApi.Chat): Boolean = (chat.type as? TdApi.ChatTypeSupergroup)?.isChannel == true

    fun isBot(chat: TdApi.Chat): Boolean = users[(chat.type as? TdApi.ChatTypePrivate)?.userId]?.type is TdApi.UserTypeBot

    /** The user's chat with themselves, titled by TDLib with their own name. */
    fun isSaved(chat: TdApi.Chat): Boolean = myId != 0L && (chat.type as? TdApi.ChatTypePrivate)?.userId == myId

    /** A chat without a setting of its own follows the one for all chats of its kind. */
    fun isMuted(chat: TdApi.Chat): Boolean {
        val settings = chat.notificationSettings
        if (!settings.useDefaultMuteFor) return settings.muteFor > 0
        val scope = when {
            isChannel(chat) -> TdApi.NotificationSettingsScopeChannelChats.CONSTRUCTOR
            isGroup(chat) -> TdApi.NotificationSettingsScopeGroupChats.CONSTRUCTOR
            else -> TdApi.NotificationSettingsScopePrivateChats.CONSTRUCTOR
        }
        return (scopes[scope]?.muteFor ?: 0) > 0
    }

    fun canWrite(chat: TdApi.Chat): Boolean = canSend(chat) { it.canSendBasicMessages }

    fun canSendVoice(chat: TdApi.Chat): Boolean = canSend(chat) { it.canSendVoiceNotes }

    private fun canSend(chat: TdApi.Chat, allows: (TdApi.ChatPermissions) -> Boolean): Boolean = when (val type = chat.type) {
        is TdApi.ChatTypePrivate -> users[type.userId]?.type !is TdApi.UserTypeDeleted
        is TdApi.ChatTypeBasicGroup -> canSendInGroup(basicGroups[type.basicGroupId]?.status, chat, allows)
        is TdApi.ChatTypeSupergroup -> {
            val status = supergroups[type.supergroupId]?.status
            if (type.isChannel) canPostInChannel(status) else canSendInGroup(status, chat, allows)
        }
        else -> false
    }

    /** A public group or channel found by search, which the user is not in. */
    fun canJoin(chat: TdApi.Chat): Boolean = supergroups[(chat.type as? TdApi.ChatTypeSupergroup)?.supergroupId]?.status is TdApi.ChatMemberStatusLeft

    private fun canPostInChannel(status: TdApi.ChatMemberStatus?) =
        status is TdApi.ChatMemberStatusCreator || status is TdApi.ChatMemberStatusAdministrator && status.rights.canPostMessages

    private fun canSendInGroup(status: TdApi.ChatMemberStatus?, chat: TdApi.Chat, allows: (TdApi.ChatPermissions) -> Boolean) = when (status) {
        is TdApi.ChatMemberStatusCreator, is TdApi.ChatMemberStatusAdministrator -> true
        is TdApi.ChatMemberStatusMember -> allows(chat.permissions)
        is TdApi.ChatMemberStatusRestricted -> status.isMember && allows(status.permissions) && allows(chat.permissions)
        else -> false
    }

    fun apply(update: TdApi.Object) {
        when (update) {
            is TdApi.UpdateNewChat -> chats[update.chat.id] = update.chat
            is TdApi.UpdateFile -> keep(update.file)
            is TdApi.UpdateUser -> users[update.user.id] = update.user
            is TdApi.UpdateChatFolders -> folders = update.chatFolders.toList()
            is TdApi.UpdateOption -> if (update.name == "my_id") myId = (update.value as? TdApi.OptionValueInteger)?.value ?: 0
            is TdApi.UpdateSupergroup -> supergroups[update.supergroup.id] = update.supergroup
            is TdApi.UpdateBasicGroup -> basicGroups[update.basicGroup.id] = update.basicGroup
            is TdApi.UpdateChatTitle -> chats[update.chatId]?.title = update.title
            is TdApi.UpdateChatPermissions -> chats[update.chatId]?.permissions = update.permissions
            is TdApi.UpdateChatNotificationSettings -> chats[update.chatId]?.notificationSettings = update.notificationSettings
            is TdApi.UpdateScopeNotificationSettings -> scopes[update.scope.constructor] = update.notificationSettings
            is TdApi.UpdateChatIsMarkedAsUnread -> chats[update.chatId]?.isMarkedAsUnread = update.isMarkedAsUnread
            is TdApi.UpdateChatLastMessage -> chats[update.chatId]?.apply {
                lastMessage = update.lastMessage
                positions = update.positions
            }
            is TdApi.UpdateChatDraftMessage -> chats[update.chatId]?.apply {
                draftMessage = update.draftMessage
                positions = update.positions
            }
            is TdApi.UpdateChatPosition -> chats[update.chatId]?.apply {
                positions = (positions.filterNot { isSameList(it.list, update.position.list) } + update.position).toTypedArray()
            }
            is TdApi.UpdateChatReplyMarkup -> chats[update.chatId]?.replyMarkupMessageId = update.replyMarkupMessage?.id ?: 0
            is TdApi.UpdateChatReadInbox -> chats[update.chatId]?.apply {
                lastReadInboxMessageId = update.lastReadInboxMessageId
                unreadCount = update.unreadCount
            }
            is TdApi.UpdateChatReadOutbox -> chats[update.chatId]?.lastReadOutboxMessageId = update.lastReadOutboxMessageId
        }
    }

    private fun isSameList(one: TdApi.ChatList, other: TdApi.ChatList) =
        one.constructor == other.constructor && (one as? TdApi.ChatListFolder)?.chatFolderId == (other as? TdApi.ChatListFolder)?.chatFolderId
}
