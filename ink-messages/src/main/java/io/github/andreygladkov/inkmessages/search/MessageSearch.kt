package io.github.andreygladkov.inkmessages.search

import io.github.andreygladkov.ink.search.SearchQuery
import io.github.andreygladkov.inkmessages.conversations.Conversation
import io.github.andreygladkov.inkmessages.data.Message

data class MessageMatch(val conversation: Conversation, val message: Message, val snippet: String)

data class SearchResults(val conversations: List<Conversation>, val messages: List<MessageMatch>) {
    val isEmpty: Boolean get() = conversations.isEmpty() && messages.isEmpty()
}

/** Searches conversations by name or number and messages by their text, newest first. */
class MessageSearch(
    private val conversations: List<Conversation>,
    messages: List<Message>,
    private val title: (Conversation) -> String,
) {
    private val byThread = conversations.associateBy(Conversation::threadId)
    private val searchable = messages.filter { it.text.isNotBlank() && it.threadId in byThread }.sortedByDescending(Message::date)
    private val normalized = searchable.map { normalize(it.text) }

    fun find(text: String): SearchResults {
        val query = SearchQuery(text)
        if (query.isEmpty) return SearchResults(emptyList(), emptyList())
        val matchingThreads = conversations.filter { conversation ->
            query.matches(SearchQuery.tokens(title(conversation)), conversation.participants.map { it.address.filter(Char::isDigit) })
        }
        val needle = normalize(text.trim())
        val matchingMessages = if (needle.length < MIN_MESSAGE_QUERY) emptyList() else searchable.indices.asSequence()
            .filter { normalized[it].contains(needle) }
            .take(MAX_MESSAGES)
            .map { index ->
                val message = searchable[index]
                MessageMatch(byThread.getValue(message.threadId), message, snippet(message.text, rangeOf(message.text, needle)?.first ?: 0))
            }
            .toList()
        return SearchResults(matchingThreads, matchingMessages)
    }

    companion object {
        private const val MIN_MESSAGE_QUERY = 2
        private const val MAX_MESSAGES = 100
        private const val CONTEXT_BEFORE = 12
        private const val SNIPPET_LENGTH = 120
        private const val WORD_REACH = 10

        /**
         * Same folding as name search, but each character is lowercased alone, so that a text folded in parts, as
         * [rangeOf] does, comes out the same: a whole word would turn its last Σ into ς.
         */
        fun normalize(text: String): String = SearchQuery.stripMarks(String(CharArray(text.length) { text[it].lowercaseChar() }))

        /** Where [needle], already normalized, stands in [text]: folding changes its length, as ß becomes ss. */
        private fun rangeOf(text: String, needle: String): IntRange? {
            val folded = StringBuilder()
            val origins = mutableListOf<Int>()
            var from = 0
            while (from < text.length) {
                val to = from + Character.charCount(text.codePointAt(from))
                val part = normalize(text.substring(from, to))
                folded.append(part)
                repeat(part.length) { origins += from }
                from = to
            }
            val at = folded.indexOf(needle)
            if (needle.isEmpty() || at < 0) return null
            val last = at + needle.length - 1
            return origins[at]..maxOf(origins[last], (origins.getOrNull(last + 1) ?: text.length) - 1)
        }

        /** Where the query stands in a snippet, or null when a line break inside it was flattened away. */
        fun matchIn(snippet: String, query: String): IntRange? = rangeOf(snippet, normalize(query.trim()))

        /** The text around the match, starting at a word boundary so the line does not open mid-word. */
        fun snippet(text: String, matchAt: Int): String {
            if (matchAt <= CONTEXT_BEFORE) return flatten(text).take(SNIPPET_LENGTH)
            val rough = matchAt - CONTEXT_BEFORE
            val space = text.substring(0, rough).indexOfLast(Char::isWhitespace).takeIf { it >= rough - WORD_REACH }
            return "…" + flatten(text.substring(if (space != null) space + 1 else rough)).take(SNIPPET_LENGTH)
        }

        private fun flatten(text: String) = text.trim().replace(Regex("""\s+"""), " ")
    }
}
