package io.github.andreygladkov.inkbrowser

import android.app.Activity
import android.graphics.Color
import android.os.Looper
import android.widget.LinearLayout
import androidx.core.view.isVisible
import io.github.andreygladkov.ink.A9_HEIGHT
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.A9_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkEditText
import io.github.andreygladkov.ink.ui.InkTextView
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FindBarTest {
    private class Page : FindBar.Words {
        val asked = mutableListOf<Pair<String, Boolean>>()
        val answers = mutableListOf<(FindBar.Matches) -> Unit>()
        var cleared = 0

        override fun find(words: String, isBackwards: Boolean, onFound: (FindBar.Matches) -> Unit) {
            asked += words to isBackwards
            answers += onFound
        }

        override fun clear() {
            cleared++
        }
    }

    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val page = Page()
    private var closed = 0
    private val bar = FindBar(activity) { closed++ }

    init {
        activity.setContentView(LinearLayout(activity).apply {
            setBackgroundColor(Color.WHITE)
            addView(bar)
        })
        bar.open(page, isPrivate = false)
    }

    private fun type(words: String) {
        bar.find<InkEditText>().single().setText(words)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    private fun label() = bar.find<InkTextView>().single { it !is InkButton }.text.toString()

    private fun button(description: Int) = bar.find<InkButton>().single { it.contentDescription == activity.getString(description) }

    @Test
    fun `typed words are looked for and the arrows lead from match to match`() {
        type("чай")
        page.answers.last()(FindBar.Matches(1, 3))
        assertEquals("1 / 3", label())
        assertPureBlackAndWhite(render(activity.findViewById(android.R.id.content), A9_WIDTH, A9_HEIGHT))
        button(R.string.find_next).performClick()
        button(R.string.find_previous).performClick()
        assertEquals(listOf("чай" to false, "чай" to false, "чай" to true), page.asked)
    }

    @Test
    fun `the last answer is shown even when given to an overtaken search but none after the words are gone`() {
        type("ча")
        type("чай")
        page.answers[0](FindBar.Matches(1, 2))
        assertEquals("1 / 2", label())
        type("")
        page.answers[1](FindBar.Matches(2, 2))
        assertEquals("" to 1, label() to page.cleared)
    }

    @Test
    fun `there are no arrows where there is nowhere to go`() {
        type("чай")
        page.answers.last()(FindBar.Matches(0, 0))
        assertEquals(activity.getString(R.string.find_nothing), label())
        assertFalse(button(R.string.find_next).isVisible)
        bar.turn(1)
        assertEquals(1, page.asked.size)
        type("чайник")
        page.answers.last()(FindBar.Matches(1, 1))
        assertFalse(button(R.string.find_next).isVisible)
        type("а")
        page.answers.last()(FindBar.Matches(1, -1))
        assertTrue(button(R.string.find_next).isVisible)
        assertEquals("", label())
    }

    @Test
    fun `closing clears the page once and forgets the words`() {
        type("чай")
        bar.close()
        bar.close()
        assertEquals(1 to 1, page.cleared to closed)
        assertFalse(bar.isVisible)
        bar.open(page, isPrivate = false)
        type("чай")
        assertEquals(2, page.asked.size)
    }
}
