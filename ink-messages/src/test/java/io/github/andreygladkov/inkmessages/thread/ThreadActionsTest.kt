package io.github.andreygladkov.inkmessages.thread

import io.github.andreygladkov.ink.letQuestionBeRead
import io.github.andreygladkov.ink.ui.BubbleView
import android.app.Application
import android.content.ClipboardManager
import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import android.provider.ContactsContract
import android.view.MotionEvent
import android.view.View
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.openMenu
import io.github.andreygladkov.ink.ui.InkActionMenu
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkmessages.TestData
import io.github.andreygladkov.inkmessages.TestData.INBOX
import io.github.andreygladkov.inkmessages.TestData.SENT
import io.github.andreygladkov.inkmessages.TestData.context
import io.github.andreygladkov.inkmessages.compose.ComposeActivity
import io.github.andreygladkov.inkmessages.contacts.Blocking
import io.github.andreygladkov.inkmessages.contacts.ContactDirectory
import io.github.andreygladkov.inkmessages.conversations.ConversationRepository
import io.github.andreygladkov.inkmessages.data.FakeBlockedNumberProvider
import io.github.andreygladkov.inkmessages.data.FakePhoneLookupProvider
import io.github.andreygladkov.inkmessages.data.FakeTelephonyProvider
import io.github.andreygladkov.inkmessages.data.TelephonyStore
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
class ThreadActionsTest {
    private val now = System.currentTimeMillis()
    private var thread = 0L
    private var question = 0L

    @Before fun setUp() {
        TestData.installProviders()
        thread = FakeTelephonyProvider.thread(NUMBER)
        FakeTelephonyProvider.sms(thread, "Привет", now - 60_000, INBOX)
        FakeTelephonyProvider.sms(thread, "Привет, как дела?", now - 50_000, SENT)
        question = FakeTelephonyProvider.sms(thread, "Придёшь сегодня?", now - 40_000, INBOX)
    }

    @Test fun callOpensTheDialerWithTheNumber() {
        val activity = open()
        button(activity, description = "Позвонить").performClick()
        val dial = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, dial.action)
        assertEquals("tel", dial.data!!.scheme)
        assertEquals(NUMBER, dial.data!!.schemeSpecificPart)
    }

    @Test fun callStandsAtTheStartOfThePageRowAndTheMenuAtItsEnd() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        val call = button(activity, description = "Позвонить")
        val title = title(activity)
        assertTrue(call.isShown && menu(activity).isShown)
        assertTrue(call.screenLeft() < menu(activity).screenLeft())
        assertTrue(call.screenTop() > title.screenTop() + title.height)
        select(activity, "Придёшь сегодня?")
        assertFalse(call.isShown)
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertTrue(call.isShown && menu(activity).isShown)
    }

    @Test fun aSenderWithoutANumberCannotBeCalled() {
        thread = FakeTelephonyProvider.thread("Kaspi")
        repeat(3) { FakeTelephonyProvider.sms(thread, "Код $it", now - it * 1000, INBOX) }
        assertFalse(button(open(), description = "Позвонить").isShown)
    }

    @Test fun aShortConversationStartsAtTheTop() {
        val activity = open()
        val list = contentRoot(activity).find<InkPagedList>().single()
        val rows = bubbleRows(activity)
        assertTrue(rows.first().screenTop() - list.screenTop() < list.height / 4)
        assertTrue(rows.last().screenTop() + rows.last().height < list.screenTop() + list.height / 2)
    }

    @Test fun theNameOfASavedContactOpensItsCard() {
        FakePhoneLookupProvider.add(NUMBER, "Мама", starred = true)
        val activity = open()
        title(activity).performClick()
        val view = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, view.action)
        assertEquals(ContactsContract.AUTHORITY, view.data!!.authority)
        assertTrue(view.data!!.pathSegments.containsAll(listOf("lookup", "lookup-1")), view.data.toString())
    }

    @Test fun anUnsavedNumberOffersToAddIt() {
        val activity = open()
        title(activity).performClick()
        val insert = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_INSERT, insert.action)
        assertEquals(NUMBER, insert.getStringExtra(ContactsContract.Intents.Insert.PHONE))
    }

    @Test fun markingUnreadFlagsTheLatestIncomingMessageAndLeaves() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        idleUntil { FakeTelephonyProvider.sms.all { it["read"] == 1 } }
        menuItem(activity, "Непрочитано").performClick()
        idleUntil { row(question)["read"] == 0 }
        assertTrue(activity.isFinishing)
    }

    @Test fun blockingHidesTheConversationAndUnblockingIsOffered() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        menuItem(activity, "Заблокировать").performClick()
        idleUntil { FakeBlockedNumberProvider.numbers == listOf(NUMBER) }
        assertTrue(activity.isFinishing)
        val repository = ConversationRepository(TelephonyStore(context.contentResolver), ContactDirectory(context.contentResolver), Blocking(context)::isBlocked)
        assertTrue(repository.load().none { it.threadId == thread })

        val again = open()
        menuItem(again, "Разблокировать").performClick()
        idleUntil { FakeBlockedNumberProvider.numbers.isEmpty() }
        assertTrue(menuItem(again, "Заблокировать").isEnabled)
    }

    @Test fun deletingTheConversationTakesASecondTap() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        val delete = menuItem(activity, "Удалить переписку")
        delete.performClick()
        assertEquals("Точно удалить?", delete.text.toString())
        assertEquals(3, FakeTelephonyProvider.sms.size)
        letQuestionBeRead()
        delete.performClick()
        idleUntil { FakeTelephonyProvider.sms.isEmpty() }
        assertTrue(activity.isFinishing)
    }

    @Test fun longPressPutsCopyAtTheStartOfThePageRowAndForwardWithDeleteAtItsEnd() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        val row = select(activity, "Придёшь сегодня?")
        assertTrue(row.isHighlighted)
        assertFalse(contentRoot(activity).find<ComposeBar>().single().isShown)
        val copy = button(activity, description = "Копировать")
        assertTrue(copy.screenLeft() < menu(activity).screenLeft())
        assertEquals(copy.screenTop(), menu(activity).screenTop())
        assertEquals(listOf("Переслать", "Удалить"), contentRoot(activity).openMenu().map { it.text.toString() })
        assertTrue(contentRoot(activity).find<InkButton>().none { it.text.toString() == "Отмена" })
    }

    @Test fun leavingTheSelectionGivesBackTheActionsOfTheConversation() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        select(activity, "Придёшь сегодня?")
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertTrue("Удалить переписку" in contentRoot(activity).openMenu().map { it.text.toString() })
        assertTrue(contentRoot(activity).find<InkButton>().none { it.contentDescription == "Копировать" })
    }

    @Test fun aGroupSaysThatItCannotBeRepliedTo() {
        TestData.makeDefaultSmsApp()
        val note = "Отвечать в групповую переписку нельзя"
        val alone = open()
        assertTrue(contentRoot(alone).find<InkTextView>().none { it.isShown && it.text.toString() == note })
        val group = FakeTelephonyProvider.thread(NUMBER, "+79004445566")
        FakeTelephonyProvider.sms(group, "Всем привет", now, INBOX)
        val activity = Robolectric.buildActivity(ThreadActivity::class.java, ThreadActivity.intent(context, group)).setup().get()
        idleUntil { contentRoot(activity).find<InkTextView>().any { it.isShown && it.text.toString() == note } }
        assertFalse(contentRoot(activity).find<ComposeBar>().single().isShown)
    }

    @Test fun aTapAnywhereButOnTheActionsLeavesTheSelection() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        val row = select(activity, "Придёшь сегодня?")
        tapAt(activity, bubbleRow(activity, "Привет").let { it.screenLeft() + 1f to it.screenTop() + 1f })
        assertFalse(row.isHighlighted)
        assertTrue(contentRoot(activity).find<ComposeBar>().single().isShown)
        assertTrue(contentRoot(activity).find<InkButton>().none { it.contentDescription == "Копировать" })
    }

    @Test fun aTapOnAnActionDoesNotLeaveTheSelectionFirst() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        select(activity, "Придёшь сегодня?")
        val menu = menu(activity)
        tapAt(activity, menu.screenLeft() + menu.width / 2f to menu.screenTop() + menu.height / 2f)
        assertTrue(menu.isSelected)
        assertTrue(bubbleRow(activity, "Придёшь сегодня?").isHighlighted)
    }

    @Test fun copyPutsTheTextOnTheClipboard() {
        val activity = open()
        select(activity, "Придёшь сегодня?")
        button(activity, description = "Копировать").performClick()
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip!!
        assertEquals("Придёшь сегодня?", clip.getItemAt(0).text.toString())
    }

    @Test fun forwardOpensComposeWithTheText() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        select(activity, "Придёшь сегодня?")
        menuItem(activity, "Переслать").performClick()
        val compose = shadowOf(activity).nextStartedActivity
        assertEquals(ComposeActivity::class.java.name, compose.component!!.className)
        assertEquals("Придёшь сегодня?", ComposeActivity.bodyOf(compose))
    }

    @Test fun deletingAMessageTakesASecondTap() {
        TestData.makeDefaultSmsApp()
        val activity = open()
        select(activity, "Придёшь сегодня?")
        val delete = menuItem(activity, "Удалить")
        delete.performClick()
        assertEquals("Удалить?", delete.text.toString())
        letQuestionBeRead()
        delete.performClick()
        idleUntil { FakeTelephonyProvider.sms.none { it["_id"] == question } }
        idleUntil {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
            bubbleRows(activity).none { it.find<BubbleView>().any { bubble -> bubble.text.toString() == "Придёшь сегодня?" } }
        }
        assertEquals(2, FakeTelephonyProvider.sms.size)
    }

    @Test fun withoutTheSmsRoleOnlyCopyingIsPossible() {
        val activity = open()
        assertFalse(menu(activity).isShown)
        select(activity, "Придёшь сегодня?")
        assertTrue(button(activity, description = "Копировать").isEnabled)
        assertFalse(menu(activity).isShown)
    }

    private fun open(): ThreadActivity {
        val activity = Robolectric.buildActivity(ThreadActivity::class.java, ThreadActivity.intent(context, thread)).setup().get()
        idleUntil { bubbleRows(activity).size == 3 }
        return activity
    }

    private fun bubbleRows(activity: ThreadActivity) = contentRoot(activity).find<BubbleRow>()

    private fun title(activity: ThreadActivity) = contentRoot(activity).find<InkTextView>().first { it.isBold && it.hasOnClickListeners() }

    private fun bubbleRow(activity: ThreadActivity, text: String) =
        bubbleRows(activity).single { row -> row.find<BubbleView>().any { it.text.toString() == text } }

    private fun menu(activity: ThreadActivity) = contentRoot(activity).find<InkActionMenu>().single()

    private fun menuItem(activity: ThreadActivity, label: String) = contentRoot(activity).menuItem(label)

    private fun button(activity: ThreadActivity, text: String? = null, description: String? = null): InkButton =
        contentRoot(activity).find<InkButton>().single { (text == null || it.text.toString() == text) && (description == null || it.contentDescription == description) }

    private fun select(activity: ThreadActivity, text: String) = bubbleRow(activity, text).also {
        it.performLongClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun View.screenLeft() = IntArray(2).also(::getLocationOnScreen)[0]

    private fun View.screenTop() = IntArray(2).also(::getLocationOnScreen)[1]

    private fun tapAt(activity: ThreadActivity, at: Pair<Float, Float>) {
        val time = SystemClock.uptimeMillis()
        activity.dispatchTouchEvent(MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, at.first, at.second, 0))
        activity.dispatchTouchEvent(MotionEvent.obtain(time, time + 50, MotionEvent.ACTION_UP, at.first, at.second, 0))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun row(id: Long) = FakeTelephonyProvider.sms.single { it["_id"] == id }

    private companion object {
        const val NUMBER = "+79001112233"
    }
}
