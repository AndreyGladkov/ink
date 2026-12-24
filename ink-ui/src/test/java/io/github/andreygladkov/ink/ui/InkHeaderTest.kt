package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.View
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InkHeaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun aNestedScreenHeaderHasBackTitleActionsAndALine() {
        var backs = 0
        val header = InkHeader.of(context, "Настройки", { backs++ }, InkHeader.settings(context) {})
        render(header, height = 300)
        val minHeight = (InkHeader.MIN_HEIGHT_DP * context.resources.displayMetrics.density).roundToInt()
        val line = (InkStyle.LINE_DP * context.resources.displayMetrics.density).roundToInt()
        assertEquals(listOf(minHeight, line), listOf(header.getChildAt(0).height, header.getChildAt(1).height))
        header.find<InkButton>().single { it.contentDescription == "Назад" }.performClick()
        assertEquals(1, backs)
        assertTrue(header.find<InkButton>().any { it.contentDescription == "Настройки" })
        header.setBackgroundColor(Color.WHITE)
        assertPureBlackAndWhite(render(header, height = 300))
    }

    @Test fun aFieldInTheHeaderIsClearOfItsEdges() {
        val field = InkEditText(context).apply { isBordered = true }
        val header = InkHeader.ofField(context, field)
        header.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        header.layout(0, 0, 800, header.measuredHeight)
        val frame = field.parent as View
        assertTrue(field.top > 0 && field.bottom < frame.height && field.right < frame.width, "${field.top}..${field.bottom} of ${frame.height}")
    }

    @Test fun theTitleCanBeChangedInPlace() {
        val header = InkHeader.of(context, "Избранное", null)
        InkHeader.setTitle(header, "Контакты")
        assertEquals(listOf("Контакты"), header.find<InkTextView>().map { it.text.toString() })
    }

    @Test fun backReturnsToTheStartOnlyWhileAway() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        var returns = 0
        val back = BackToStart(activity) { returns++ }
        assertFalse(back.onBackPressed())
        back.isAway = true
        assertTrue(back.onBackPressed())
        back.isAway = false
        assertFalse(back.onBackPressed())
        assertEquals(1, returns)
    }

    @Test fun aLongTitleStopsShortOfTheRightEdgeUnlessButtonsFollowIt() {
        fun titleOf(header: View) = header.find<InkTextView>().first { it !is InkButton }
        assertTrue(titleOf(InkHeader.of(context, "Избранное", null)).paddingRight > 0)
        assertEquals(0, titleOf(InkHeader.of(context, "Избранное", null, InkHeader.settings(context) {})).paddingRight)
    }
}
