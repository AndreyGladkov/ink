package io.github.andreygladkov.inkchats.chat

import org.drinkless.tdlib.TdApi

/** A button a bot or a channel put under its message, or a bot in its [BotKeyboard]. */
data class MessageButton(val text: String, val action: Action) {
    sealed interface Action {
        data class Open(val url: String) : Action
        data class Answer(val data: List<Byte>) : Action
        data class Copy(val text: String) : Action
        data class Write(val userId: Long) : Action
        data class Say(val text: String) : Action
        data object GivePhone : Action
        data object Unsupported : Action
    }

    companion object {
        fun rows(markup: TdApi.ReplyMarkup?): List<List<MessageButton>> =
            (markup as? TdApi.ReplyMarkupInlineKeyboard)?.rows.orEmpty().filter { it.isNotEmpty() }.map { row -> row.map { MessageButton(it.text, action(it.type)) } }

        private fun action(type: TdApi.InlineKeyboardButtonType): Action = when (type) {
            is TdApi.InlineKeyboardButtonTypeUrl -> Action.Open(type.url)
            is TdApi.InlineKeyboardButtonTypeLoginUrl -> Action.Open(type.url)
            is TdApi.InlineKeyboardButtonTypeCallback -> Action.Answer(type.data.toList())
            is TdApi.InlineKeyboardButtonTypeCopyText -> Action.Copy(type.text)
            is TdApi.InlineKeyboardButtonTypeUser -> Action.Write(type.userId)
            else -> Action.Unsupported
        }
    }
}
