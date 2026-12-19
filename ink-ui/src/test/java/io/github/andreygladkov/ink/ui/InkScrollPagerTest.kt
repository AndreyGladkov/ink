package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.graphics.Insets
import android.os.Looper
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.A9_WIDTH
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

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
