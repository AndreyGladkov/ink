package io.github.andreygladkov.inkchats.chat

import org.drinkless.tdlib.TdApi

/** What a bot offers to answer with, in place of the letters. TDLib keeps one that [isOneTime] after its use, with [opensItself] off. */
data class BotKeyboard(val messageId: Long, val rows: List<List<MessageButton>>, val isOneTime: Boolean, val opensItself: Boolean, val placeholder: String) {
    companion object {
        fun of(message: TdApi.Message?): BotKeyboard? {
            val markup = message?.replyMarkup as? TdApi.ReplyMarkupShowKeyboard ?: return null
            val rows = markup.rows.filter { it.isNotEmpty() }.map { row -> row.map { MessageButton(it.text, action(it)) } }
            return BotKeyboard(message.id, rows, markup.oneTime, markup.isPersonal, markup.inputFieldPlaceholder.orEmpty()).takeIf { rows.isNotEmpty() }
        }

        private fun action(button: TdApi.KeyboardButton): MessageButton.Action = when (button.type) {
            is TdApi.KeyboardButtonTypeText -> MessageButton.Action.Say(button.text)
            is TdApi.KeyboardButtonTypeRequestPhoneNumber -> MessageButton.Action.GivePhone
            else -> MessageButton.Action.Unsupported
        }
    }
}
