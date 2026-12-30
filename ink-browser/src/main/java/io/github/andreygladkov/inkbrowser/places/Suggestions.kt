package io.github.andreygladkov.inkbrowser.places

/** Known pages for what is being typed: each word is in the title or the address, and a site that begins so comes first. */
object Suggestions {
    private const val COUNT = 4
    private val PREFIX = Regex("^https?://(www\\.)?")

    fun of(typed: String, known: List<Place>): List<Place> {
        val words = typed.trim().replace(PREFIX, "").split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return known.distinctBy { it.url }
            .filter { place -> words.all { place.title.contains(it, ignoreCase = true) || place.url.replace(PREFIX, "").contains(it, ignoreCase = true) } }
            .sortedByDescending { it.url.replace(PREFIX, "").startsWith(words[0], ignoreCase = true) }
            .take(COUNT)
    }
}
