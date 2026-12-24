package io.github.andreygladkov.inkmessages

import android.app.role.RoleManager
import android.os.Looper
import android.provider.Telephony
import android.provider.Telephony.Sms.MESSAGE_TYPE_INBOX as INBOX
import android.provider.Telephony.Sms.MESSAGE_TYPE_SENT as SENT
import android.view.View
import android.view.ViewGroup
import androidx.core.content.edit
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmessages.TestData.context
import io.github.andreygladkov.inkmessages.conversations.ConversationListScreen
import io.github.andreygladkov.inkmessages.conversations.ConversationRow
import io.github.andreygladkov.inkmessages.data.FakePhoneLookupProvider
import io.github.andreygladkov.inkmessages.data.FakeTelephonyProvider
import io.github.andreygladkov.inkmessages.sms.Drafts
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class ConversationPickingTest {
    private val now = System.currentTimeMillis()
    private var motherThread = 0L

    @Before fun setUp() {
        TestData.installProviders()
        FakePhoneLookupProvider.add("+79001112233", "Мама", starred = true)
        FakePhoneLookupProvider.add("+79004445566", "Петя")
        motherThread = FakeTelephonyProvider.thread("+79001112233")
        FakeTelephonyProvider.sms(motherThread, "Позвони мне", now - 60_000, INBOX)
        FakeTelephonyProvider.sms(FakeTelephonyProvider.thread("+79004445566"), "Буду в 7", now - 3_600_000, SENT)
        FakeTelephonyProvider.sms(FakeTelephonyProvider.thread("Kaspi"), "Код 1234", now - 7_200_000, INBOX)
    }

    @Test fun aLongPressPicksTheConversationAndASecondTapOnDeleteRemovesIt() {
        TestData.makeDefaultSmsApp()
        Drafts(context.inkPrefs()).set(motherThread, "Скоро буду")
        val activity = open()
        val root = contentRoot(activity)
        row(activity, "Мама").performLongClick()
        assertEquals("Выбрано: 1", title(root))
        assertEquals(listOf(true, false, false), rows(activity).map { it.picked })
        assertPureBlackAndWhite(render(root))
        val delete = shown(root).single { it.contentDescription == "Удалить" }
        delete.performClick()
        assertEquals("Удалить 1?", delete.text.toString())
        assertTrue(delete.isSelected)
        assertEquals("Выбрано: 1", title(root))
        delete.performClick()
        assertEquals(listOf("Петя", "Kaspi"), titles(activity))
        awaitReload { FakeTelephonyProvider.sms.none { it["thread_id"] == motherThread } }
        assertEquals(listOf("Петя", "Kaspi"), titles(activity))
        assertNull(ShadowToast.getTextOfLatestToast())
        assertEquals("", Drafts(context.inkPrefs()).get(motherThread))
        assertTrue(rows(activity).all { it.picked == null })
        assertNull(titleOrNull(root))
    }

    @Test fun thePickingBarTakesThePlaceOfTheTabsAndTheListKeepsItsHeight() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val list = visibleScreen(root)
        val height = list.height
        row(activity, "Мама").performLongClick()
        render(root)
        assertEquals(height, list.height)
        assertTrue(top(shown(root).single { it.contentDescription == "Удалить" }) >= top(list) + list.height)
        assertFalse(tabBar(activity).isShown)
        assertTrue(shown(root).none { it.contentDescription in setOf("Написать", "Поиск") }, "the row of the list still acts while picking")
    }

    @Test fun pickingAllInACategoryDeletesOnlyItsConversations() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        val root = contentRoot(activity)
        tabBar(activity).select(Category.CONTACTS)
        idleUntil { titles(activity) == listOf("Мама", "Петя") }
        row(activity, "Петя").performLongClick()
        shown(root).single { it.contentDescription == "Выбрать все" }.performClick()
        assertEquals("Выбрано: 2", title(root))
        val delete = shown(root).single { it.contentDescription == "Удалить" }
        delete.performClick()
        delete.performClick()
        tabBar(activity).select(Category.ALL)
        awaitReload { titles(activity) == listOf("Kaspi") }
    }

    @Test fun whilePickingATapPicksTheConversationInsteadOfOpeningIt() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        val root = contentRoot(activity)
        row(activity, "Мама").performLongClick()
        row(activity, "Kaspi").performClick()
        row(activity, "Мама").performClick()
        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals("Выбрано: 1", title(root))
        assertEquals(listOf(false, false, true), rows(activity).map { it.picked })
    }

    @Suppress("DEPRECATION")
    @Test fun backAndAnotherCategoryEndPickingWithoutDeleting() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        val root = contentRoot(activity)
        row(activity, "Мама").performLongClick()
        activity.onBackPressed()
        assertFalse(activity.isFinishing)
        assertNull(titleOrNull(root))
        assertTrue(rows(activity).all { it.picked == null })
        row(activity, "Мама").performLongClick()
        tabBar(activity).select(Category.OTHER)
        tabBar(activity).select(Category.ALL)
        assertNull(titleOrNull(root))
        assertTrue(rows(activity).all { it.picked == null })
        assertEquals(3, FakeTelephonyProvider.sms.size)
    }

    @Test fun noOtherCategoryKeepsCheckBoxesAfterANewMessageArrivesWhilePicking() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        row(activity, "Мама").performLongClick()
        FakeTelephonyProvider.sms(motherThread, "Ты скоро?", now, INBOX)
        context.contentResolver.notifyChange(Telephony.Sms.CONTENT_URI, null)
        awaitReload { rows(activity).first().preview.text.toString() == "Ты скоро?" }
        tabBar(activity).select(Category.CONTACTS)
        assertTrue(rows(activity).all { it.picked == null })
    }

    @Test fun conversationsThatCouldNotBeDeletedAreReported() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        val root = contentRoot(activity)
        row(activity, "Мама").performLongClick()
        shadowOf(context.getSystemService(RoleManager::class.java)).removeHeldRole(RoleManager.ROLE_SMS)
        val delete = shown(root).single { it.contentDescription == "Удалить" }
        delete.performClick()
        delete.performClick()
        idleUntil { ShadowToast.getTextOfLatestToast() != null }
        assertEquals("Не удалось удалить: 1", ShadowToast.getTextOfLatestToast())
        assertEquals(3, FakeTelephonyProvider.sms.size)
        awaitReload { "Мама" in titles(activity) }
    }

    @Test fun withoutTheSmsRoleALongPressAsksForIt() {
        val activity = open()
        row(activity, "Мама").performLongClick()
        assertNotNull(shadowOf(activity).nextStartedActivityForResult)
        assertNull(titleOrNull(contentRoot(activity)))
        assertTrue(rows(activity).all { it.picked == null })
    }

    private fun open(): MainActivity {
        context.inkPrefs().edit { putString(StartCategory.PREF, Category.ALL.name) }
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        idleUntil { rows(activity).isNotEmpty() }
        return activity
    }

    private fun awaitReload(condition: () -> Boolean) = idleUntil {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        condition()
    }

    private fun tabBar(activity: MainActivity) = contentRoot(activity).find<InkTabBar<Category>>().single()

    private fun visibleScreen(root: ViewGroup) = root.find<ConversationListScreen>().single { it.visibility == View.VISIBLE }

    private fun rows(activity: MainActivity) = visibleScreen(contentRoot(activity)).find<ConversationRow>()

    private fun titles(activity: MainActivity) = rows(activity).map { it.title.text.toString() }

    private fun row(activity: MainActivity, title: String) = rows(activity).single { it.title.text.toString() == title }

    private fun top(view: View) = IntArray(2).also(view::getLocationInWindow)[1]

    private fun shown(root: View) = root.find<InkButton>().filter { it.isShown }

    private fun titleOrNull(root: View) = root.find<InkTextView>().filter { it.isShown && it !is InkButton }
        .map { it.text.toString() }.firstOrNull { it.startsWith("Выбрано") || it.startsWith("Удалить") }

    private fun title(root: View) = titleOrNull(root)!!
}
