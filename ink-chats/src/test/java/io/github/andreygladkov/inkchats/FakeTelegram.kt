package io.github.andreygladkov.inkchats

import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkchats.td.Telegram
import io.github.andreygladkov.inkchats.td.TelegramKey
import org.drinkless.tdlib.TdApi

/** Stands in for TDLib, whose library runs only on a device; the test plays the server. */
class FakeTelegram(val update: (TdApi.Object) -> Unit) : Telegram {
    val sent = mutableListOf<TdApi.Function<*>>()
    var answer: (TdApi.Function<*>) -> TdApi.Object? = { null }

    /** Takes a request whose answer the test gives later. */
    var hold: (TdApi.Function<*>, (TdApi.Object) -> Unit) -> Boolean = { _, _ -> false }

    override fun send(query: TdApi.Function<*>, onResult: (TdApi.Object) -> Unit) {
        sent += query
        if (hold(query, onResult)) return
        onResult(answer(query) ?: if (query is TdApi.LoadChats) TdApi.Error(404, "Not Found") else TdApi.Ok())
    }

    inline fun <reified T> sent(): List<T> = sent.filterIsInstance<T>()

    fun authorize(state: TdApi.AuthorizationState) = update(TdApi.UpdateAuthorizationState(state))
}

class TestChatsApp : InkChatsApp() {
    val connections = mutableListOf<FakeTelegram>()
    var key: TelegramKey? = TelegramKey(1, "hash")

    override fun connect(onUpdate: (TdApi.Object) -> Unit): Telegram = FakeTelegram(onUpdate).also(connections::add)

    override fun telegramKey() = key

    companion object {
        fun get(): TestChatsApp = ApplicationProvider.getApplicationContext()

        fun connected(): FakeTelegram = get().run {
            session
            connections.last()
        }
    }
}

object Samples {
    const val ANNA = 11L
    const val GROUP = -100L
    const val CHANNEL = -200L
    private const val NOON = 1_766_739_600

    fun user(id: Long, name: String) = TdApi.User().apply {
        this.id = id
        firstName = name
        lastName = ""
        type = TdApi.UserTypeRegular()
    }

    fun chat(id: Long, title: String, type: TdApi.ChatType, order: Long, last: TdApi.Message? = null, unread: Int = 0) = TdApi.Chat().apply {
        this.id = id
        this.title = title
        this.type = type
        positions = arrayOf(TdApi.ChatPosition(TdApi.ChatListMain(), order, false, null))
        lastMessage = last
        unreadCount = unread
        permissions = TdApi.ChatPermissions().apply { canSendBasicMessages = true }
        notificationSettings = TdApi.ChatNotificationSettings().apply { useDefaultMuteFor = true }
    }

    fun text(id: Long, chatId: Long, text: String, from: Long = ANNA, isOutgoing: Boolean = false, minute: Int = id.toInt()) = TdApi.Message().apply {
        this.id = id
        this.chatId = chatId
        senderId = TdApi.MessageSenderUser(from)
        this.isOutgoing = isOutgoing
        date = NOON + minute * 60
        content = TdApi.MessageText(TdApi.FormattedText(text, emptyArray()), null, null)
    }

    fun file(id: Int, path: String = "", isLoading: Boolean = false, size: Long = 2_000_000) = TdApi.File().apply {
        this.id = id
        this.size = size
        local = TdApi.LocalFile().apply {
            this.path = path
            isDownloadingCompleted = path.isNotEmpty()
            isDownloadingActive = isLoading
        }
    }

    fun failed(message: TdApi.Message, canRetry: Boolean, reason: String) = message.apply {
        sendingState = TdApi.MessageSendingStateFailed().apply {
            error = TdApi.Error(400, reason)
            this.canRetry = canRetry
        }
    }

    fun photo(id: Long, chatId: Long, caption: TdApi.FormattedText = TdApi.FormattedText("", emptyArray()), preview: TdApi.File = file(1), full: TdApi.File = file(2)) =
        text(id, chatId, "").apply {
            canBeSaved = true
            content = TdApi.MessagePhoto().apply {
                this.caption = caption
                photo = TdApi.Photo().apply {
                    sizes = arrayOf(TdApi.PhotoSize("x", preview, 800, 600, intArrayOf()), TdApi.PhotoSize("w", full, 1600, 1200, intArrayOf()))
                }
            }
        }

    fun sticker(id: Long, chatId: Long, format: TdApi.StickerFormat = TdApi.StickerFormatWebp(), thumbnail: TdApi.Thumbnail? = null) = text(id, chatId, "").apply {
        content = TdApi.MessageSticker().apply {
            sticker = TdApi.Sticker().apply {
                width = 512
                height = 512
                emoji = "😀"
                this.format = format
                this.thumbnail = thumbnail
                sticker = file(7)
            }
        }
    }

    fun voice(id: Long, chatId: Long, file: TdApi.File) = text(id, chatId, "").apply {
        content = TdApi.MessageVoiceNote().apply {
            caption = TdApi.FormattedText("", emptyArray())
            voiceNote = TdApi.VoiceNote(34, byteArrayOf(), "audio/ogg", null, file)
        }
    }

    fun document(id: Long, chatId: Long, name: String, file: TdApi.File = file(3), mimeType: String = "application/pdf") = text(id, chatId, "").apply {
        canBeSaved = true
        content = TdApi.MessageDocument().apply {
            caption = TdApi.FormattedText("", emptyArray())
            document = TdApi.Document().apply {
                fileName = name
                this.mimeType = mimeType
                document = file
            }
        }
    }

    /** Answers as TDLib does: from the asked message down, or -offset newer ones first. */
    fun history(query: TdApi.GetChatHistory, stored: List<TdApi.Message>): TdApi.Messages {
        val sorted = stored.sortedByDescending { it.id }
        val at = if (query.fromMessageId == 0L) 0 else sorted.indexOfFirst { it.id <= query.fromMessageId }.takeIf { it >= 0 } ?: sorted.size
        return messages(*sorted.drop((at + query.offset).coerceAtLeast(0)).take(query.limit + minOf(0, at + query.offset)).toTypedArray())
    }

    fun messages(vararg messages: TdApi.Message) = TdApi.Messages(messages.size, messages.sortedByDescending { it.id }.toTypedArray())

    fun privateChat(order: Long = 5, last: TdApi.Message? = null, unread: Int = 0) = chat(ANNA, "Анна", TdApi.ChatTypePrivate(ANNA), order, last, unread)
}
