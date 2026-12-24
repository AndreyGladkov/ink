package io.github.andreygladkov.inktasks

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.firstOnPages
import io.github.andreygladkov.ink.menuItem
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inktasks.ui.MarkPause
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.After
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
class DoneActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val home = "- [x] Позвонить маме ✅ 2026-11-23\n- [ ] Полить цветы\n- [x] Вынести мусор\n"

    @Before fun setUp() {
        Fixtures.fixToday()
        Fixtures.write(context, "Дом", home)
    }

    @After fun restore() = Fixtures.restoreClock()

    @Test fun doneTasksAreListedWithTheirDay() {
        val activity = open()
        assertEquals(listOf("Позвонить маме\nВыполнено вчера", "Вынести мусор"), titles(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun theLatestDoneComeFirst() {
        Fixtures.write(context, "Дом", "- [x] Давно ✅ 2026-11-01\n- [x] Без даты\n- [x] Сегодня первое ✅ 2026-11-24\n- [x] Сегодня второе ✅ 2026-11-24\n")
        assertEquals(listOf("Сегодня первое", "Сегодня второе", "Давно", "Без даты"), titles(open()).map { it.substringBefore('\n') })
    }

    @Test fun backAtTheStartOfThePageRowClosesTheScreen() {
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val back = root.find<InkButton>().single { it.contentDescription == "Назад" }
        assertTrue(back.isShown)
        assertTrue(IntArray(2).also(back::getLocationInWindow)[0] < root.width / 4)
        back.performClick()
        assertTrue(activity.isFinishing)
    }

    @Test fun theBoxReturnsATaskToTheListAfterShowingItUnmarked() {
        val activity = open()
        val box = contentRoot(activity).firstOnPages<InkButton> { it.contentDescription == "Снять отметку с «Позвонить маме»" }
        box.performClick()
        assertEquals("- [ ] Позвонить маме\n- [ ] Полить цветы\n- [x] Вынести мусор\n", Fixtures.read(context, "Дом"))
        assertEquals(R.drawable.ic_check_box_outline, box.icon)
        assertEquals(2, titles(activity).size)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(MarkPause.SHOWN_MS))
        assertEquals(listOf("Вынести мусор"), titles(activity))
    }

    @Test fun allDoneTasksAreDeletedOnASecondTap() {
        val activity = open()
        val delete = contentRoot(activity).menuItem("Удалить все выполненные?", "Удалить выполненные")
        assertEquals(home, Fixtures.read(context, "Дом"))
        delete.performClick()
        assertEquals("- [ ] Полить цветы\n", Fixtures.read(context, "Дом"))
        assertTrue(contentRoot(activity).findOnPages<InkTextView>().any { it.text.toString() == "Выполненных нет" })
        assertTrue(contentRoot(activity).find<InkButton>().none { it.isShown && it.contentDescription == "Удалить выполненные" })
    }

    private fun open() = Robolectric.buildActivity(DoneActivity::class.java, DoneActivity.intent(context, "Дом")).setup().get()

    private fun titles(activity: DoneActivity) = contentRoot(activity).findOnPages<InkButton>()
        .filter { it.icon == 0 && it.contentDescription == null && it.text.isNotEmpty() }
        .map { it.text.toString() }
}
