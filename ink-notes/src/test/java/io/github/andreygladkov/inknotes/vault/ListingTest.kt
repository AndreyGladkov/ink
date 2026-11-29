package io.github.andreygladkov.inknotes.vault

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ListingTest {
    private val listing = Listing(
        "Vault",
        listOf("Projects", "Projects/Ink", "Projects/10 Old", "Projects/2 New", "Daily"),
        listOf(
            Note("Inbox.md", "1", 30),
            Note("Projects/Ink/Notes.md", "2", 10),
            Note("Projects/Plan 10.md", "3", 50),
            Note("Projects/Plan 9.md", "4", 20),
        ),
    )

    @Test fun aFolderHoldsOnlyItsDirectChildren() {
        assertEquals(listOf("Daily", "Projects"), listing.subfolders(""))
        assertEquals(listOf("Projects/2 New", "Projects/10 Old", "Projects/Ink"), listing.subfolders("Projects"))
        assertEquals(listOf("Plan 9", "Plan 10"), listing.notesIn("Projects").map { it.name })
        assertEquals(listOf("Inbox"), listing.notesIn("").map { it.name })
    }

    @Test fun recentNotesAreTheLastChangedFirst() {
        assertEquals(listOf("Plan 10", "Inbox", "Plan 9", "Notes"), listing.recent().map { it.name })
    }

    @Test fun recentNotesAreLimited() {
        val many = Listing("Vault", emptyList(), (1..40).map { Note("$it.md", "$it", it.toLong()) })
        assertEquals(Listing.RECENT_COUNT, many.recent().size)
        assertEquals("40", many.recent().first().name)
    }

    @Test fun attachmentsAreFoundByPathThenByNearestName() {
        val images = Listing("Vault", emptyList(), emptyList(), listOf(
            Attachment("Attachments/photo.png", "a"),
            Attachment("Projects/Ink/photo.png", "b"),
            Attachment("Projects/Ink/img/plan.jpg", "c"),
        ))
        assertEquals("a", images.attachment("Attachments/photo.png", "Projects/Ink")?.documentId)
        assertEquals("c", images.attachment("img/plan.jpg", "Projects/Ink")?.documentId)
        assertEquals("c", images.attachment("../Ink/img/plan.jpg", "Projects/Ink")?.documentId)
        assertEquals("b", images.attachment("photo.png", "Projects/Ink")?.documentId)
        assertEquals("a", images.attachment("PHOTO.png", "")?.documentId)
        assertEquals(null, images.attachment("gone.png", ""))
    }

    @Test fun notesAreFoundLikeObsidianFindsThem() {
        val vault = Listing("Vault", emptyList(), listOf(
            Note("Plan.md", "root", 1),
            Note("Projects/Plan.md", "projects", 1),
            Note("Projects/Ink/Spec.md", "spec", 1),
        ))
        assertEquals("projects", vault.note("Projects/Plan", "")?.documentId)
        assertEquals("root", vault.note("Plan", "")?.documentId)
        assertEquals("root", vault.note("Plan", "Projects/Ink")?.documentId)
        assertEquals("projects", vault.copy(notes = vault.notes.drop(1)).note("Plan", "Projects/Ink")?.documentId)
        assertEquals("spec", vault.note("spec.md", "")?.documentId)
        assertEquals("spec", vault.note("Ink/Spec", "Projects")?.documentId)
        assertEquals(null, vault.note("Gone", ""))
    }

    @Test fun aLinkedNameIsANoteFirstAndOtherwiseAFile() {
        val vault = Listing("Vault", emptyList(), listOf(Note("Manual.md", "note", 1)), listOf(Attachment("Docs/Manual.pdf", "pdf"), Attachment("Manual", "bare")))
        assertEquals("note", vault.linked("Manual", "")?.documentId)
        assertEquals("pdf", vault.linked("Manual.pdf", "")?.documentId)
        assertEquals(null, vault.linked("Other.pdf", ""))
    }

    @Test fun theRootAndListedFoldersExist() {
        assertTrue(listing.hasFolder(""))
        assertTrue(listing.hasFolder("Projects/Ink"))
        assertFalse(listing.hasFolder("Gone"))
    }
}
