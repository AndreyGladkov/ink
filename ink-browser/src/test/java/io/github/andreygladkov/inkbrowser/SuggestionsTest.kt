package io.github.andreygladkov.inkbrowser

import io.github.andreygladkov.inkbrowser.places.Place
import io.github.andreygladkov.inkbrowser.places.Suggestions
import org.junit.Test
import kotlin.test.assertEquals

class SuggestionsTest {
    private val known = listOf(
        Place("https://news.com/habr", "Новости", 1), Place("https://www.habr.com/ru", "Хабр", 2), Place("https://ru.wikipedia.org/tea", "Чай — Википедия", 3), Place("https://www.habr.com/ru", "Хабр", 4),
    )

    private fun of(typed: String) = Suggestions.of(typed, known).map { it.title }

    @Test
    fun `a site that begins as typed comes first and each page once`() = assertEquals(listOf("Хабр", "Новости"), of("habr"))

    @Test
    fun `every word is looked for in the title and the address`() {
        assertEquals(listOf("Чай — Википедия"), of("чай wiki"))
        assertEquals(listOf("Хабр"), of("https://www.habr.com"))
        assertEquals(emptyList(), of("http"))
        assertEquals(emptyList(), of(" "))
    }
}
