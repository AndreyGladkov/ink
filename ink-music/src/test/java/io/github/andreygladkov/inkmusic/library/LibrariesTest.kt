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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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

        Libraries.music.dropMemory()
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
        Libraries.music.dropMemory()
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

    @Test fun aSavedLibraryWhoseFolderIsGoneIsNotShown() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val tree = music.treeOf(context)
        load(tree)
        music.root.deleteRecursively()
        Libraries.music.dropMemory()

        var reported: Library? = null
        var isDone = false
        Libraries.music.refresh(tree) { library ->
            reported = library
            isDone = true
        }
        idleUntil { isDone }
        assertNull(reported)
    }

    @Test fun aReindexAskedWhileTheSavedLibraryLoadsStillWalksTheFolder() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val tree = music.treeOf(context)
        load(tree)
        music.write("b.mp3")
        Libraries.music.dropMemory()

        var reindexed: Library? = null
        Libraries.music.refresh(tree) {}
        Libraries.music.reindex(tree) { reindexed = it }
        assertTrue(Libraries.music.isReindexing)
        idleUntil { !Libraries.music.isWalking && !TagIndex.music.isUpdating }
        assertEquals(listOf("a.mp3", "b.mp3"), paths(reindexed!!))
        assertFalse(Libraries.music.isReindexing)
    }

    @Test fun anOpenScreenIsToldOfALibraryAReindexFound() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val tree = music.treeOf(context)
        load(tree)
        val told = mutableListOf<Library>()
        val listener: (android.net.Uri, Library) -> Unit = { uri, library -> if (uri == tree.uri) told += library }
        Libraries.music.observe(listener)
        load(tree, Libraries.music::reindex)
        assertEquals(emptyList(), told)

        music.write("b.mp3")
        load(tree, Libraries.music::reindex)
        Libraries.music.forget(listener)
        assertEquals(listOf(listOf("a.mp3", "b.mp3")), told.map(::paths))
    }

    @Test fun aFileAddedDeepInTheFolderOutdatesTheLibraryUntilItIsReadAgain() {
        val music = TestMusic(temp.root)
        music.write("Rock/Live/a.mp3")
        music.choose(context)
        val tree = music.treeOf(context)
        load(tree)
        assertFalse(isOutdated(tree))

        music.write("Rock/Live/b.mp3")
        music.root.resolve("Rock/Live").setLastModified(1_000_000)
        assertTrue(isOutdated(tree))
        Libraries.music.dropMemory()
        load(tree)
        assertTrue(isOutdated(tree))

        load(tree, Libraries.music::reindex)
        assertFalse(Libraries.music.isOutdated)
        assertFalse(isOutdated(tree))
    }

    @Test fun aRemovedFolderOutdatesTheLibrary() {
        val music = TestMusic(temp.root)
        listOf("Rock/a.mp3", "b.mp3").forEach { music.write(it) }
        music.choose(context)
        val tree = music.treeOf(context)
        load(tree)
        music.root.resolve("Rock").deleteRecursively()
        music.root.setLastModified(1_000_000)
        assertTrue(isOutdated(tree))
    }

    @Test fun aFolderThatCannotBeReadIsNotOutdated() {
        val music = TestMusic(temp.root)
        music.write("Rock/a.mp3")
        music.choose(context)
        val tree = music.treeOf(context)
        load(tree)
        music.root.deleteRecursively()
        assertFalse(isOutdated(tree))
    }

    @Test fun choosingAnotherFolderForgetsThatTheOldOneChanged() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        load(music.treeOf(context))
        music.root.setLastModified(1_000_000)
        assertTrue(isOutdated(music.treeOf(context)))
        val other = TestMusic(temp.root, "Other")
        other.choose(context)
        Libraries.music.refresh(other.treeOf(context)) {}
        assertFalse(Libraries.music.isOutdated)
        idleUntil { !Libraries.music.isWalking && !TagIndex.music.isUpdating }
    }

    @Test fun aFailedReadTakesTheOfferAway() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        music.choose(context)
        val tree = music.treeOf(context)
        load(tree)
        music.root.setLastModified(1_000_000)
        assertTrue(isOutdated(tree))
        music.root.deleteRecursively()
        load(tree, Libraries.music::reindex)
        assertFalse(Libraries.music.isOutdated)
    }

    @Test fun aLibrarySavedWithoutDatesCountsAsOutdated() {
        val music = TestMusic(temp.root)
        assertTrue(LibraryScan.hasChanged(music.treeOf(context), Library("Music", emptyList(), emptyList())))
    }

    @Test fun aFolderWhoseDateWasNotKnownIsNotOutdated() {
        val music = TestMusic(temp.root)
        music.write("a.mp3")
        val tree = music.treeOf(context)
        val undated = Library("Music", emptyList(), emptyList(), folderDates = mapOf(tree.rootId to 0L))
        assertFalse(LibraryScan.hasChanged(tree, undated))
    }

    private fun isOutdated(tree: DocumentTree): Boolean {
        var isDone = false
        Libraries.music.checkForChanges(tree) { isDone = true }
        idleUntil { isDone }
        return Libraries.music.isOutdated
    }

    private fun paths(library: Library) = library.tracks.map { it.path }.sorted()

    private fun load(tree: DocumentTree, how: (DocumentTree, (Library?) -> Unit) -> Unit = Libraries.music::refresh): List<Library> {
        val found = mutableListOf<Library>()
        how(tree) { library -> library?.let(found::add) }
        idleUntil { !Libraries.music.isWalking && !TagIndex.music.isUpdating }
        return found
    }
}
