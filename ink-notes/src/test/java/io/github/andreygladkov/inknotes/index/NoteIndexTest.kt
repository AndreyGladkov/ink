package io.github.andreygladkov.inknotes.index

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.inknotes.vault.Listing
import io.github.andreygladkov.inknotes.vault.Listings
import io.github.andreygladkov.inknotes.vault.TestVault
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper.shadowMainLooper
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class NoteIndexTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun refresh(vault: TestVault): Listing {
        var listing: Listing? = null
        Listings.refresh(vault.treeOf(context)) { listing = it }
        idleUntil { listing != null && NoteIndex.isComplete && !NoteIndex.isUpdating }
        return listing!!
    }

    @Test fun aRefreshIndexesTheVaultAndFindsBacklinks() {
        val vault = TestVault(temp.root)
        vault.write("Projects/Plan.md", "# Plan")
        vault.write("Diary.md", "Worked on [[Plan]] #work")
        vault.write("Other.md", "Nothing")
        vault.choose(context)
        val listing = refresh(vault)
        assertEquals(listOf("work"), NoteIndex.notes.getValue("Diary.md").tags)
        val plan = listing.notes.single { it.name == "Plan" }
        assertEquals(listOf("Diary"), NoteIndex.backlinks(plan, listing).map { it.name })
    }

    @Test fun anotherVaultClearsWhatWasKnownAtOnce() {
        val first = TestVault(temp.root, "First")
        first.write("A.md", "[[B]]")
        first.write("B.md", "b")
        first.choose(context)
        refresh(first)
        val second = TestVault(temp.newFolder(), "Second")
        second.write("C.md", "c")
        NoteIndex.update(second.treeOf(context), Listing("Second", emptyList(), emptyList()))
        assertEquals(emptyMap(), NoteIndex.notes)
        assertEquals(false, NoteIndex.isComplete)
    }

    @Test fun theGenerationGrowsOnlyWhenSomethingChanged() {
        val vault = TestVault(temp.root)
        vault.write("A.md", "a", modified = 1_000_000)
        vault.choose(context)
        refresh(vault)
        val generation = NoteIndex.generation
        refresh(vault)
        assertEquals(generation, NoteIndex.generation)
        vault.write("A.md", "changed", modified = 2_000_000)
        refresh(vault)
        assertEquals(generation + 1, NoteIndex.generation)
    }

    @Test fun onlyChangedNotesAreReadAgain() {
        val vault = TestVault(temp.root)
        vault.write("A.md", "first", modified = 1_000_000)
        vault.write("B.md", "kept", modified = 1_000_000)
        vault.choose(context)
        refresh(vault)
        val kept = NoteIndex.notes.getValue("B.md")
        vault.write("A.md", "second #new", modified = 2_000_000)
        refresh(vault)
        assertEquals("second #new", NoteIndex.notes.getValue("A.md").text)
        assertEquals(true, kept === NoteIndex.notes.getValue("B.md"))
    }

    @Test fun aNoteThatCannotBeReadIsLeftOutAndDoesNotCountAsAChange() {
        val vault = TestVault(temp.root)
        vault.write("A.md", "a", modified = 1_000_000)
        vault.write("Locked.md", "secret", modified = 1_000_000).setReadable(false)
        vault.choose(context)
        refresh(vault)
        assertEquals(setOf("A.md"), NoteIndex.notes.keys)
        val generation = NoteIndex.generation
        refresh(vault)
        assertEquals(generation, NoteIndex.generation)
        vault.root.resolve("Locked.md").apply { setReadable(true) }.setLastModified(2_000_000)
        refresh(vault)
        assertEquals("secret", NoteIndex.notes.getValue("Locked.md").text)
    }

    @Test fun aNoteBeingReadAgainKeepsItsOldTextMeanwhile() {
        val vault = TestVault(temp.root)
        vault.write("A.md", "old words", modified = 1_000_000)
        vault.choose(context)
        refresh(vault)
        vault.write("A.md", "new words", modified = 2_000_000)
        val tree = vault.treeOf(context)
        NoteIndex.update(tree, tree.listing())
        while (shadowMainLooper().isIdle) Thread.sleep(5)
        shadowMainLooper().runOneTask()
        assertEquals(0, NoteIndex.progress?.done)
        assertEquals("old words", NoteIndex.notes.getValue("A.md").text)
        idleUntil { !NoteIndex.isUpdating }
        assertEquals("new words", NoteIndex.notes.getValue("A.md").text)
    }

    @Test fun anUpdateAskedForDuringAnotherRunsRightAfterIt() {
        val vault = TestVault(temp.root)
        vault.write("A.md", "a")
        vault.choose(context)
        val tree = vault.treeOf(context)
        NoteIndex.update(tree, tree.listing())
        vault.write("B.md", "b")
        NoteIndex.update(tree, tree.listing())
        idleUntil { !NoteIndex.isUpdating }
        assertEquals(setOf("A.md", "B.md"), NoteIndex.notes.keys)
    }
}
