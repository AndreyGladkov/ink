package io.github.andreygladkov.inkphone.calllog

import android.Manifest
import android.app.Application
import android.content.Context
import android.provider.CallLog
import android.provider.CallLog.Calls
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
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkphone.MainActivity
import io.github.andreygladkov.inkphone.R
import io.github.andreygladkov.inkphone.Tab
import io.github.andreygladkov.inkphone.contacts.FakeContactsProvider
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class CallLogScreenTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val now = System.currentTimeMillis()

    @Before fun setUp() {
        FakeCallLogProvider.reset()
        FakeContactsProvider.reset()
        FakeCallLogProvider.add("+77011112233", Calls.MISSED_TYPE, now - 60_000, name = "Мама", unread = true)
        FakeCallLogProvider.add("+77011112233", Calls.MISSED_TYPE, now - 120_000, name = "Мама", unread = true)
        FakeCallLogProvider.add("+77020000000", Calls.OUTGOING_TYPE, now - 3_600_000, duration = 125)
        FakeCallLogProvider.add("", Calls.INCOMING_TYPE, now - 7_200_000)
        Robolectric.setupContentProvider(FakeCallLogProvider::class.java, CallLog.AUTHORITY)
        Robolectric.setupContentProvider(FakeContactsProvider::class.java, ContactsContract.AUTHORITY)
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)
    }

    @Test fun groupsRepeatedMissedCallsAndRendersBlackAndWhite() {
        val root = openCallLog()
        val list = root.find<InkPagedList>().single { it.isShown }
        idleUntil { rows(list).isNotEmpty() }
        val rows = rows(list)
        assertTrue(rows[0].startsWith("Мама (2)\nпропущ."), rows.toString())
        assertTrue(rows[1].startsWith("+7 702 000 0000\nисх"), rows.toString())
        assertTrue(rows[2].startsWith("Неизвестный номер\nвх"), rows.toString())
        val density = context.resources.displayMetrics.density
        listOf("SMS", "Вызов").forEach { action ->
            val buttons = list.find<InkButton>().filter { it.contentDescription == action }
            assertEquals(2, buttons.count { it.text.isEmpty() && !it.isBordered }, action)
            buttons.forEach { assertTrue(it.width >= 56 * density && it.height >= 56 * density, "$action target ${it.width}x${it.height}px") }
        }
        assertTrue(!list.find<InkButton>().single { it.text.toString().startsWith("Неизвестный номер") }.isClickable)
        assertPureBlackAndWhite(render(root))
    }

    @Test fun missedFilterShowsOnlyMissed() {
        val root = openCallLog()
        val list = root.find<InkPagedList>().single { it.isShown }
        idleUntil { rows(list).isNotEmpty() }
        val all = shownButtons(root).single { it.contentDescription == "Все" }
        val missed = shownButtons(root).single { it.contentDescription == "Пропущенные" }
        assertTrue(all.isSelected && !missed.isSelected)
        missed.performClick()
        assertEquals(1, rows(list).size)
        assertTrue(missed.isSelected && !all.isSelected)
        assertPureBlackAndWhite(render(root))
        all.performClick()
        assertEquals(3, rows(list).size)
        assertTrue(all.isSelected && !missed.isSelected)
    }

    @Test fun openingLogMarksMissedCallsReadAndClearsBadge() {
        context.inkPrefs().edit { putString("last_tab", Tab.DIALER.name) }
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val tabs = contentRoot(activity).find<InkTabBar<Tab>>().single()
        val logTab = tabs.find<InkButton>()[Tab.CALL_LOG.ordinal]
        idleUntil { logTab.badge == "2" && contentRoot(activity).find<InkPagedList>().any { rows(it).isNotEmpty() } }
        assertTrue(FakeCallLogProvider.calls.count { it[Calls.NEW] == 1 } == 2, "prepared log must not mark calls read")
        tabs.select(Tab.CALL_LOG)
        idleUntil { FakeCallLogProvider.calls.none { it[Calls.NEW] == 1 } && logTab.text.toString() == "Журнал" }
        assertEquals(null, logTab.badge)
        assertTrue(FakeCallLogProvider.calls.none { it[Calls.NEW] == 1 })
    }

    @Test fun returningToLogKeepsItsPagesWhenNothingChanged() {
        context.inkPrefs().edit { putString("last_tab", Tab.CALL_LOG.name) }
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = contentRoot(activity)
        val list = root.find<InkPagedList>().single { it.isShown }
        idleUntil { rows(list).isNotEmpty() }
        val firstRow = list.find<InkButton>().first { "\n" in it.text.toString() }
        val tabs = root.find<InkTabBar<Tab>>().single()
        tabs.select(Tab.CONTACTS)
        tabs.select(Tab.CALL_LOG)
        idleUntil { FakeCallLogProvider.calls.none { it[Calls.NEW] == 1 } }
        Thread.sleep(700)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(firstRow === list.find<InkButton>().first { "\n" in it.text.toString() }, "list was rebuilt")
    }

    @Test fun aLongPressPicksTheRowAndASecondTapOnDeleteRemovesEveryCallInIt() {
        val activity = open()
        val root = contentRoot(activity)
        val list = root.find<InkPagedList>().single { it.isShown }
        idleUntil { rows(list).isNotEmpty() }
        row(list, "Мама (2)").performLongClick()
        assertEquals("Выбрано: 1", shownTexts(root).single { it.startsWith("Выбрано") })
        assertTrue(shownButtons(root).none { it.contentDescription == "SMS" || it.contentDescription == "Вызов" })
        assertTrue(shownButtons(root).none { it.contentDescription == "Все" })
        assertEquals(listOf(true, false, false), listOf("Мама", "+7 702 000 0000", "Неизвестный номер").map { box(root, it).icon == R.drawable.ic_check_box })
        assertFalse(root.find<InkTabBar<Tab>>().single().isShown)
        assertPureBlackAndWhite(render(root))
        val delete = shownButtons(root).single { it.contentDescription == "Удалить" }
        delete.performClick()
        assertEquals("Удалить 1?", delete.text.toString())
        assertTrue(delete.isSelected)
        assertEquals("Выбрано: 1", shownTexts(root).single { it.startsWith("Выбрано") })
        assertEquals(4, FakeCallLogProvider.calls.size)
        row(list, "+7 702 000 0000").performClick()
        assertEquals("Выбрано: 2", shownTexts(root).single { it.startsWith("Выбрано") })
        row(list, "+7 702 000 0000").performClick()
        delete.performClick()
        delete.performClick()
        assertEquals(2, rows(list).size)
        idleUntil { FakeCallLogProvider.calls.size == 2 }
        assertEquals(listOf(3L, 4L), FakeCallLogProvider.calls.map { it[Calls._ID] })
        assertTrue(shownButtons(root).any { it.contentDescription == "Все" })
        assertTrue(shownButtons(root).any { it.contentDescription == "Вызов" })
    }

    @Test fun selectingAllEmptiesTheLog() {
        val activity = open()
        val root = contentRoot(activity)
        val list = root.find<InkPagedList>().single { it.isShown }
        idleUntil { rows(list).isNotEmpty() }
        assertTrue(shownButtons(root).none { it.contentDescription == "Удалить" })
        row(list, "Мама (2)").performLongClick()
        row(list, "Мама (2)").performClick()
        assertEquals("Выбрано: 0", shownTexts(root).single { it.startsWith("Выбрано") })
        val delete = shownButtons(root).single { it.contentDescription == "Удалить" }
        assertFalse(delete.isEnabled)
        shownButtons(root).single { it.contentDescription == "Выбрать все" }.performClick()
        assertEquals("Выбрано: 3", shownTexts(root).single { it.startsWith("Выбрано") })
        assertTrue(shownButtons(root).any { it.contentDescription == "Снять выбор" })
        delete.performClick()
        delete.performClick()
        idleUntil { FakeCallLogProvider.calls.isEmpty() && shownTexts(root).contains("Звонков нет") }
        assertTrue(shownButtons(root).any { it.contentDescription == "Все" })
    }

    @Test fun whilePickingATapOnARowPicksItInsteadOfOpeningTheContact() {
        val activity = open()
        val root = contentRoot(activity)
        val list = root.find<InkPagedList>().single { it.isShown }
        idleUntil { rows(list).isNotEmpty() }
        row(list, "Мама (2)").performLongClick()
        row(list, "+7 702 000 0000").performClick()
        row(list, "Неизвестный номер").performClick()
        row(list, "Мама (2)").performClick()
        assertEquals(null, shadowOf(activity).nextStartedActivity)
        assertEquals("Выбрано: 2", shownTexts(root).single { it.startsWith("Выбрано") })
        assertEquals(listOf(false, true, true), listOf("Мама", "+7 702 000 0000", "Неизвестный номер").map { box(root, it).icon == R.drawable.ic_check_box })
    }

    @Test fun backAndAnotherTabEndPickingWithoutDeleting() {
        val activity = open()
        val root = contentRoot(activity)
        val list = root.find<InkPagedList>().single { it.isShown }
        idleUntil { rows(list).isNotEmpty() }
        row(list, "Мама (2)").performLongClick()
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertFalse(activity.isFinishing)
        assertTrue(shownButtons(root).any { it.contentDescription == "Все" })
        row(list, "Мама (2)").performLongClick()
        val tabs = root.find<InkTabBar<Tab>>().single()
        tabs.select(Tab.CONTACTS)
        tabs.select(Tab.CALL_LOG)
        assertTrue(shownButtons(root).any { it.contentDescription == "Все" })
        assertTrue(shownTexts(root).none { it.startsWith("Выбрано") })
        assertEquals(4, FakeCallLogProvider.calls.size)
    }

    @Test fun pickingWithoutLeaveToChangeTheLogAsksForIt() {
        shadowOf(context as Application).denyPermissions(Manifest.permission.WRITE_CALL_LOG)
        val activity = open()
        val root = contentRoot(activity)
        val list = root.find<InkPagedList>().single { it.isShown }
        idleUntil { rows(list).isNotEmpty() }
        row(list, "Мама (2)").performLongClick()
        assertTrue(Manifest.permission.WRITE_CALL_LOG in shadowOf(activity).lastRequestedPermission.requestedPermissions)
        assertTrue(shownTexts(root).none { it.startsWith("Выбрано") })
    }

    private fun open(): MainActivity {
        context.inkPrefs().edit { putString("last_tab", Tab.CALL_LOG.name) }
        return Robolectric.buildActivity(MainActivity::class.java).setup().get()
    }

    private fun row(list: InkPagedList, title: String) = list.find<InkButton>().single { it.text.toString().startsWith("$title\n") }

    private fun box(root: View, title: String) = shownButtons(root).single { it.contentDescription == title }

    private fun shownButtons(root: View) = root.find<InkButton>().filter { it.isShown }

    private fun shownTexts(root: View) = root.find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun openCallLog(): View {
        context.inkPrefs().edit { putString("last_tab", Tab.CALL_LOG.name) }
        return contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
    }

    private fun rows(list: InkPagedList) = list.find<InkButton>().map { it.text.toString() }.filter { "\n" in it }

    @Test fun startingOnTheLogMarksMissedCallsRead() {
        context.inkPrefs().edit { putString("last_tab", Tab.CALL_LOG.name) }
        Robolectric.buildActivity(MainActivity::class.java).setup()
        idleUntil { FakeCallLogProvider.calls.none { it[Calls.NEW] == 1 } }
        assertTrue(FakeCallLogProvider.calls.none { it[Calls.NEW] == 1 })
    }
}
