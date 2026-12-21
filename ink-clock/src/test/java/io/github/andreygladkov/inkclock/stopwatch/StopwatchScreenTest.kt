package io.github.andreygladkov.inkclock.stopwatch

import android.app.Application
import android.app.NotificationManager
import android.text.Spanned
import android.text.style.ReplacementSpan
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkclock.MainActivity
import io.github.andreygladkov.inkclock.R
import io.github.andreygladkov.inkclock.Tab
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class StopwatchScreenTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = StopwatchStore.of(context)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @Test fun startsLapsPausesAndResetsInBlackAndWhite() {
        val activity = open()
        assertTrue("00:00.00" in texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        button(activity, "Старт").performClick()
        assertTrue(store.stopwatch().isRunning)
        assertTrue(titles().any { it.startsWith("Секундомер идёт с ") }, "${titles()}")
        button(activity, "Круг").performClick()
        button(activity, "Круг").performClick()
        assertEquals(2, store.stopwatch().laps.size)
        assertTrue("Круг 2" in texts(activity) && "Круг 1" in texts(activity), "${texts(activity)}")
        assertTrue(texts(activity).indexOf("Круг 2") < texts(activity).indexOf("Круг 1"))
        assertPureBlackAndWhite(render(contentRoot(activity)))

        button(activity, "Пауза").performClick()
        assertTrue(titles().any { it.startsWith("Секундомер на паузе: ") }, "${titles()}")
        button(activity, "Сброс").performClick()
        assertEquals(Stopwatch(), store.stopwatch())
        assertTrue(titles().isEmpty())
        assertTrue("00:00.00" in texts(activity))
    }

    @Test fun startAndPauseAreTheMainActionOfThePageRowWithLapAtItsEnd() {
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val start = button(activity, "Старт")
        assertEquals(0, IntArray(2).also(start::getLocationInWindow)[0])
        assertTrue(root.find<InkButton>().none { it.isShown && it.text.toString() in setOf("Старт", "Круг") })
        start.performClick()
        render(root)
        val lap = button(activity, "Круг")
        assertEquals(R.drawable.ic_lap, lap.icon)
        assertEquals("", lap.text.toString())
        val pause = button(activity, "Пауза")
        assertTrue(pause === start)
        assertEquals(root.width, IntArray(2).also(lap::getLocationInWindow)[0] + lap.width)
        assertSameRow(lap, pause)
        assertTrue(root.find<InkButton>().none { it.isShown && it.contentDescription == context.getString(R.string.desk_clock) })
    }

    @Test fun onPauseResetTakesTheDeskClockPlaceAtTheEndOfThePageRow() {
        store.save(Stopwatch(elapsedMs = 5_000))
        val activity = open()
        val root = contentRoot(activity)
        render(root)
        val reset = button(activity, "Сброс")
        assertEquals(root.width, IntArray(2).also(reset::getLocationInWindow)[0] + reset.width)
        assertTrue(root.find<InkButton>().none { it.isShown && it.text.toString() == "Сброс" })
        val deskClock = root.find<InkButton>().single { it.contentDescription == context.getString(R.string.desk_clock) && it.parent === reset.parent }
        assertFalse(deskClock.isShown)
        reset.performClick()
        assertEquals(Stopwatch(), store.stopwatch())
        assertFalse(reset.isShown)
        assertTrue(deskClock.isShown)
    }

    @Test fun theLapPagesTurnFromThePageRowUnderTheLaps() {
        store.save(Stopwatch(startedAt = Instant.now().toEpochMilli(), laps = (1..LAP_COUNT).map { it * 1_000L }))
        val activity = open()
        render(contentRoot(activity))
        val nextPage = button(activity, "Следующая страница")
        assertSameRow(nextPage, button(activity, "Пауза"))
        assertSameRow(nextPage, button(activity, "Круг"))
        val lastLap = contentRoot(activity).find<InkTextView>().single { it.isShown && it.text.toString() == "Круг $LAP_COUNT" }
        assertTrue(IntArray(2).also(lastLap::getLocationInWindow)[1] < IntArray(2).also(nextPage::getLocationInWindow)[1])
    }

    @Test fun aRunningStopwatchRedrawsItsHundredths() {
        store.save(Stopwatch(startedAt = Instant.now().toEpochMilli()))
        val activity = open()
        val shown = elapsed(activity).text.toString()
        Thread.sleep(FRAME_WAIT_MS)
        ShadowLooper.idleMainLooper(FRAME_WAIT_MS, TimeUnit.MILLISECONDS)
        assertNotEquals(shown, elapsed(activity).text.toString())
    }

    @Test fun theTimesKeepTheirDigitsInFixedCells() {
        store.save(Stopwatch(elapsedMs = 61_250, laps = listOf(61_250)))
        val activity = open()
        val times = contentRoot(activity).find<InkTextView>().filter { it.isShown && ELAPSED.matches(it.text) }
        assertEquals(3, times.size)
        times.forEach { view ->
            val text = view.text as Spanned
            val covered = text.indices.filter { text.getSpans(it, it + 1, ReplacementSpan::class.java).isNotEmpty() }
            assertEquals(text.indices.filter { text[it].isDigit() }, covered, "'$text'")
        }
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun theLongestTimesFitOnOneLineOnASmallScreen() {
        val underAnHour = 59 * 60_000L + 59_990L
        val overnight = 23 * 3_600_000L + underAnHour
        mapOf(underAnHour to "59:59.99", overnight to "23:59:59").forEach { (ms, shown) ->
            store.save(Stopwatch(elapsedMs = ms, laps = listOf(underAnHour, ms)))
            val activity = open()
            render(contentRoot(activity))
            val view = elapsed(activity)
            assertEquals(shown, view.text.toString())
            val lapTexts = contentRoot(activity).find<InkTextView>().filter { it.isShown && (ELAPSED.matches(it.text) || it.text.startsWith("Круг ")) }
            assertEquals(1 + 2 * 3, lapTexts.size)
            lapTexts.forEach { assertFits(it) }
        }
    }

    private fun assertSameRow(a: InkButton, b: InkButton) {
        val aTop = IntArray(2).also(a::getLocationInWindow)[1]
        val bTop = IntArray(2).also(b::getLocationInWindow)[1]
        assertTrue(aTop < bTop + b.height && bTop < aTop + a.height, "'${a.contentDescription ?: a.text}' at $aTop, '${b.contentDescription ?: b.text}' at $bTop")
    }

    private fun assertFits(view: InkTextView) {
        val available = view.width - view.paddingLeft - view.paddingRight
        assertTrue(view.paint.measureText(view.text.toString()) <= available, "'${view.text}' overflows $available px")
    }

    private fun elapsed(activity: MainActivity) =
        contentRoot(activity).find<InkTextView>().first { it.isShown && ELAPSED.matches(it.text) }

    private fun open() = Robolectric.buildActivity(MainActivity::class.java, MainActivity.intent(context, Tab.STOPWATCH)).setup().get()

    private fun button(activity: MainActivity, label: String) = contentRoot(activity).find<InkButton>().first { it.isShown && (it.text.toString() == label || it.contentDescription == label) }

    private fun texts(activity: MainActivity) = contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text.toString() }

    private fun titles() = notifications.activeNotifications.map { it.notification.extras.getString("android.title").orEmpty() }

    private companion object {
        const val FRAME_WAIT_MS = 120L
        const val LAP_COUNT = 40
        val ELAPSED = Regex("""\d+:\d\d(:\d\d|\.\d\d)""")
    }
}
