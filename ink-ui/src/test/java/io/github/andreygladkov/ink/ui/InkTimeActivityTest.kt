package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.typeDigits
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InkTimeActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun theShownTimeStartsAtNineAndIsReplacedByTypedDigits() {
        val activity = open(null)
        assertTrue(texts(activity).containsAll(listOf("Напоминание", "09:00")))
        type(activity, "1", "8", "3", "0")
        assertTrue(texts(activity).contains("18:30"))
        back(activity)
        assertTrue(activity.isFinishing)
        assertEquals(Activity.RESULT_OK, shadowOf(activity).resultCode)
        assertEquals(LocalTime.of(18, 30), InkTimeActivity.chosen(shadowOf(activity).resultIntent))
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun anImpossibleTimeIsNotTakenAndASecondBackLeavesWithoutIt() {
        val activity = open(LocalTime.of(7, 45))
        assertTrue(texts(activity).contains("07:45"))
        type(activity, "9", "9", "9")
        back(activity)
        assertFalse(activity.isFinishing)
        assertTrue(contentRoot(activity).find<InkTextView>().single { it.text.toString() == "Такого времени нет" }.isShown)
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertTrue(activity.isFinishing)
        assertEquals(Activity.RESULT_CANCELED, shadowOf(activity).resultCode)
    }

    @Test fun aTimeChangedAfterARefusalIsCheckedAgain() {
        val activity = open(LocalTime.of(7, 45))
        type(activity, "9", "9", "9")
        back(activity)
        type(activity, "8")
        back(activity)
        assertFalse(activity.isFinishing)
        assertTrue(contentRoot(activity).find<InkTextView>().single { it.text.toString() == "Такого времени нет" }.isShown)
    }

    @Test fun aTypedTimeSurvivesRecreation() {
        val controller = Robolectric.buildActivity(InkTimeActivity::class.java, InkTimeActivity.intent(context, "Напоминание", LocalTime.of(7, 45))).setup()
        type(controller.get(), "8", "1", "5")
        controller.recreate()
        assertTrue(texts(controller.get()).contains("08:15"))
        back(controller.get())
        assertEquals(LocalTime.of(8, 15), InkTimeActivity.chosen(shadowOf(controller.get()).resultIntent))
    }

    @Test fun backingOutWithoutTypingChoosesNothing() {
        val activity = open(null)
        back(activity)
        assertTrue(activity.isFinishing)
        assertEquals(Activity.RESULT_CANCELED, shadowOf(activity).resultCode)
    }

    @Test fun theSystemBackTakesATypedTimeToo() {
        val activity = open(LocalTime.of(7, 45))
        type(activity, "8", "1", "5")
        @Suppress("DEPRECATION") activity.onBackPressed()
        assertEquals(LocalTime.of(8, 15), InkTimeActivity.chosen(shadowOf(activity).resultIntent))
    }

    @Test fun theNumberPadOpensAtOnceAndItsDoneKeyTakesTheTime() {
        val activity = open(LocalTime.of(7, 45))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(shadowOf(activity.getSystemService(InputMethodManager::class.java)).isSoftInputVisible)
        val field = contentRoot(activity).find<DigitField>().single()
        val info = EditorInfo()
        val connection = field.onCreateInputConnection(info)
        assertEquals(InputType.TYPE_CLASS_NUMBER, info.inputType)
        connection.commitText("815", 1)
        connection.performEditorAction(EditorInfo.IME_ACTION_DONE)
        assertTrue(activity.isFinishing)
        assertEquals(LocalTime.of(8, 15), InkTimeActivity.chosen(shadowOf(activity).resultIntent))
    }

    private fun open(time: LocalTime?): InkTimeActivity =
        Robolectric.buildActivity(InkTimeActivity::class.java, InkTimeActivity.intent(context, "Напоминание", time)).setup().get()

    private fun type(activity: InkTimeActivity, vararg keys: String) = contentRoot(activity).typeDigits(keys.joinToString(""))

    private fun back(activity: InkTimeActivity) = contentRoot(activity).find<InkButton>().single { it.contentDescription == "Назад" }.performClick()

    private fun texts(activity: InkTimeActivity) = contentRoot(activity).find<InkTextView>().map { it.text.toString() }
}
