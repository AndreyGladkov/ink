package io.github.andreygladkov.inkmusic.library

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.DataOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LibraryStoreTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun aSavedLibraryLoadsAsItWas() {
        val library = Library(
            name = "Музыка",
            folders = listOf("Кино", "Кино/Группа крови"),
            tracks = listOf(Track("Кино/Группа крови/01 Группа крови.mp3", "primary:Music/Кино/1", 1_700_000_000_000, 7_340_032)),
            playlists = listOf(Playlist("Кино/best.m3u", "primary:Music/Кино/best.m3u")),
            covers = mapOf("Кино/Группа крови" to "primary:Music/Кино/cover.jpg"),
            folderDates = mapOf("primary:Music" to 1_700_000_000_000, "primary:Music/Кино" to 0),
        )
        val store = LibraryStore(temp.root.resolve("library/key"))
        store.save(library)
        assertEquals(library, store.load())
    }

    @Test fun aLibrarySavedBeforeFoldersHadDatesStillLoads() {
        val file = temp.newFile("old")
        DataOutputStream(file.outputStream()).use { output ->
            output.writeInt(1)
            output.writeUTF("Music")
            repeat(4) { output.writeInt(0) }
        }
        assertEquals(Library("Music", emptyList(), emptyList()), LibraryStore(file).load())
    }

    @Test fun savingOneFolderDropsWhatWasSavedForAnother() {
        val directory = temp.newFolder("library")
        LibraryStore(directory.resolve("old")).save(Library("Old", emptyList(), emptyList()))
        LibraryStore(directory.resolve("new")).save(Library("New", emptyList(), emptyList()))
        assertEquals(listOf("new"), directory.list()!!.toList())
    }

    @Test fun nothingSavedOrAnUnreadableFileLoadsNothing() {
        assertNull(LibraryStore(temp.root.resolve("missing")).load())
        val broken = temp.newFile("broken").apply { writeText("not a library") }
        assertNull(LibraryStore(broken).load())
    }
}
