package io.github.andreygladkov.inkphone.call

import android.Manifest
import android.app.Application
import android.content.Context
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.inkphone.contacts.FakeContactsProvider
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class ContactLookupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        FakeContactsProvider.reset()
        FakeContactsProvider.strictLookup = true
        FakeContactsProvider.addContact(1, "Мама", phones = listOf("+7 701 123-45-67"))
        FakeContactsProvider.addContact(2, "Работа", phones = listOf("8 727 250 00 00"))
        Robolectric.setupContentProvider(FakeContactsProvider::class.java, ContactsContract.AUTHORITY)
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CONTACTS)
    }

    @Test fun aNumberWrittenAsTheContactKeepsItIsFound() {
        assertEquals(ContactLookup.Match(1, "Мама"), ContactLookup.find(context, "+77011234567"))
    }

    @Test fun aNumberDialedWithTheTrunkPrefixFindsTheContactSavedInInternationalForm() {
        assertEquals(ContactLookup.Match(1, "Мама"), ContactLookup.find(context, "87011234567"))
    }

    @Test fun aNumberDialedInInternationalFormFindsTheContactSavedWithTheTrunkPrefix() {
        assertEquals(ContactLookup.Match(2, "Работа"), ContactLookup.find(context, "+77272500000"))
    }

    @Test fun aNumberThatOnlySharesItsEndingIsNotTakenForTheContact() {
        assertNull(ContactLookup.find(context, "1234567"))
        assertNull(ContactLookup.find(context, "+77011234568"))
    }

    @Test fun nothingIsLookedUpWithoutTheContactsPermission() {
        shadowOf(context as Application).denyPermissions(Manifest.permission.READ_CONTACTS)
        assertNull(ContactLookup.find(context, "+77011234567"))
    }
}
