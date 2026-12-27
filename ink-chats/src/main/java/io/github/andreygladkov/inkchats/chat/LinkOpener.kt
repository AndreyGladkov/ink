package io.github.andreygladkov.inkchats.chat

import io.github.andreygladkov.inkchats.td.Session
import org.drinkless.tdlib.TdApi

/** Opens in this app the links to Telegram it has a screen for, which Android would give to another Telegram app or a browser. */
class LinkOpener(private val session: Session, private val screen: Screen) {
    interface Screen {
        fun openChat(chatId: Long, messageId: Long)
        fun openProxy(url: String)
        fun openLink(url: String)
        fun askToOpen(url: String)
        val isGone: Boolean
    }

    /** With [isDisguised] the user has not seen where the link leads, so one out of Telegram is shown first. */
    fun open(url: String, isDisguised: Boolean) = send(TdApi.GetInternalLinkType(url)) { type ->
        when (type) {
            is TdApi.InternalLinkTypeProxy -> screen.openProxy(url)
            is TdApi.InternalLinkTypePublicChat -> send(TdApi.SearchPublicChat(type.chatUsername)) { chat ->
                if (chat is TdApi.Chat) screen.openChat(chat.id, 0) else screen.openLink(url)
            }
            is TdApi.InternalLinkTypeMessage -> send(TdApi.GetMessageLinkInfo(type.url)) { info ->
                if (info is TdApi.MessageLinkInfo && info.chatId != 0L) screen.openChat(info.chatId, info.message?.id ?: 0) else screen.openLink(url)
            }
            is TdApi.InternalLinkType -> screen.openLink(url)
            else -> if (isDisguised) screen.askToOpen(url) else screen.openLink(url)
        }
    }

    private fun send(query: TdApi.Function<*>, onResult: (TdApi.Object) -> Unit) = session.send(query) { if (!screen.isGone) onResult(it) }
}
