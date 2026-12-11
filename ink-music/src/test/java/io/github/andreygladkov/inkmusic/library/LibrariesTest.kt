package io.github.andreygladkov.inkmusic.library

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.files.DocumentTree
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.inkmusic.TestMusic
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

@RunWith(RobolectricTestRunner::class)
class LibrariesTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun aSavedLibraryIsShownAfterARestartWithoutWalkingTheFolder() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val tree = music.treeOf(context)
        assertEquals(listOf(listOf("a.mp3")), load(tree).map(::paths))
        music.write("b.mp3")
        assertEquals(listOf(listOf("a.mp3")), load(tree).map(::paths))

        Libraries.music.forget()
        assertEquals(listOf(listOf("a.mp3")), load(tree).map(::paths))
    }

    @Test fun reindexingFindsWhatChangedAndHandsOverTheSameLibraryWhenNothingDid() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val tree = music.treeOf(context)
        val first = load(tree).single()
        assertSame(first, load(tree, Libraries.music::reindex).single())

        music.write("b.mp3")
        assertEquals(listOf("a.mp3", "b.mp3"), paths(load(tree, Libraries.music::reindex).single()))
        Libraries.music.forget()
        assertEquals(listOf(listOf("a.mp3", "b.mp3")), load(tree).map(::paths))
    }

    @Test fun aFolderThatCannotBeReadAnyMoreIsReported() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val tree = music.treeOf(context)
        load(tree)
        context.contentResolver.releasePersistableUriPermission(tree.uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        var reported: Library? = load(tree).firstOrNull()
        Libraries.music.reindex(tree) { reported = it }
        idleUntil { !Libraries.music.isWalking }
        assertNull(reported)
    }

    private fun paths(library: Library) = library.tracks.map { it.path }.sorted()

    private fun load(tree: DocumentTree, how: (DocumentTree, (Library?) -> Unit) -> Unit = Libraries.music::refresh): List<Library> {
        val found = mutableListOf<Library>()
        how(tree) { library -> library?.let(found::add) }
        idleUntil { !Libraries.music.isWalking && !TagIndex.music.isUpdating }
        return found
    }
}
