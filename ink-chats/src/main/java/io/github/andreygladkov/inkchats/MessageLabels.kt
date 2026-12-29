package io.github.andreygladkov.inkchats

import android.content.Context
import androidx.annotation.StringRes
import io.github.andreygladkov.inkchats.td.ChatStore
import org.drinkless.tdlib.TdApi

/** [isDisguised] when the words shown do not say where the link leads. */
data class Link(val start: Int, val end: Int, val url: String, val isDisguised: Boolean = false)

data class MessageBody(val text: String, val links: List<Link> = emptyList())

class MessageLabels(private val context: Context) {
    fun body(content: TdApi.MessageContent): MessageBody = when (content) {
        is TdApi.MessageText -> MessageBody(content.text.text, links(content.text))
        is TdApi.MessageAnimatedEmoji -> MessageBody(content.emoji)
        is TdApi.MessageDice -> MessageBody("${content.emoji} ${content.value}")
        is TdApi.MessagePhoto -> captioned(R.string.content_photo, content.caption)
        is TdApi.MessageVideo -> captioned(R.string.content_video, content.caption)
        is TdApi.MessageAnimation -> captioned(R.string.content_animation, content.caption)
        is TdApi.MessageVoiceNote -> captioned(R.string.content_voice, content.caption)
        is TdApi.MessageAudio -> captioned(R.string.content_audio, content.caption)
        is TdApi.MessageDocument -> captioned(context.getString(R.string.content_file, content.document.fileName), content.caption)
        is TdApi.MessageVideoNote -> label(R.string.content_video_note)
        is TdApi.MessageSticker -> MessageBody(context.getString(R.string.content_sticker, content.sticker.emoji))
        is TdApi.MessagePoll -> MessageBody(context.getString(R.string.content_poll, content.poll.question.text))
        is TdApi.MessageLocation -> label(R.string.content_location)
        is TdApi.MessageContact -> MessageBody(context.getString(R.string.content_contact, "${content.contact.firstName} ${content.contact.lastName}".trim()))
        is TdApi.MessageCall -> label(R.string.content_call)
        else -> label(R.string.content_other)
    }

    /** What is written under a photo or a file, which the chat shows themselves. */
    fun caption(content: TdApi.MessageContent): MessageBody {
        val caption = when (content) {
            is TdApi.MessagePhoto -> content.caption
            is TdApi.MessageVideo -> content.caption
            is TdApi.MessageAnimation -> content.caption
            is TdApi.MessageVoiceNote -> content.caption
            is TdApi.MessageAudio -> content.caption
            is TdApi.MessageDocument -> content.caption
            else -> null
        }
        return caption?.let { MessageBody(it.text, links(it)) } ?: MessageBody("")
    }

    fun title(chat: TdApi.Chat, store: ChatStore): String = if (store.isSaved(chat)) context.getString(R.string.saved_messages) else chat.title

    fun preview(chat: TdApi.Chat, store: ChatStore): String {
        draft(chat)?.let { return context.getString(R.string.draft_prefix, it) }
        val message = chat.lastMessage ?: return ""
        val text = body(message.content).text.replace('\n', ' ')
        return when {
            message.isChannelPost -> text
            message.isOutgoing -> context.getString(R.string.you_prefix, text)
            store.isGroup(chat) -> "${store.senderName(message.senderId)}: $text"
            else -> text
        }
    }

    private fun label(@StringRes name: Int) = MessageBody(context.getString(name))

    private fun captioned(@StringRes name: Int, caption: TdApi.FormattedText) = captioned(context.getString(name), caption)

    private fun captioned(name: String, caption: TdApi.FormattedText): MessageBody {
        if (caption.text.isEmpty()) return MessageBody(name)
        val offset = name.length + 1
        return MessageBody("$name\n${caption.text}", links(caption).map { it.copy(start = it.start + offset, end = it.end + offset) })
    }

    private fun links(text: TdApi.FormattedText): List<Link> = text.entities.mapNotNull { entity ->
        val end = entity.offset + entity.length
        val shown = text.text.substring(entity.offset, end)
        val type = entity.type
        val url = when (type) {
            is TdApi.TextEntityTypeUrl -> if (SCHEME.containsMatchIn(shown)) shown else "https://$shown"
            is TdApi.TextEntityTypeTextUrl -> type.url
            is TdApi.TextEntityTypeEmailAddress -> "mailto:$shown"
            is TdApi.TextEntityTypePhoneNumber -> "tel:$shown"
            else -> null
        }
        url?.let { Link(entity.offset, end, it, isDisguised = type is TdApi.TextEntityTypeTextUrl && it != shown) }
    }

    companion object {
        private val SCHEME = Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE)

        fun draft(chat: TdApi.Chat): String? = (chat.draftMessage?.content as? TdApi.DraftMessageContentText)?.text?.text?.takeIf(String::isNotBlank)
    }
}
