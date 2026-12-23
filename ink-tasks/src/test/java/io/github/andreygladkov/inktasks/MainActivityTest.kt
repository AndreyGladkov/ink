package io.github.andreygladkov.inktasks

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.view.View
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.firstOnPages
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkFloatingBar
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inktasks.lists.ListsActivity
import io.github.andreygladkov.inktasks.settings.SettingsActivity
import io.github.andreygladkov.inktasks.store.Storage
import io.github.andreygladkov.inktasks.store.TaskLists
import io.github.andreygladkov.inktasks.store.TestDocumentsProvider
import io.github.andreygladkov.inktasks.task.TaskActivity
import io.github.andreygladkov.inktasks.ui.MarkPause
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue
import io.github.andreygladkov.ink.R as InkR

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class MainActivityTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val home = """
        # Дом
        - [ ] Купить молоко 📅 2026-11-25
        	2,5%
        	- [ ] Заодно хлеб
        - [ ] Починить кран 📅 2026-11-20
        - [x] Позвонить маме ✅ 2026-11-23
        - [ ] Полить цветы
    """.trimIndent() + "\n"

    @Before fun fixToday() = Fixtures.fixToday()

    @After fun restore() = Fixtures.restoreClock()

    @Test fun openTasksAreListedWithSubtasksAndTheDoneOnesAreCounted() {
        Fixtures.write(context, "Дом", home)
        val activity = open().get()
        assertEquals(listOf("Купить молоко\n2,5%\nЗавтра", "Заодно хлеб", "Починить кран\n 20 нояб. ", "Полить цветы"), titles(activity))
        assertEquals("1", doneButton(activity).badge)
        assertEquals("Дом", header(activity).text.toString())
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun theDoneTasksOpenFromTheEndOfThePageRowAndItsSlotStaysEmptyWithoutThem() {
        Fixtures.write(context, "Дом", home)
        val activity = open().get()
        val root = contentRoot(activity)
        render(root)
        val done = doneButton(activity)
        val add = root.find<InkButton>().single { it.contentDescription == "Новая задача" }
        val addAt = IntArray(2).also(add::getLocationInWindow)
        val doneAt = IntArray(2).also(done::getLocationInWindow)
        assertEquals(addAt[1] + add.height / 2, doneAt[1] + done.height / 2)
        assertTrue(doneAt[0] > root.width * 3 / 4, "${doneAt[0]} of ${root.width}")
        done.performClick()
        assertEquals(DoneActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        Fixtures.write(context, "Дом", "- [ ] Полить цветы\n")
        val empty = open().get()
        assertEquals(View.INVISIBLE, doneButton(empty).visibility)
    }

    @Test fun anEmptyListSaysSoUnderTheDefaultName() {
        val activity = open().get()
        assertEquals("Мои задачи", header(activity).text.toString())
        val empty = contentRoot(activity).find<InkTextView>().single { it.text.toString() == "Задач нет" }
        assertEquals(View.VISIBLE, empty.visibility)
    }

    @Test fun aTapOnTheBoxCompletesTheTaskAndShowsTheMarkBeforeTheTaskLeaves() {
        Fixtures.write(context, "Дом", home)
        val activity = open().get()
        val box = box(activity, "Отметить «Полить цветы»")
        val width = box.minWidth
        box.performClick()
        assertTrue("- [x] Полить цветы ✅ 2026-11-24" in Fixtures.read(context, "Дом"))
        assertEquals(R.drawable.ic_check_box, box.icon)
        assertEquals(width, box.minWidth)
        assertTrue("Полить цветы" in titles(activity))
        afterMark()
        assertEquals(listOf("Купить молоко\n2,5%\nЗавтра", "Заодно хлеб", "Починить кран\n 20 нояб. "), titles(activity))
        assertEquals("2", doneButton(activity).badge)
    }

    @Test fun aCheckedRepeatingTaskComesBackWithItsNextDate() {
        Fixtures.write(context, "Дом", "- [ ] Вынести мусор 🔁 every week 📅 2026-11-24\n")
        val activity = open().get()
        assertEquals(listOf("Вынести мусор\nСегодня 🔁"), titles(activity))
        box(activity, "Отметить «Вынести мусор»").performClick()
        afterMark()
        assertEquals("- [ ] Вынести мусор 🔁 every week 📅 2026-12-01\n- [x] Вынести мусор 🔁 every week 📅 2026-11-24 ✅ 2026-11-24\n", Fixtures.read(context, "Дом"))
        assertEquals(listOf("Вынести мусор\n1 дек. 🔁"), titles(activity))
        assertEquals("1", doneButton(activity).badge)
    }

    @Test fun aRuleTheAppCannotFollowHasNoRepeatMark() {
        Fixtures.write(context, "Дом", "- [ ] Аренда 🔁 every month on the last Friday 📅 2026-11-27\n")
        assertEquals(listOf("Аренда\n27 нояб."), titles(open().get()))
    }

    @Test fun aSubtaskIsCompletedInPlace() {
        Fixtures.write(context, "Дом", home)
        val activity = open().get()
        box(activity, "Отметить «Заодно хлеб»").performClick()
        assertTrue("\t- [x] Заодно хлеб ✅ 2026-11-24" in Fixtures.read(context, "Дом"))
        afterMark()
        box(activity, "Снять отметку с «Заодно хлеб»").performClick()
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun tapsWhileAMarkIsShownAreIgnored() {
        Fixtures.write(context, "Дом", home)
        val activity = open().get()
        box(activity, "Отметить «Полить цветы»").performClick()
        val other = box(activity, "Отметить «Починить кран»")
        other.performClick()
        assertEquals(R.drawable.ic_check_box_outline, other.icon)
        assertTrue("- [ ] Починить кран 📅 2026-11-20" in Fixtures.read(context, "Дом"))
        buttons(activity).first { it.text.startsWith("Починить кран") }.performClick()
        assertEquals(null, shadowOf(activity).nextStartedActivity)
    }

    @Test fun sortingByDateShowsTheNearestFirstWithoutChangingTheFile() {
        Fixtures.write(context, "Дом", home)
        TaskLists.of(context).setSort("Дом", TaskLists.Sort.DUE)
        val activity = open().get()
        assertEquals(listOf("Починить кран\n 20 нояб. ", "Купить молоко\n2,5%\nЗавтра", "Заодно хлеб", "Полить цветы"), titles(activity))
        assertEquals(home, Fixtures.read(context, "Дом"))
    }

    @Test fun changesFromAnotherDeviceAreShownOnReturn() {
        Fixtures.write(context, "Дом", home)
        val controller = open()
        controller.pause().stop()
        Fixtures.write(context, "Дом", "- [ ] С компьютера\n")
        controller.restart().resume()
        assertEquals(listOf("С компьютера"), titles(controller.get()))
    }

    @Test fun theHeaderOpensTheListsAndTheTaskScreens() {
        Fixtures.write(context, "Дом", home)
        val activity = open().get()
        header(activity).performClick()
        assertEquals(ListsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        contentRoot(activity).find<InkButton>().single { it.contentDescription == "Новая задача" }.performClick()
        assertEquals(TaskActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        contentRoot(activity).firstOnPages<InkButton> { it.text.startsWith("Полить цветы") }.performClick()
        assertEquals(TaskActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun aMovedTaskGoesBeforeTheTaskTapped() {
        Fixtures.write(context, "Дом", home)
        val flowers = TaskLists.of(context).read("Дом").tasks.last().ref
        val activity = open(MainActivity.move(context, flowers)).get()
        assertEquals("Перед какой задачей?", header(activity).text.toString())
        assertEquals(listOf("Купить молоко\n2,5%\nЗавтра", "Починить кран\n 20 нояб. ", "Полить цветы"), titles(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
        contentRoot(activity).firstOnPages<InkButton> { it.text.startsWith("Починить кран") }.performClick()
        assertEquals(home.replace("- [ ] Полить цветы\n", "").replace("- [ ] Починить", "- [ ] Полить цветы\n- [ ] Починить"), Fixtures.read(context, "Дом"))
        assertEquals("Дом", header(activity).text.toString())
        assertEquals(null, shadowOf(activity).nextStartedActivity)
    }

    @Test fun aMovedTaskGoesToTheEndWithItsSubtasks() {
        Fixtures.write(context, "Дом", home)
        val milk = TaskLists.of(context).read("Дом").tasks[0].ref
        val activity = open(MainActivity.move(context, milk)).get()
        contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == "В конец" }.performClick()
        val block = "- [ ] Купить молоко 📅 2026-11-25\n\t2,5%\n\t- [ ] Заодно хлеб\n"
        assertEquals(home.replace(block, "") + block, Fixtures.read(context, "Дом"))
    }

    @Test fun whileMovingABoxChoosesThePlaceAndTheTaskItselfStays() {
        Fixtures.write(context, "Дом", home)
        val flowers = TaskLists.of(context).read("Дом").tasks.last().ref
        val activity = open(MainActivity.move(context, flowers)).get()
        box(activity, "Отметить «Полить цветы»").performClick()
        assertEquals(home, Fixtures.read(context, "Дом"))
        assertEquals("Дом", header(activity).text.toString())
        val again = open(MainActivity.move(context, flowers)).get()
        box(again, "Отметить «Купить молоко»").performClick()
        assertTrue(Fixtures.read(context, "Дом").startsWith("# Дом\n- [ ] Полить цветы\n- [ ] Купить молоко"))
    }

    @Test fun aLongTitleLeavesTheNoteAndTheOverdueDateInView() {
        val long = "Согласовать итоговый бюджет проекта на первый квартал с финансовым директором, юристами и представителями подрядчика до конца недели"
        Fixtures.write(context, "Дом", "- [ ] $long 📅 2026-11-20\n\t$long\n")
        val activity = open().get()
        render(contentRoot(activity))
        shadowOf(Looper.getMainLooper()).idle()
        render(contentRoot(activity))
        val row = contentRoot(activity).find<InkButton>().single { it.isShown && it.text.startsWith("Согласовать") }
        val (title, note, due) = row.text.toString().split('\n')
        assertTrue(title.endsWith("…") && note.endsWith("…"))
        assertEquals(" 20 нояб. ", due)
        assertEquals(4, row.lineCount)
    }

    @Test fun backLeavesMovingWithoutAMove() {
        Fixtures.write(context, "Дом", home)
        val milk = TaskLists.of(context).read("Дом").tasks[0].ref
        val activity = open(MainActivity.move(context, milk)).get()
        @Suppress("DEPRECATION")
        activity.onBackPressed()
        assertEquals("Дом", header(activity).text.toString())
        assertEquals(home, Fixtures.read(context, "Дом"))
        assertTrue(!activity.isFinishing)
    }

    @Test fun aFolderThatIsGoneIsSaidAndCanBeChosenAgain() {
        val tree = TestDocumentsProvider.install(temp.root, "Tasks")
        Storage(context).choose(tree)
        File(temp.root, "Tasks").deleteRecursively()
        val activity = open().get()
        assertTrue(contentRoot(activity).find<InkTextView>().any { it.text.toString() == "Нет доступа к папке" && it.visibility == View.VISIBLE })
        val pick = contentRoot(activity).find<InkButton>().single { it.text.toString() == "Выбрать папку…" }
        assertEquals(View.VISIBLE, pick.visibility)
        assertEquals(View.GONE, contentRoot(activity).find<InkButton>().single { it.contentDescription == "Новая задача" }.visibility)
        pick.performClick()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, shadowOf(activity).nextStartedActivityForResult.intent.action)
    }

    @Test fun aReminderOnTheDueDateShowsItsTimeNextToTheDate() {
        Fixtures.write(context, "Дом", "- [ ] Купить молоко ⏰ 2026-11-25 10:00 📅 2026-11-25\n- [ ] Полить цветы ⏰ 2026-11-26 09:00\n")
        assertEquals(listOf("Купить молоко\nЗавтра, 10:00", "Полить цветы"), titles(open().get()))
    }

    @Test fun theListNameFloatsAboveAPageRowWithNewTaskAtItsStartAndSettingsOnItsNumber() {
        Fixtures.write(context, "Дом", home)
        val activity = open().get()
        val root = contentRoot(activity)
        val floating = root.find<InkFloatingBar>().single()
        assertEquals(listOf("Списки"), floating.find<InkButton>().map { it.contentDescription.toString() })
        assertTrue(header(activity).isSelected)
        val settings = root.find<InkButton>().single { it.contentDescription == "Настройки" }
        val add = root.find<InkButton>().single { it.contentDescription == "Новая задача" }
        render(root)
        assertEquals(0, IntArray(2).also(add::getLocationInWindow)[0])
        assertTrue(IntArray(2).also(settings::getLocationInWindow)[1] > IntArray(2).also(floating::getLocationInWindow)[1])
        settings.performClick()
        assertEquals(SettingsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun theRoomBesideTheListNameTurnsToTheNextListAndShowsAStopAfterTheLast() {
        Fixtures.write(context, "Дом", home)
        Fixtures.write(context, "Работа", "- [ ] Отчёт\n")
        val activity = open(MainActivity.open(context, "Дом")).get()
        val root = contentRoot(activity)
        val next = root.find<InkButton>().single { it.contentDescription == "Следующий список" }
        val previous = root.find<InkButton>().single { it.contentDescription == "Предыдущий список" }
        next.performClick()
        assertEquals("Работа", header(activity).text.toString())
        assertEquals(listOf("Отчёт"), titles(activity))
        next.performClick()
        assertEquals("Работа", header(activity).text.toString())
        assertEquals(InkR.drawable.ic_stop, next.icon)
        previous.performClick()
        assertEquals("Дом", header(activity).text.toString())
        assertEquals(0, next.icon)
    }

    @Test fun turningToTheNextListCountsAsAPageForTheFullRefresh() {
        Fixtures.write(context, "Дом", home)
        Fixtures.write(context, "Работа", "- [ ] Отчёт\n")
        context.inkPrefs().edit().putInt(A9Panel.PREF_CLEAR_EVERY_PAGES, 1).commit()
        val activity = open(MainActivity.open(context, "Дом")).get()
        contentRoot(activity).find<InkButton>().single { it.contentDescription == "Следующий список" }.performClick()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(1, shadowOf(context).broadcastIntents.count { it.action == "EINK_FORCE_CLEAR" })
    }

    @Test fun aListNamedInTheIntentIsOpened() {
        Fixtures.write(context, "Дом", home)
        Fixtures.write(context, "Работа", "- [ ] Отчёт\n")
        assertEquals("Работа", header(open(MainActivity.open(context, "Работа")).get()).text.toString())
        assertEquals("Работа", TaskLists.of(context).current)
    }

    private fun open(intent: Intent = Intent(context, MainActivity::class.java)): ActivityController<MainActivity> =
        Robolectric.buildActivity(MainActivity::class.java, intent).setup()

    /** The chosen list's name, on the first button of the floating block that stands in for a header. */
    private fun header(activity: MainActivity) = contentRoot(activity).find<InkFloatingBar>().single().find<InkButton>().first()

    private fun doneButton(activity: MainActivity) = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Выполненные" }

    private fun buttons(activity: MainActivity) = contentRoot(activity).findOnPages<InkButton>()

    private fun titles(activity: MainActivity) = buttons(activity)
        .filter { it.visibility == View.VISIBLE && it.contentDescription == null && it.isClickable && it.icon == 0 && it.text.isNotEmpty() && it.text.toString() !in setOf("В конец") }
        .map { it.text.toString() }



    private fun afterMark() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(MarkPause.SHOWN_MS))

    private fun box(activity: MainActivity, description: String) = contentRoot(activity).firstOnPages<InkButton> { it.contentDescription == description }

    @Test fun listsSwitchedToScrollingInAnotherAppRebuildTheScreenOnReturn() {
        val controller = open()
        val shown = controller.get()
        controller.pause().stop()
        context.inkPrefs().edit(commit = true) { putBoolean(InkPagedList.PREF_SCROLL, true) }
        controller.restart().start().resume()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotSame(shown, controller.get())
    }
}
