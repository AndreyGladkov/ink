package io.github.andreygladkov.inknotes.vault

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class VaultTreeTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun theWalkFindsNotesAndAttachmentsInEveryFolderAndSkipsHiddenOnes() {
        val vault = TestVault(temp.root, "Мои заметки")
        vault.write("Inbox.md", modified = 1_000_000)
        vault.write("Projects/Ink/Plan.md")
        vault.write("Projects/photo.png")
        vault.write(".obsidian/workspace.md")
        vault.write(".trash/Old.md")
        vault.write("Board.canvas")
        vault.folder("Empty")
        vault.choose(context)

        val listing = vault.treeOf(context).listing()

        assertEquals("Мои заметки", listing.vaultName)
        assertEquals(setOf("Projects", "Projects/Ink", "Empty"), listing.folders.toSet())
        assertEquals(setOf("Inbox.md", "Projects/Ink/Plan.md"), listing.notes.map { it.path }.toSet())
        assertEquals(1_000_000, listing.notes.single { it.name == "Inbox" }.modified)
        assertEquals(setOf("Projects/photo.png", "Board.canvas"), listing.attachments.map { it.path }.toSet())
    }

    @Test fun aSubfolderThatCannotBeListedIsSkipped() {
        val vault = TestVault(temp.root)
        vault.write("Inbox.md")
        vault.write("Gone/Old.md")
        vault.makeUnlistable("Gone")
        vault.choose(context)
        assertEquals(listOf("Inbox.md"), vault.treeOf(context).listing().notes.map { it.path })
    }

    @Test fun aRootThatCannotBeListedFails() {
        val vault = TestVault(temp.root)
        vault.makeUnlistable("")
        vault.choose(context)
        assertTrue(runCatching { vault.treeOf(context).listing() }.isFailure)
    }

    @Test fun aNoteIsReadByItsDocument() {
        val vault = TestVault(temp.root)
        vault.write("Projects/Plan.md", "# План\n")
        vault.choose(context)
        val tree = vault.treeOf(context)
        val note = tree.listing().notes.single()
        assertEquals("# План\n", tree.read(note.documentId))
    }

    @Test fun aNoteIsReplacedByItsDocument() {
        val vault = TestVault(temp.root)
        val file = vault.write("Plan.md", "- [ ] one\n")
        vault.choose(context)
        val tree = vault.treeOf(context)
        tree.replace(tree.listing().notes.single().documentId, file.readBytes(), "- [x] one\n")
        assertEquals("- [x] one\n", file.readText())
    }

    @Test fun aFailedReplaceLeavesTheNoteAsItWas() {
        val vault = TestVault(temp.root)
        val file = vault.write("Plan.md", "- [ ] one\nmore text\n")
        vault.choose(context)
        val tree = vault.treeOf(context)
        val documentId = tree.listing().notes.single().documentId
        vault.failNextWrite()
        assertTrue(runCatching { tree.replace(documentId, file.readBytes(), "- [x] one\nmore text\n") }.isFailure)
        assertEquals("- [ ] one\nmore text\n", file.readText())
    }

    @Test fun aVaultIsGrantedOnlyOnceChosen() {
        val vault = TestVault(temp.root)
        assertFalse(vault.treeOf(context).isGranted)
        vault.choose(context)
        assertTrue(vault.treeOf(context).isGranted)
    }
}
