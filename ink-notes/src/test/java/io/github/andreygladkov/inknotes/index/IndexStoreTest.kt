package io.github.andreygladkov.inknotes.index

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class IndexStoreTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun savedNotesReadBack() {
        val store = IndexStore(File(temp.root, "index/vault"))
        store.save(listOf(NoteFacts("Ну/Заметка.md", 7, listOf("План"), listOf("тег"), "Текст 🚀\nвторая строка")))
        val loaded = store.load().getValue("Ну/Заметка.md")
        assertEquals(listOf(7L, listOf("План"), listOf("тег"), "Текст 🚀\nвторая строка"), listOf(loaded.modified, loaded.links, loaded.tags, loaded.text))
    }

    @Test fun aMissingOrBrokenFileGivesNothing() {
        assertEquals(emptyMap(), IndexStore(File(temp.root, "none")).load())
        val broken = File(temp.root, "broken").apply { writeText("garbage") }
        assertEquals(emptyMap(), IndexStore(broken).load())
    }
}
