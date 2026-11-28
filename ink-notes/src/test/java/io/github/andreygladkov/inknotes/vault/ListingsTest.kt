package io.github.andreygladkov.inknotes.vault

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.idleUntil
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

@RunWith(RobolectricTestRunner::class)
class ListingsTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun refreshesAskedWhileAWalkIsPendingShareItsListing() {
        val vault = TestVault(temp.root)
        vault.write("Inbox.md")
        vault.choose(context)
        val tree = vault.treeOf(context)
        val results = mutableListOf<Listing?>()
        Listings.refresh(tree) { results += it }
        Listings.refresh(tree) { results += it }
        idleUntil { results.size == 2 }
        assertSame(results[0], results[1])
        assertEquals(listOf("Inbox.md"), results[0]!!.notes.map { it.path })
        assertSame(results[0], Listings.cached(tree))
    }

    @Test fun aVaultWithoutAccessGivesNoListing() {
        val vault = TestVault(temp.root)
        val results = mutableListOf<Listing?>()
        Listings.refresh(vault.treeOf(context)) { results += it }
        idleUntil { results.isNotEmpty() }
        assertNull(results.single())
    }
}
