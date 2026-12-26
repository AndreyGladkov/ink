package io.github.andreygladkov.inkchats.chat

import io.github.andreygladkov.inkchats.MessageLabels
import io.github.andreygladkov.inkchats.R
import io.github.andreygladkov.inkchats.media.FileState
import io.github.andreygladkov.inkchats.media.Media
import io.github.andreygladkov.inkchats.td.Session
import org.drinkless.tdlib.TdApi

/**
 * The sponsored message of a channel, which Telegram's terms (https://core.telegram.org/api/terms, 3.3) oblige every
 * client to show below the posts, and to report when it is read and opened.
 */
class ChannelAd(private val session: Session, private val chatId: Long, private val labels: MessageLabels, private val screen: Screen) : AdActions {
    interface Screen {
        fun onAdChanged()
        fun say(text: Int)
        fun say(text: String)
        fun openChat(chatId: Long, messageId: Long)
        fun openLink(url: String)
        fun askToOpen(url: String)
        fun enlarge(remoteFileId: String, width: Int, height: Int)
        val isGone: Boolean
    }

    private var message: TdApi.SponsoredMessage? = null
    private var question: AdQuestion? = null
    private var isPictureMissing = false
    private var read = 0L
    private var closed = 0L

    /** Null as well while its picture is on the way: the advertisement must not appear in parts. */
    val shown: Ad?
        get() {
            val message = message ?: return null
            val picture = Media.still(message.content, session.chats::file).takeIf { !isPictureMissing }
            if (picture != null && picture.preview.state != FileState.READY) return null
            val body = if (message.content is TdApi.MessageText) labels.body(message.content) else labels.caption(message.content)
            val about = listOf(message.sponsor.info, message.additionalInfo).filter(String::isNotEmpty).joinToString("\n\n")
            return Ad(message.messageId, message.title, body, picture, message.buttonText, message.sponsor.url, message.isRecommended, message.canBeReported, about, question)
        }

    /** TDLib keeps the answer for a while itself, so asking at every opening is what it expects. */
    fun load() = send(TdApi.GetChatSponsoredMessages(chatId)) { result ->
        if (result !is TdApi.SponsoredMessages) return@send
        val first = result.messages.firstOrNull()?.takeIf { it.messageId != closed }
        if (first?.messageId == message?.messageId) return@send
        message = first
        question = null
        isPictureMissing = false
        first?.let(::loadPicture)
        screen.onAdChanged()
    }

    private fun loadPicture(message: TdApi.SponsoredMessage) {
        val picture = Media.still(message.content, session.chats::file) ?: return
        if (picture.preview.state == FileState.READY) return
        send(TdApi.DownloadFile(picture.preview.id, PICTURE_PRIORITY, 0, 0, false)) { result ->
            if (result is TdApi.File) session.chats.keep(result) else isPictureMissing = true
            screen.onAdChanged()
        }
    }

    override fun onAdRead(ad: Ad) {
        if (read == ad.id) return
        read = ad.id
        session.send(TdApi.ViewMessages(chatId, longArrayOf(ad.id), TdApi.MessageSourceChatHistory(), false))
    }

    override fun onAdOpened(ad: Ad, url: String, isPicture: Boolean) {
        session.send(TdApi.ClickChatSponsoredMessage(chatId, ad.id, isPicture, false))
        send(TdApi.GetInternalLinkType(url)) { type ->
            when (type) {
                is TdApi.InternalLinkTypePublicChat -> send(TdApi.SearchPublicChat(type.chatUsername)) { chat ->
                    if (chat is TdApi.Chat) screen.openChat(chat.id, 0) else screen.openLink(url)
                }
                is TdApi.InternalLinkTypeMessage -> send(TdApi.GetMessageLinkInfo(type.url)) { info ->
                    if (info is TdApi.MessageLinkInfo && info.chatId != 0L) screen.openChat(info.chatId, info.message?.id ?: 0) else screen.openLink(url)
                }
                is TdApi.InternalLinkType -> screen.openLink(url)
                else -> screen.askToOpen(url)
            }
        }
    }

    override fun onAdPictureEnlarged(ad: Ad) {
        val picture = ad.picture ?: return
        screen.enlarge(picture.fullRemoteId, picture.width, picture.height)
    }

    override fun onAdAbout(ad: Ad) = ask(AdQuestion(ad.about, emptyList()))

    override fun onAdQuestionClosed() = ask(null)

    override fun onAdReported(ad: Ad, optionId: ByteArray) = send(TdApi.ReportChatSponsoredMessage(chatId, ad.id, optionId)) { result ->
        when (result) {
            is TdApi.ReportSponsoredResultOptionRequired -> ask(AdQuestion(result.title, result.options.map { AdQuestion.Option(it.text, it.id) }))
            is TdApi.ReportSponsoredResultOk -> close(R.string.ad_reported)
            is TdApi.ReportSponsoredResultAdsHidden -> close(R.string.ad_hidden)
            is TdApi.ReportSponsoredResultFailed -> close(R.string.ad_gone)
            is TdApi.ReportSponsoredResultPremiumRequired -> {
                screen.say(R.string.ad_premium)
                ask(null)
            }
            is TdApi.Error -> screen.say(result.message)
        }
    }

    private fun ask(asked: AdQuestion?) {
        question = asked
        screen.onAdChanged()
    }

    private fun close(reason: Int) {
        closed = message?.messageId ?: 0
        message = null
        question = null
        screen.say(reason)
        screen.onAdChanged()
    }

    private fun send(query: TdApi.Function<*>, onResult: (TdApi.Object) -> Unit) = session.send(query) { if (!screen.isGone) onResult(it) }

    private companion object {
        const val PICTURE_PRIORITY = 16
    }
}
