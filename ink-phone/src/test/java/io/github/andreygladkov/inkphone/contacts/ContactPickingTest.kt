package io.github.andreygladkov.inkphone.contacts

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Looper
import android.provider.ContactsContract
import android.view.View
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkphone.MainActivity
import io.github.andreygladkov.inkphone.R
import io.github.andreygladkov.inkphone.Tab
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class ContactPickingTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        FakeContactsProvider.reset()
        listOf("Анна", "Борис", "Вера").forEachIndexed { i, name ->
            FakeContactsProvider.addContact(i + 1L, name, phones = listOf("+770100000$i"))
        }
        Robolectric.setupContentProvider(FakeContactsProvider::class.java, ContactsContract.AUTHORITY)
        context.inkPrefs().edit { putString("last_tab", Tab.CONTACTS.name) }
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
    }

    @Test fun aLongPressPicksTheContactAndASecondTapOnDeleteRemovesIt() {
        val activity = launch()
        val root = contentRoot(activity)
        name(root, "Борис").performLongClick()
        assertEquals("Выбрано: 1", title(root))
        assertEquals(listOf(false, true, false), checks(root))
        assertFalse(searchHint(root).isShown)
        assertPureBlackAndWhite(render(root))
        val delete = shown(root).single { it.contentDescription == "Удалить" }
        delete.performClick()
        assertEquals("Удалить 1?", delete.text.toString())
        assertTrue(delete.isSelected)
        assertEquals("Выбрано: 1", title(root))
        delete.performClick()
        assertEquals(listOf("Анна", "Вера"), names(root))
        awaitReload { FakeContactsProvider.contacts.size == 2 && names(root) == listOf("Анна", "Вера") }
        assertNull(ShadowToast.getTextOfLatestToast())
        assertNull(titleOrNull(root))
        assertTrue(checks(root).isEmpty())
    }

    @Test fun selectingAllDeletesEveryShownContact() {
        val activity = launch()
        val root = contentRoot(activity)
        name(root, "Анна").performLongClick()
        shown(root).single { it.contentDescription == "Выбрать все" }.performClick()
        assertEquals("Выбрано: 3", title(root))
        val delete = shown(root).single { it.contentDescription == "Удалить" }
        delete.performClick()
        delete.performClick()
        awaitReload { FakeContactsProvider.contacts.isEmpty() && root.find<InkTextView>().any { it.isShown && it.text.toString() == context.getString(R.string.contacts_empty) } }
    }

    @Test fun contactsTheProviderKeepsAreReported() {
        FakeContactsProvider.refusedDeletes += 2L
        val activity = launch()
        val root = contentRoot(activity)
        name(root, "Анна").performLongClick()
        name(root, "Борис").performClick()
        val delete = shown(root).single { it.contentDescription == "Удалить" }
        delete.performClick()
        delete.performClick()
        awaitReload { names(root) == listOf("Борис", "Вера") }
        assertEquals("Не удалось удалить: 1", ShadowToast.getTextOfLatestToast())
    }

    @Test fun whilePickingATapPicksTheContactInsteadOfOpeningIt() {
        val activity = launch()
        val root = contentRoot(activity)
        name(root, "Анна").performLongClick()
        name(root, "Вера").performClick()
        name(root, "Анна").performClick()
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(listOf(false, false, true), checks(root))
    }

    @Suppress("DEPRECATION")
    @Test fun backAndAnotherTabEndPickingWithoutDeleting() {
        val activity = launch()
        val root = contentRoot(activity)
        name(root, "Анна").performLongClick()
        activity.onBackPressed()
        assertFalse(activity.isFinishing)
        assertNull(titleOrNull(root))
        assertTrue(checks(root).isEmpty())
        name(root, "Анна").performLongClick()
        val tabs = root.find<InkTabBar<Tab>>().single()
        tabs.select(Tab.CALL_LOG)
        tabs.select(Tab.CONTACTS)
        assertNull(titleOrNull(root))
        assertEquals(3, FakeContactsProvider.contacts.size)
    }

    @Test fun withoutWriteAccessALongPressAsksForIt() {
        shadowOf(context as Application).denyPermissions(Manifest.permission.WRITE_CONTACTS)
        val activity = launch()
        val root = contentRoot(activity)
        name(root, "Анна").performLongClick()
        val request = shadowOf(activity).lastRequestedPermission
        assertTrue(Manifest.permission.WRITE_CONTACTS in request.requestedPermissions)
        assertNull(titleOrNull(root))
    }

    private fun launch(): Activity {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { names(contentRoot(activity)).size == 3 }
        return activity
    }

    private fun awaitReload(condition: () -> Boolean) = idleUntil {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        condition()
    }

    private fun list(root: View) = root.find<InkPagedList>().single { it.isShown }

    private fun names(root: View) = list(root).find<InkButton>().map { it.text.toString() }.filter { it.isNotEmpty() }

    private fun name(root: View, text: String) = list(root).find<InkButton>().single { it.text.toString() == text }

    private fun checks(root: View) = list(root).find<InkButton>()
        .filter { it.icon == R.drawable.ic_check_box || it.icon == R.drawable.ic_check_box_blank }
        .map { it.icon == R.drawable.ic_check_box }

    private fun shown(root: View) = root.find<InkButton>().filter { it.isShown }

    private fun searchHint(root: View) = root.find<InkEditText>().single()

    private fun titleOrNull(root: View) = root.find<InkTextView>().filter { it.isShown && it !is InkButton }
        .map { it.text.toString() }.firstOrNull { it.startsWith("Выбрано") || it.startsWith("Удалить") }

    private fun title(root: View) = titleOrNull(root)!!
}
