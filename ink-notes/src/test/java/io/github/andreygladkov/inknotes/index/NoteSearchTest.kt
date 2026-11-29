package io.github.andreygladkov.inknotes.index

import io.github.andreygladkov.inknotes.vault.Note
import kotlin.test.Test
import kotlin.test.assertEquals

class NoteSearchTest {
    private val notes = listOf(
        Note("Shanghai/Hotels.md", "1", 10),
        Note("Diary.md", "2", 30),
        Note("Work/Plan.md", "3", 20),
    )
    private val facts = mapOf(
        "Shanghai/Hotels.md" to NoteFacts("Shanghai/Hotels.md", 10, emptyList(), listOf("travel/china"), "Pudong hotels\nNear the river"),
        "Diary.md" to NoteFacts("Diary.md", 30, emptyList(), listOf("travel"), "We saw the hotels of Pudong today"),
        "Work/Plan.md" to NoteFacts("Work/Plan.md", 20, emptyList(), emptyList(), "Nothing here"),
    )

    @Test fun everyWordMustAppearAndNameMatchesComeFirst() {
        val found = NoteSearch.find("hotels pudong", notes, facts)
        assertEquals(listOf("Hotels", "Diary"), found.map { it.note.name })
        assertEquals("Pudong hotels", found[0].snippet)
    }

    @Test fun aLongLineIsCutAroundTheMatch() {
        val long = NoteFacts("Diary.md", 30, emptyList(), emptyList(), "x".repeat(200) + " needle " + "y".repeat(200))
        val snippet = NoteSearch.find("needle", notes.take(2), mapOf("Diary.md" to long)).single().snippet
        assertEquals(true, snippet.startsWith("…") && snippet.endsWith("…") && "needle" in snippet)
    }

    @Test fun namesAreFoundBeforeTheIndexIsReady() {
        assertEquals(listOf("Plan"), NoteSearch.find("plan", notes, emptyMap()).map { it.note.name })
    }

    @Test fun aTagFindsTagsNestedUnderIt() {
        assertEquals(listOf("Diary", "Hotels"), NoteSearch.find("#travel", notes, facts).map { it.note.name })
        assertEquals(listOf("Hotels"), NoteSearch.find("#Travel/China", notes, facts).map { it.note.name })
    }

    @Test fun lettersThatGrowWhenLoweredDoNotBreakTheSnippet() {
        val text = "İ".repeat(40) + " istanbul"
        val found = NoteSearch.find("istanbul", notes.take(1), mapOf("Shanghai/Hotels.md" to NoteFacts("Shanghai/Hotels.md", 1, emptyList(), emptyList(), text)))
        assertEquals(true, "istanbul" in found.single().snippet)
    }

    @Test fun anEmptyQueryFindsNothing() {
        assertEquals(emptyList(), NoteSearch.find("  ", notes, facts))
    }
}
