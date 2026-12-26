package io.github.andreygladkov.inkchats.search

object Snippet {
    private const val BEFORE = 20

    /** The words around the first match, so that a long message shows why it was found. */
    fun around(text: String, query: String): String {
        val line = text.replace('\n', ' ')
        val at = line.indexOf(query, ignoreCase = true)
        if (at <= BEFORE) return line
        val start = line.indexOf(' ', at - BEFORE).takeIf { it in 0 until at } ?: (at - BEFORE)
        return "…" + line.substring(start).trimStart()
    }
}
