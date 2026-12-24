package io.github.andreygladkov.inkphone.contacts

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.os.Looper
import android.os.SystemClock
import android.os.VibratorManager
import android.provider.ContactsContract
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.MotionEvent
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.menuButton
import io.github.andreygladkov.ink.openMenu
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.ink.ui.LetterIndexView
import io.github.andreygladkov.ink.windowLeft
import io.github.andreygladkov.inkphone.MainActivity
import io.github.andreygladkov.inkphone.Tab
import java.time.Duration
import kotlin.math.roundToInt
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
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class ContactsScreenTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val names = listOf(
        "Анна Ахматова", "Борис Пастернак", "Вера Холодная", "Глеб Жеглов", "Дмитрий Менделеев", "Ёлка Новогодняя",
        "Жанна Агузарова", "Зинаида Гиппиус", "Игорь Северянин", "Йоган Штраус", "Константин Циолковский-Длиннофамильный",
        "Лев Толстой", "Марина Цветаева", "Николай Гоголь", "Ольга Берггольц", "Пётр Чайковский", "Роза Сябитова",
        "Сергей Есенин", "Татьяна Ларина", "Ульяна Громова", "Фёдор Достоевский", "Юрий Гагарин", "Яков Перельман",
        "Alan Turing", "Émile Zola", "112",
    )

    @Before fun setUp() {
        FakeContactsProvider.reset()
        names.forEachIndexed { i, name ->
            val alternative = name.split(" ").let { if (it.size == 2) "${it[1]}, ${it[0]}" else name }
            FakeContactsProvider.addContact(i + 1L, name, phones = listOf("+7701000${"%04d".format(i)}"), alternative = alternative)
        }
        FakeContactsProvider.addContact(100, "Без Номера")
        Robolectric.setupContentProvider(FakeContactsProvider::class.java, ContactsContract.AUTHORITY)
        context.inkPrefs().edit { putString("last_tab", Tab.CONTACTS.name) }
    }

    @Test fun asksForPermissionWithoutAccess() {
        val root = contentRoot(launch())
        assertTrue(root.find<InkButton>().any { it.isShown && it.text.toString() == "Разрешить доступ" })
        assertPureBlackAndWhite(render(root))
    }

    @Test fun listsContactsWithPhonesOnPages() {
        grantContacts()
        val root = contentRoot(launch())
        val list = awaitList(root)
        assertPureBlackAndWhite(render(root))
        assertTrue(list.pageCount > 1)
        assertEquals("1 / ${list.pageCount}", pageLabel(root))
        assertEquals("Анна Ахматова", rows(list).first())
        assertTrue("Без Номера" !in allRows(list))
        assertEquals(names.size, allRows(list).size)
    }

    @Test fun tenContactsFitAPageAlsoWhilePicking() {
        grantContactWrites()
        val root = contentRoot(launch())
        val list = awaitList(root)
        render(root)
        assertTrue(rows(list).size >= 10, "${rows(list)}")
        val height = list.height
        list.find<InkButton>().single { it.text.toString() == "Анна Ахматова" }.performLongClick()
        render(root)
        assertTrue(rows(list).size >= 10, "${rows(list)}")
        assertEquals(height, list.height)
        assertTrue(root.find<InkTabBar<*>>().none { it.isShown })
    }

    @Test fun searchOpensFromThePageRowAndClosesThere() {
        grantContacts()
        val root = contentRoot(launch())
        awaitList(root)
        render(root)
        assertTrue(root.find<InkEditText>().none { it.isShown })
        val add = root.find<InkButton>().single { it.isShown && it.contentDescription == "Новый контакт" }
        val open = root.find<InkButton>().single { it.isShown && it.contentDescription == "Поиск" }
        assertTrue(left(add) < left(open))
        open.performClick()
        render(root)
        val search = root.find<InkEditText>().single { it.isShown }
        assertTrue(search.hasFocus())
        val hint = search.hint as Spanned
        assertEquals(InkStyle.SECONDARY_SCALE, hint.getSpans(0, hint.length, RelativeSizeSpan::class.java).single().sizeChange)
        val close = root.menuButton("Закрыть поиск")
        assertTrue(left(add) < left(close))
        assertPureBlackAndWhite(render(root))
        search.setText("лев")
        close.performClick()
        assertEquals("", search.text.toString())
        assertTrue(root.find<InkEditText>().none { it.isShown })
    }

    private fun left(view: View) = IntArray(2).also(view::getLocationInWindow)[0]

    @Test fun pagerSpansFullWidthBelowIndex() {
        grantContacts()
        val root = contentRoot(launch())
        val list = awaitList(root)
        render(root)
        val label = root.find<TextView>().single { it.isShown && it.text.toString() == "1 / ${list.pageCount}" }
        val index = root.find<LetterIndexView>().single()
        val labelOnScreen = IntArray(2).also { label.getLocationInWindow(it) }
        val indexOnScreen = IntArray(2).also { index.getLocationInWindow(it) }
        assertEquals(root.width / 2f, labelOnScreen[0] + label.width / 2f, 1f)
        assertTrue(indexOnScreen[1] + index.height <= labelOnScreen[1])
    }

    @Test fun dividersStopAsFarFromIndexAsFromScreenEdge() {
        grantContacts()
        val root = contentRoot(launch())
        awaitList(root)
        val bitmap = render(root, root.width, root.height)
        val index = root.find<LetterIndexView>().single()
        val indexLeft = IntArray(2).also { index.getLocationInWindow(it) }[0]
        val inset = (InkButton.PADDING_DP * context.resources.displayMetrics.density).roundToInt()
        val dot = context.resources.displayMetrics.density.roundToInt()
        val period = dot * 3
        val dotted = (0 until bitmap.height).first { y ->
            (0 until inset).all { bitmap.getPixel(it, y) == Color.WHITE } &&
                (0..4).all { bitmap.getPixel(inset + it * period, y) == Color.BLACK && bitmap.getPixel(inset + it * period + dot, y) == Color.WHITE }
        }
        val inked = (0 until indexLeft).filter { bitmap.getPixel(it, dotted) == Color.BLACK }
        assertEquals(inset, inked.first())
        assertTrue(indexLeft - (inked.last() + 1) in inset - dot..inset + period, "right gap ${indexLeft - inked.last() - 1}")
    }

    @Test fun indexJumpsToLetterPage() {
        grantContacts()
        val root = contentRoot(launch())
        val list = awaitList(root)
        val index = root.find<LetterIndexView>().single()
        assertEquals("Ю", index.letters[index.letters.indexOf("Я") - 1])
        assertEquals(listOf("A", "E", "#"), index.letters.takeLast(3))
        render(root)
        val slots = index.slots(index.height)
        val slot = slots.indexOfFirst { "A" in it }
        val y = (slot + 0.5f) * index.height / slots.size
        val now = SystemClock.uptimeMillis()
        index.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 10f, y, 0))
        index.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, 10f, y, 0))
        assertEquals("Alan Turing", rows(list).first())
        assertEquals("A", index.current)
    }

    @Test fun everyLetterOpensAPageStartingWithIt() {
        grantContacts()
        val root = contentRoot(launch())
        val list = awaitList(root)
        val index = root.find<LetterIndexView>().single()
        render(root)
        index.letters.forEach { letter ->
            val slots = index.slots(index.height)
            val slot = slots.indexOfFirst { it.first() == letter }
            if (slot < 0) return@forEach
            val y = (slot + 0.5f) * index.height / slots.size
            val now = SystemClock.uptimeMillis()
            index.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 10f, y, 0))
            index.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, 10f, y, 0))
            assertEquals(letter, ContactList.letter(rows(list).first()), "tapped $letter")
            assertEquals(letter, index.current)
        }
    }

    @Test fun scrollModeListsEveryContactInBlackAndWhite() {
        context.inkPrefs().edit { putBoolean(io.github.andreygladkov.ink.ui.InkPagedList.PREF_SCROLL, true) }
        grantContacts()
        val root = contentRoot(launch())
        val listView = root.find<android.widget.ListView>().single { it.isShown }
        idleUntil { (listView.adapter?.count ?: 0) == names.size }
        render(root)
        assertTrue(root.find<InkButton>().any { it.isShown && it.text.toString() == "Анна Ахматова" })
        assertTrue(root.find<TextView>().none { it.isShown && it.text.toString().matches(Regex("\\d+ / .*")) })
        assertPureBlackAndWhite(render(root))
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun editorReportsFailedSaveWhereItCanBeSeenAndStaysOpen() {
        grantContactWrites()
        FakeContactsProvider.failInserts = true
        val activity = Robolectric.buildActivity(ContactEditActivity::class.java, ContactEditActivity.intentForNew(context, "+77015550000")).setup().get()
        val root = contentRoot(activity)
        idleUntil { root.find<TextView>().any { it.text.toString() == "Новый контакт" } }
        root.find<io.github.andreygladkov.ink.ui.InkEditText>().first().setText("Тест")
        render(root, SMALL_WIDTH, SMALL_HEIGHT)
        root.find<InkButton>().single { it.contentDescription == "Сохранить" }.performClick()
        idleUntil { root.find<TextView>().any { it.isShown && it.text.toString() == "Не удалось сохранить изменения" } }
        val error = root.find<TextView>().single { it.text.toString() == "Не удалось сохранить изменения" }
        render(root, SMALL_WIDTH, SMALL_HEIGHT)
        shadowOf(Looper.getMainLooper()).idle()
        val scroll = root.find<ScrollView>().single()
        val top = IntArray(2).also(error::getLocationInWindow)[1]
        val scrollTop = IntArray(2).also(scroll::getLocationInWindow)[1]
        assertTrue(top >= scrollTop && top + error.height <= scrollTop + scroll.height, "the error is at $top, the form shows $scrollTop..${scrollTop + scroll.height}")
        assertTrue(!activity.isFinishing)
    }

    @Test fun numberCardWorksWithoutContactsAccess() {
        val activity = Robolectric.buildActivity(ContactCardActivity::class.java, ContactCardActivity.intentForNumber(context, "+77019998877")).setup().get()
        val root = contentRoot(activity)
        idleUntil { root.find<InkButton>().any { it.isShown && it.contentDescription == "В контакты" } }
        assertTrue(root.find<TextView>().any { it.text.toString() == "+7 701 999 8877" })
    }

    @Test fun cardForHiddenNumberHasNoCallButton() {
        grantContacts()
        val activity = Robolectric.buildActivity(ContactCardActivity::class.java, ContactCardActivity.intentForNumber(context, "")).setup().get()
        val root = contentRoot(activity)
        idleUntil { root.find<TextView>().any { it.text.toString() == "Контакт не найден" } }
        assertTrue(root.find<InkButton>().none { it.contentDescription == "Вызов" })
    }

    @Test fun preparedContactsTabFollowsSettingsChanges() {
        grantContacts()
        context.inkPrefs().edit { putString("last_tab", Tab.DIALER.name) }
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val root = contentRoot(controller.get())
        idleUntil { root.find<ContactsScreen>().isNotEmpty() && root.find<ContactsScreen>().single().find<InkButton>().any { it.text.toString() == "Анна Ахматова" } }
        context.inkPrefs().edit { putString(ContactListOptions.PREF_NAME_ORDER, NameOrder.FAMILY_FIRST.name) }
        controller.pause().resume()
        root.find<io.github.andreygladkov.ink.ui.InkTabBar<Tab>>().single().select(Tab.CONTACTS)
        idleUntil { root.find<ContactsScreen>().single().find<InkButton>().any { it.isShown && it.text.toString() == "Ахматова, Анна" } }
    }

    @Test fun swipeAndButtonsFlipPages() {
        grantContacts()
        val root = contentRoot(launch())
        val list = awaitList(root)
        val first = rows(list)
        list.showPage(1)
        assertTrue(rows(list).first() !in first)
        assertEquals("2 / ${list.pageCount}", pageLabel(root))
        list.showPage(list.pageCount + 5)
        assertEquals(list.pageCount - 1, list.page)
        assertPureBlackAndWhite(render(root))
    }

    @Test fun swipeFlipsPageWithoutPressingOrVibrating() {
        grantContacts()
        val root = contentRoot(launch())
        val list = awaitList(root)
        render(root)
        val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
        val now = SystemClock.uptimeMillis()
        val x = 100f
        list.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, 600f, 0))
        list.dispatchTouchEvent(MotionEvent.obtain(now, now + 30, MotionEvent.ACTION_MOVE, x, 400f, 0))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
        list.dispatchTouchEvent(MotionEvent.obtain(now, now + 60, MotionEvent.ACTION_UP, x, 200f, 0))
        assertEquals(1, list.page)
        assertTrue(list.find<InkButton>().none { it.isPressed })
        assertFalse(shadowOf(vibrator).isVibrating)
    }

    @Test fun theMagnifierBecomesACrossThatClosesTheSearch() {
        grantContacts()
        val root = contentRoot(launch())
        val list = awaitList(root)
        val toggle = root.find<InkButton>().single { it.isShown && it.contentDescription == "Поиск" }
        toggle.performClick()
        val search = root.find<InkEditText>().single { it.isShown }
        search.setText("лев тол")
        idleUntil { rows(list) == listOf("Лев Толстой") }
        assertEquals("Закрыть поиск", toggle.contentDescription)
        toggle.performClick()
        assertFalse(search.isShown)
        assertEquals("Поиск", toggle.contentDescription)
        idleUntil { rows(list).size > 1 }
    }

    @Test fun whatIsTypedIsClearedBesideTheFieldAndTheSearchStaysOpen() {
        grantContacts()
        val root = contentRoot(launch())
        val list = awaitList(root)
        root.menuButton("Поиск").performClick()
        val search = root.find<InkEditText>().single { it.isShown }
        assertTrue(root.find<InkButton>().none { it.isShown && it.contentDescription == "Очистить" })
        search.setText("лев тол")
        idleUntil { rows(list) == listOf("Лев Толстой") }
        assertPureBlackAndWhite(render(root))
        root.menuButton("Очистить").performClick()
        assertEquals("", search.text.toString())
        assertTrue(search.isShown)
        assertTrue(root.find<InkButton>().none { it.isShown && it.contentDescription == "Очистить" })
        idleUntil { rows(list).size > 1 }
    }

    @Test fun searchFiltersByNameAndNumber() {
        grantContacts()
        val root = contentRoot(launch())
        val list = awaitList(root)
        root.find<InkButton>().single { it.isShown && it.contentDescription == "Поиск" }.performClick()
        val search = root.find<InkEditText>().single { it.isShown }
        search.setText("лев тол")
        idleUntil { rows(list) == listOf("Лев Толстой") }
        search.setText("770 1000 0002")
        idleUntil { rows(list) == listOf("Вера Холодная") }
        search.setText("нет такого")
        idleUntil { root.find<TextView>().any { it.isShown && it.text.toString() == "Ничего не найдено" } }
        assertPureBlackAndWhite(render(root))
    }

    @Test fun cardShowsDetailsInBlackAndWhite() {
        FakeContactsProvider.addContact(
            200, "Константин Константинопольский-Длиннофамильный",
            phones = listOf("+7 701 111 22 33", "+7 702 444 55 66"),
            emails = listOf("konstantin@example.com"),
            defaultPhone = "+7 702 444 55 66",
        )
        grantContacts()
        val activity = Robolectric.buildActivity(ContactCardActivity::class.java, ContactCardActivity.intent(context, 200)).setup().get()
        val root = contentRoot(activity)
        idleUntil { root.find<TextView>().any { it.text.toString() == "+7 701 111 22 33" } }
        val texts = root.findOnPages<TextView>().map { it.text.toString() }
        assertTrue("Мобильный" in texts, texts.toString())
        assertTrue("konstantin@example.com" in texts)
        assertTrue("Google · me@gmail.com" in texts)
        listOf("SMS", "Вызов").forEach { action ->
            assertEquals(2, root.find<InkButton>().count { it.contentDescription == action && it.text.isEmpty() && !it.isBordered }, action)
        }
        assertEquals(listOf("В избранное", "Поделиться"), root.openMenu().map { it.text.toString() })
        assertTrue(root.find<InkButton>().any { it.isShown && it.contentDescription == "Изменить" })
        val marks = root.find<InkButton>().filter { it.contentDescription == "по умолчанию" || it.contentDescription == "Сделать основным" }
        assertEquals(setOf("Сделать основным", "по умолчанию"), marks.map { it.contentDescription.toString() }.toSet())
        assertEquals(2, marks.size)
        assertFalse(marks.single { it.contentDescription == "по умолчанию" }.isClickable)
        assertTrue(root.find<InkButton>().any { it.text.toString() == "9" })
        assertPureBlackAndWhite(render(root, height = 2400))
    }

    @Test fun theCardKeepsFavoriteAndShareAtTheEndOfThePageRowAcrossFromEditing() {
        FakeContactsProvider.addContact(200, "Анна Ахматова", phones = listOf("+77011112233"), starred = true)
        grantContacts()
        val activity = Robolectric.buildActivity(ContactCardActivity::class.java, ContactCardActivity.intent(context, 200)).setup().get()
        val root = contentRoot(activity)
        idleUntil { root.find<InkButton>().any { it.isShown && it.contentDescription == "Действия" } }
        render(root)
        assertTrue(root.menuButton("Изменить").windowLeft() < root.menuButton("Действия").windowLeft())
        assertEquals(listOf("Из избранного", "Поделиться"), root.openMenu().map { it.text.toString() })
    }

    @Test fun unknownNumberCardOffersToAddContact() {
        grantContacts()
        val activity = Robolectric.buildActivity(ContactCardActivity::class.java, ContactCardActivity.intentForNumber(context, "+77019998877")).setup().get()
        val root = contentRoot(activity)
        idleUntil { root.find<InkButton>().any { it.isShown && it.contentDescription == "В контакты" } }
        root.find<InkButton>().single { it.contentDescription == "В контакты" }.performClick()
        assertEquals(ContactEditActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        assertTrue(root.find<InkButton>().none { it.isShown && it.contentDescription == "Действия" })
        assertPureBlackAndWhite(render(root))
    }

    @Test fun theCardIsPagedWithEditingAtTheStartOfItsPageRow() {
        FakeContactsProvider.addContact(300, "Длинный", phones = (1..12).map { "+7 700 000 00 ${10 + it}" })
        grantContacts()
        val activity = Robolectric.buildActivity(ContactCardActivity::class.java, ContactCardActivity.intent(context, 300)).setup().get()
        val root = contentRoot(activity)
        idleUntil { root.find<InkButton>().any { it.isShown && it.contentDescription == "Следующая страница" } }
        render(root)
        val edit = root.find<InkButton>().single { it.contentDescription == "Изменить" }
        assertEquals(0, IntArray(2).also(edit::getLocationInWindow)[0])
        assertTrue(root.find<TextView>().any { it.isShown && it.text.toString() == "Длинный" })
        val numbers = root.find<TextView>().filter { it.isShown && it.text.startsWith("+7 700") }
        assertTrue(numbers.size > 2, "${numbers.size} numbers on the first page")
        edit.performClick()
        assertEquals(ContactEditActivity::class.java.name, shadowOf(activity).nextStartedActivityForResult.intent.component?.className)
    }

    @Test fun cancelLeavesTheEditorWithoutSavingAndSaveSitsAtTheStartOfThePageRow() {
        grantContactWrites()
        val activity = Robolectric.buildActivity(ContactEditActivity::class.java, ContactEditActivity.intentForNew(context, "+77015550000")).setup().get()
        val root = contentRoot(activity)
        idleUntil { root.find<TextView>().any { it.text.toString() == "Новый контакт" } }
        root.find<io.github.andreygladkov.ink.ui.InkEditText>().first().setText("Тест")
        val cancel = root.find<InkButton>().single { it.contentDescription == "Отмена" }
        val save = root.find<InkButton>().single { it.contentDescription == "Сохранить" }
        render(root)
        assertTrue(IntArray(2).also(save::getLocationInWindow)[0] < IntArray(2).also(cancel::getLocationInWindow)[0])
        cancel.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.isFinishing)
        assertTrue(FakeContactsProvider.inserted.isEmpty())
    }

    @Test fun newContactEditorRendersBlackAndWhite() {
        grantContactWrites()
        val activity = Robolectric.buildActivity(ContactEditActivity::class.java, ContactEditActivity.intentForNew(context, "+77015550000")).setup().get()
        val root = contentRoot(activity)
        idleUntil { root.find<TextView>().any { it.text.toString() == "Новый контакт" } }
        val fields = root.find<io.github.andreygladkov.ink.ui.InkEditText>()
        assertEquals(listOf("", "", "+77015550000"), fields.map { it.text.toString() })
        fields.first().requestFocus()
        assertPureBlackAndWhite(render(root, height = 2400))
    }

    private fun grantContacts() = shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CONTACTS)

    private fun grantContactWrites() = shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)

    private fun launch(): Activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun awaitList(root: View): InkPagedList {
        val list = root.find<InkPagedList>().single { it.isShown }
        idleUntil { list.find<InkButton>().any { it.text.isNotEmpty() } }
        return list
    }

    private fun rows(list: InkPagedList) = list.find<InkButton>().map { it.text.toString() }.filter { it.isNotEmpty() }

    private fun allRows(list: InkPagedList): List<String> {
        val all = (0 until list.pageCount).flatMap { list.showPage(it); rows(list) }
        list.showPage(0)
        return all
    }

    private fun pageLabel(root: View) = root.find<TextView>().map { it.text.toString() }.single { it.matches(Regex("\\d+ / \\d+")) }
}
