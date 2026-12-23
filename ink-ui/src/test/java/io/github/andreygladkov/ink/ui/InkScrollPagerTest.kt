package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Insets
import android.os.Looper
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.A9_WIDTH
import io.github.andreygladkov.ink.R
import androidx.core.graphics.createBitmap
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = A9_QUALIFIERS)
class InkScrollPagerTest {
    @Test fun thePageButtonsTurnTheScrollAScreenAtATimeAndNumberIt() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val scroll = ScrollView(activity).apply { addView(View(activity).apply { minimumHeight = 2500 }) }
        val pager = InkScrollPager(activity, scroll)
        activity.setContentView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1000))
            addView(pager)
        })
        shadowOf(Looper.getMainLooper()).idle()
        render(activity.findViewById(android.R.id.content), A9_WIDTH, 1200)
        fun button(description: Int) = pager.find<InkButton>().single { it.contentDescription == activity.getString(description) }
        fun number() = pager.find<InkTextView>().single { it !is InkButton }.text.toString()
        assertEquals("1 / 3", number())
        assertEquals(View.INVISIBLE, button(R.string.page_prev).visibility)
        button(R.string.page_next).performClick()
        assertEquals(1000, scroll.scrollY)
        assertEquals("2 / 3", number())
        button(R.string.page_next).performClick()
        assertEquals(1500, scroll.scrollY)
        assertEquals("3 / 3", number())
        assertEquals(View.INVISIBLE, button(R.string.page_next).visibility)
        button(R.string.page_prev).performClick()
        assertEquals(500, scroll.scrollY)
    }

    @Test fun aFormScrolledByHandTurnsAWholeScreenFromWhereItIs() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val scroll = ScrollView(activity).apply { addView(View(activity).apply { minimumHeight = 4000 }) }
        val pager = InkScrollPager(activity, scroll)
        activity.setContentView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1000))
            addView(pager)
        })
        shadowOf(Looper.getMainLooper()).idle()
        render(activity.findViewById(android.R.id.content), A9_WIDTH, 1200)
        scroll.scrollTo(0, 450)
        pager.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_next) }.performClick()
        assertEquals(1450, scroll.scrollY)
    }

    @Test fun aPageEndsBeforeTheFieldItWouldCutTakingItsSectionTitleAlong() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        fun field(height: Int) = View(activity).apply { minimumHeight = height }
        val form = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(field(700))
            addSection("Повтор")
            addView(field(300))
            addView(field(700))
            addView(field(400))
        }
        assertEquals(6, form.childCount)
        val scroll = ScrollView(activity).apply { addView(form) }
        val pager = InkScrollPager(activity, scroll)
        activity.setContentView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1000))
            addView(pager)
        })
        val content = activity.findViewById<View>(android.R.id.content)
        shadowOf(Looper.getMainLooper()).idle()
        render(content, A9_WIDTH, 1200)
        shadowOf(Looper.getMainLooper()).idle()
        render(content, A9_WIDTH, 1200)
        fun button(description: Int) = pager.find<InkButton>().single { it.contentDescription == activity.getString(description) }
        fun number() = pager.find<InkTextView>().single { it !is InkButton }.text.toString()
        val title = form.getChildAt(1)
        val afterSection = form.getChildAt(3)
        assertTrue(afterSection.bottom > 1000)

        button(R.string.page_next).performClick()
        assertEquals(title.top, scroll.scrollY)
        assertEquals("2 / 4", number())
        button(R.string.page_next).performClick()
        assertEquals(form.getChildAt(4).top, scroll.scrollY)
        button(R.string.page_next).performClick()
        assertEquals(form.getChildAt(5).top, scroll.scrollY)
        assertEquals("4 / 4", number())
        button(R.string.page_prev).performClick()
        assertEquals(form.getChildAt(4).top, scroll.scrollY)
        button(R.string.page_prev).performClick()
        assertEquals(title.top, scroll.scrollY)
        button(R.string.page_prev).performClick()
        assertEquals(0, scroll.scrollY)
        assertEquals("1 / 4", number())
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun aNextPageOpensWithTheRoomAboveTheFormAndCoversTheFieldBeforeInIt() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val form = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 40, 0, 0)
            addView(View(activity).apply { minimumHeight = 700 })
            addView(View(activity).apply { minimumHeight = 500 }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 60 })
            addView(View(activity).apply { minimumHeight = 500 }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 10 })
        }
        val scroll = ScrollView(activity).apply { addView(form) }
        val pager = InkScrollPager(activity, scroll)
        activity.setContentView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1000))
            addView(pager)
        })
        val content = activity.findViewById<View>(android.R.id.content)
        shadowOf(Looper.getMainLooper()).idle()
        render(content, A9_WIDTH, 1200)
        shadowOf(Looper.getMainLooper()).idle()
        render(content, A9_WIDTH, 1200)
        val next = pager.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_next) }

        next.performClick()
        assertEquals(form.getChildAt(1).top - 40, scroll.scrollY)
        next.performClick()
        assertEquals(form.getChildAt(2).top - 40, scroll.scrollY)
        val cover = createBitmap(A9_WIDTH, 1000)
        Canvas(cover).apply { translate(0f, -scroll.scrollY.toFloat()) }.let { scroll.foreground.draw(it) }
        assertEquals(InkStyle.of(activity).background, cover.getPixel(A9_WIDTH / 2, 39))
        assertEquals(Color.TRANSPARENT, cover.getPixel(A9_WIDTH / 2, 40))
    }

    @Test fun aFieldWithItsOpenedPickerTallerThanAPageTurnsAWholeScreenFromIt() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val form = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(View(activity).apply { minimumHeight = 200 })
            addView(View(activity).apply { minimumHeight = 100 })
            addView(View(activity).apply {
                minimumHeight = 950
                keepsWithPrevious = true
            })
            addView(View(activity).apply { minimumHeight = 300 })
        }
        val scroll = ScrollView(activity).apply { addView(form) }
        val pager = InkScrollPager(activity, scroll)
        activity.setContentView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1000))
            addView(pager)
        })
        val content = activity.findViewById<View>(android.R.id.content)
        shadowOf(Looper.getMainLooper()).idle()
        render(content, A9_WIDTH, 1200)
        shadowOf(Looper.getMainLooper()).idle()
        render(content, A9_WIDTH, 1200)
        val next = pager.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_next) }

        next.performClick()
        assertEquals(200, scroll.scrollY)
        next.performClick()
        assertEquals(1200, scroll.scrollY)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun textLongerThanAPageGoesOnByWholeLinesToItsEnd() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val notes = InkEditText(activity).apply {
            isBordered = true
            isSingleLine = false
            setText((1..70).joinToString("\n") { "Строка $it" })
        }
        val form = InkFormGroup(activity).apply {
            setPadding(0, 40, 0, 0)
            addView(View(activity).apply { minimumHeight = 200 })
            addView(notes)
            addView(View(activity).apply { minimumHeight = 300 })
        }
        val (scroll, pager) = show(activity, form)
        val next = pager.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_next) }
        val previous = pager.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_prev) }
        val top = notes.top + notes.totalPaddingTop
        val breaks = (0 until notes.lineCount).map { top + notes.layout.getLineBottom(it) }
        val starts = mutableListOf(0)
        var seenTo = shown(scroll).last
        assertTrue(seenTo in breaks, "the text begins on the first page")
        while (next.visibility == View.VISIBLE) {
            next.performClick()
            starts += scroll.scrollY
            val shown = shown(scroll)
            assertTrue(shown.first <= seenTo, "$seenTo..${shown.first} is never seen")
            assertTrue(shown.last > seenTo)
            if (shown.last < notes.bottom) assertTrue(shown.last in breaks, "a line is cut at ${shown.last}")
            seenTo = shown.last
        }
        assertTrue(seenTo >= form.getChildAt(2).bottom)
        for (start in starts.dropLast(1).reversed()) {
            previous.performClick()
            assertEquals(start, scroll.scrollY)
        }
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun aFieldBeforeThePageEndIsWholeUnderTheRoomRepeatedOnTheNext() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val form = InkFormGroup(activity).apply {
            setPadding(0, 40, 0, 0)
            addView(View(activity).apply { minimumHeight = 700 })
            addView(InkFormGroup(activity).apply {
                addView(View(activity).apply { minimumHeight = 200 })
                addView(View(activity).apply { minimumHeight = 400 })
            })
        }
        val (scroll, pager) = show(activity, form)
        assertEquals(940, shown(scroll).last)
        pager.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_next) }.performClick()
        assertEquals(900, scroll.scrollY)
        assertEquals(940, shown(scroll).first)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun aFieldBeingTypedInIsNotCoveredWhenThePageGetsShorter() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val field = InkEditText(activity).apply { minimumHeight = 300 }
        val form = InkFormGroup(activity).apply {
            addView(View(activity).apply { minimumHeight = 500 })
            addView(field)
            addView(View(activity).apply { minimumHeight = 900 })
        }
        val (scroll, pager) = show(activity, form)
        field.requestFocus()
        scroll.layoutParams = scroll.layoutParams.apply { height = 700 }
        settle(activity)
        scroll.scrollTo(0, 50)
        assertEquals(500..750, shown(scroll))
        pager.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_prev) }.performClick()
        assertEquals(0..500, shown(scroll))
    }

    @Test fun theRoomUnderTheLastFieldAloneMakesNoPage() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val form = InkFormGroup(activity).apply {
            setPadding(0, 40, 0, 40)
            addView(View(activity).apply { minimumHeight = 700 })
            addView(View(activity).apply { minimumHeight = 940 })
        }
        val (scroll, pager) = show(activity, form)
        val next = pager.find<InkButton>().single { it.contentDescription == activity.getString(R.string.page_next) }
        fun number() = pager.find<InkTextView>().single { it !is InkButton }.text.toString()
        assertEquals("1 / 2", number())
        next.performClick()
        assertEquals("2 / 2", number())
        assertEquals(View.INVISIBLE, next.visibility)
        assertEquals(700, scroll.scrollY)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun theLineOfATitleScrolledAwayIsCovered() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val form = InkFormGroup(activity).apply {
            addSection("Срок")
            addView(View(activity).apply { minimumHeight = 300 })
            addView(View(activity).apply { minimumHeight = 1200 })
        }
        val (scroll, _) = show(activity, form)
        scroll.scrollTo(0, form.getChildAt(1).top - 5)
        assertEquals(form.getChildAt(2).top, shown(scroll).first)
    }

    private fun show(activity: Activity, form: View): Pair<ScrollView, InkScrollPager> {
        val scroll = ScrollView(activity).apply { addView(form) }
        val pager = InkScrollPager(activity, scroll)
        activity.setContentView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1000))
            addView(pager)
        })
        settle(activity)
        return scroll to pager
    }

    private fun settle(activity: Activity) = repeat(2) {
        shadowOf(Looper.getMainLooper()).idle()
        render(activity.findViewById(android.R.id.content), A9_WIDTH, 1200)
    }

    /** From where to where the form is seen between what the pager covers. */
    private fun shown(scroll: ScrollView): IntRange {
        val cover = createBitmap(A9_WIDTH, scroll.height)
        Canvas(cover).apply { translate(0f, -scroll.scrollY.toFloat()) }.let { scroll.foreground.draw(it) }
        val clear = (0 until scroll.height).filter { cover.getPixel(A9_WIDTH / 2, it) == Color.TRANSPARENT }
        return scroll.scrollY + clear.first()..scroll.scrollY + clear.last() + 1
    }

    @Test fun aRowUnderTheKeyboardStaysWhereItIsAndOnlyWhatIsAboveItMovesUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val row = View(activity).apply { minimumHeight = 120 }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(View(activity), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 120))
        }
        InkWindow.setContent(activity, root, underKeyboard = row)
        render(root, A9_WIDTH, 1600)
        root.dispatchApplyWindowInsets(WindowInsets.Builder().setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, 700))
            .setVisible(WindowInsets.Type.ime(), true).build())
        assertEquals(700 - 120, root.paddingBottom)
    }
}
