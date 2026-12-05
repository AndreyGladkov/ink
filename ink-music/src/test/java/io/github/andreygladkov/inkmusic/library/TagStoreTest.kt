package io.github.andreygladkov.inkmusic.library

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TagStoreTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun tagsComeBackAsSavedWithMissingFieldsAndUnreadableFiles() {
        val store = TagStore(File(temp.root, "tags/index"))
        assertTrue(store.load().isEmpty())
        val full = Tags("Утро", "Шишкин", "Шишкин и друзья", "Лес", 3, 2, 200_000)
        store.save(mapOf(
            "a.mp3" to TagStore.Entry(10, 100, full),
            "b.mp3" to TagStore.Entry(20, 200, Tags(title = "Only title")),
            "c.mp3" to TagStore.Entry(30, 300, null),
        ))
        val loaded = store.load()
        assertEquals(full, loaded.getValue("a.mp3").tags)
        assertEquals(Tags(title = "Only title"), loaded.getValue("b.mp3").tags)
        assertNull(loaded.getValue("c.mp3").tags)
        assertEquals(30, loaded.getValue("c.mp3").modified)
        assertEquals(300, loaded.getValue("c.mp3").size)
    }

    @Test fun aDamagedFileReadsAsEmpty() {
        val file = File(temp.root, "index").apply { writeText("junk") }
        assertTrue(TagStore(file).load().isEmpty())
    }
}
