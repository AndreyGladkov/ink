package io.github.andreygladkov.inknotes.index

import kotlin.test.Test
import kotlin.test.assertEquals

class NoteFactsTest {
    @Test fun linksAndTagsAreCollectedOutsideCode() {
        val facts = NoteFacts.of("A.md", 5, "---\ntags: [top]\n---\nSee [[Plan#Steps]], ![[Spec]], ![[photo.png]], [x](Other%20note.md#h), [web](https://x.org) #work\n\n`[[Not]]` #in/side")
        assertEquals(listOf("Plan", "Spec", "Other note"), facts.links)
        assertEquals(listOf("top", "work", "in/side"), facts.tags)
        assertEquals(5, facts.modified)
    }
}
