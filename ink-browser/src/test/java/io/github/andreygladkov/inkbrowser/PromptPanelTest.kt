package io.github.andreygladkov.inkbrowser

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.A9_HEIGHT
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.A9_WIDTH
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.DayCell
import io.github.andreygladkov.ink.ui.DigitField
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.inkbrowser.prompts.MomentRequest
import io.github.andreygladkov.inkbrowser.prompts.Option
import io.github.andreygladkov.inkbrowser.prompts.OptionList
import io.github.andreygladkov.inkbrowser.prompts.PromptPanel
import io.github.andreygladkov.inkbrowser.prompts.Question
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import io.github.andreygladkov.ink.R as InkR

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PromptPanelTest {
    private val asked = mutableListOf<String>()
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val panel = PromptPanel(activity, { asked += "file" }, { asked += "photo" })
    private val screen = FrameLayout(activity).apply {
        setBackgroundColor(Color.WHITE)
        addView(panel)
        activity.setContentView(this)
    }
    private var cancelled = 0
    private var chosen: List<String>? = null

    private fun choice(count: Int, isMultiple: Boolean = false) =
        Question.Choice("", List(count) { Option("$it", "Пункт $it", isChosen = it == count - 1, isEnabled = it != 1) }, isMultiple, onCancel = { cancelled++ }) { chosen = it }

    private fun drawn(width: Int = A9_WIDTH, height: Int = A9_HEIGHT): Bitmap {
        render(screen, width, height)
        shadowOf(Looper.getMainLooper()).idle()
        return render(screen, width, height)
    }

    private fun button(label: String) = panel.find<InkButton>().first { it.text.startsWith(label) || it.contentDescription == label }

    @Test
    fun `a tap on a short list answers at once and an unavailable option does not`() {
        panel.show(choice(3))
        assertPureBlackAndWhite(drawn())
        assertFalse(button("Пункт 1").isEnabled)
        button("Пункт 0").performClick()
        assertEquals(listOf("0"), chosen)
    }

    @Test
    fun `several options are answered together in the page's order`() {
        panel.show(choice(4, isMultiple = true))
        button("Пункт 2").performClick()
        button("Пункт 0").performClick()
        assertEquals(null, chosen)
        button("Готово").performClick()
        assertEquals(listOf("0", "2", "3"), chosen)
    }

    @Test
    fun `a long list opens on the chosen option and finds others by name`() {
        panel.show(choice(60))
        drawn()
        assertTrue(panel.find<OptionList>().size == 1 && button("Пункт 59").isBold)
        panel.find<InkEditText>().single().setText("пункт 30")
        drawn()
        button("Пункт 30").performClick()
        assertEquals(listOf("30"), chosen)
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `a message longer than the screen keeps its answers in sight`() {
        panel.show(Question.Message("shop.kz", "Очень длинный текст. ".repeat(200), R.string.prompt_ok, InkR.string.editor_cancel, onCancel = { cancelled++ }) { chosen = it })
        drawn(SMALL_WIDTH, SMALL_HEIGHT)
        val row = button("ОК").parent as View
        assertTrue(row.height > 0 && row.bottom <= SMALL_HEIGHT)
        assertTrue(button("Отмена").right <= SMALL_WIDTH)
        button("Отмена").performClick()
        assertEquals(1, cancelled)
    }

    @Test
    fun `what was typed is given with the answer`() {
        val fields = listOf(Question.Field(R.string.prompt_user, "admin"), Question.Field(R.string.prompt_password, "", isSecret = true))
        panel.show(Question.Message("router", "", R.string.prompt_enter, null, fields, onCancel = {}) { chosen = it })
        val password = panel.find<InkEditText>().last()
        password.setText("secret")
        assertTrue(password.transformationMethod is PasswordTransformationMethod)
        button("Войти").performClick()
        assertEquals(listOf("admin", "secret"), chosen)
    }

    @Test
    fun `a date with a time asks for the day, then the time`() {
        var value = ""
        panel.show(Question.Moment(MomentRequest(MomentRequest.Kind.DATE_TIME, "2027-01-10T09:05"), {}) { value = it })
        drawn()
        assertTrue(panel.find<InkButton>().none { it.text.toString() == "Готово" })
        panel.find<DayCell>().first { it.text.toString() == "12" && it.isVisible }.performClick()
        assertPureBlackAndWhite(drawn())
        assertTrue(panel.find<DigitField>().single().isFocused)
        button("Готово").performClick()
        assertEquals("2027-01-12T09:05", value)
    }

    @Test
    fun `a year far away is typed`() {
        var value = ""
        panel.show(Question.Moment(MomentRequest(MomentRequest.Kind.DATE, "2026-05-01"), {}) { value = it })
        drawn()
        val year = panel.find<InkEditText>().single()
        year.requestFocus()
        year.setText("85")
        year.onEditorAction(EditorInfo.IME_ACTION_DONE)
        assertEquals("2026" to false, year.text.toString() to year.isFocused)
        year.requestFocus()
        year.setText("1985")
        assertFalse(year.isFocused)
        assertPureBlackAndWhite(drawn())
        panel.find<DayCell>().first { it.text.toString() == "9" && it.isVisible }.performClick()
        assertEquals("1985-05-09", value)
    }

    @Test
    fun `files are asked for once and a camera is offered for pictures`() {
        fun files(camera: Question.Camera) = Question.Files(listOf("image/*"), false, camera, { cancelled++ }) {}
        val plain = files(Question.Camera.NONE)
        panel.show(plain)
        panel.show(null)
        panel.show(plain)
        assertEquals(listOf("file"), asked)
        panel.show(files(Question.Camera.OFFERED))
        button("Снять").performClick()
        assertEquals(listOf("file", "photo"), asked)
    }
}
