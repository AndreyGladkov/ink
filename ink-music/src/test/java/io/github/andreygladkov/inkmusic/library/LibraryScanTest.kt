package io.github.andreygladkov.inkmusic.library

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkmusic.TestMusic
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class LibraryScanTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun audioAndPlaylistsAreReadAndHiddenFoldersAndOtherFilesLeftOut() {
        val music = TestMusic(temp.root)
        listOf("Rock/One.MP3", "Rock/Two.flac", "Rock/cover.jpg", "Book.m4b", "Mix.m3u8", "notes.txt", ".thumbnails/x.mp3").forEach { music.write(it) }
        music.choose(context)
        val library = LibraryScan.scan(music.treeOf(context))
        assertEquals("Music", library.name)
        assertEquals(setOf("Rock/One.MP3", "Rock/Two.flac", "Book.m4b"), library.tracks.map { it.path }.toSet())
        assertEquals(listOf("Mix.m3u8"), library.playlists.map { it.path })
        assertEquals(listOf("Rock"), library.folders)
    }
}
