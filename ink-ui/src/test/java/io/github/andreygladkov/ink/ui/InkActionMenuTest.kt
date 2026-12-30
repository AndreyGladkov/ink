package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.app.Application
import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import android.widget.PopupWindow
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.letQuestionBeRead
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InkActionMenuTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val ran = mutableListOf<String>()
    private val move = InkAction(R.drawable.ic_page_up, "Move") { ran += "move" }
    private val delete = InkAction(R.drawable.ic_delete, "Delete", "Really delete it?") { ran += "delete" }
    private val menu = InkActionMenu(activity).also { activity.setContentView(FrameLayout(activity).apply { addView(it, FrameLayout.LayoutParams(100, 100)) }) }

    @Test fun aSingleActionIsItsOwnIconAndRunsAtOnce() {
        menu.actions = listOf(move)
        assertEquals("Move", menu.contentDescription)
        assertEquals(R.drawable.ic_page_up, menu.icon)
        menu.performClick()
        assertEquals(listOf("move"), ran)
        assertNull(popup())
    }

    @Test fun aSingleActionWithAQuestionAsksItInTheBlock() {
        menu.actions = listOf(delete)
        menu.performClick()
        assertTrue(ran.isEmpty())
        assertEquals(listOf("Really delete it?"), labels())
        rows().single().performClick()
        assertEquals(listOf("delete"), ran)
        assertFalse(popup()!!.isShowing)
    }

    @Test fun moreActionsOpenInABlockThatClosesOnceOneIsChosen() {
        menu.actions = listOf(move, delete)
        assertEquals(R.drawable.ic_more, menu.icon)
        menu.performClick()
        assertTrue(menu.isSelected)
        assertEquals(listOf("Move", "Delete"), labels())
        rows()[0].performClick()
        assertEquals(listOf("move"), ran)
        assertFalse(popup()!!.isShowing)
        assertFalse(menu.isSelected)
    }

    @Test fun anActionWithAQuestionRunsOnTheSecondTapWithoutOutgrowingTheBlock() {
        menu.actions = listOf(move, delete)
        menu.performClick()
        val row = rows()[1]
        row.performClick()
        assertTrue(ran.isEmpty())
        assertEquals("Really delete it?", row.text.toString())
        row.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        assertTrue(row.measuredWidth <= popup()!!.width)
        row.performClick()
        assertTrue(ran.isEmpty(), "a double tap comes before the question can be read")
        letQuestionBeRead()
        row.performClick()
        assertEquals(listOf("delete"), ran)
    }

    @Test fun aQuestionIsForgottenOnceTheBlockCloses() {
        menu.actions = listOf(move, delete)
        menu.performClick()
        rows()[1].performClick()
        popup()!!.dismiss()
        menu.performClick()
        assertEquals(listOf("Move", "Delete"), labels())
    }

    @Test fun aModeThatIsOnIsInvertedInTheBlock() {
        menu.actions = listOf(move, InkAction(0, "Shuffle") { ran += "shuffle" }.apply { isOn = true })
        menu.performClick()
        assertEquals(listOf(false, true), rows().map { it.isSelected })
    }

    @Test fun theButtonStaysInvertedWhileWhatItStartedGoesOn() {
        menu.actions = listOf(move, delete)
        menu.performClick()
        menu.isBusy = true
        popup()!!.dismiss()
        assertTrue(menu.isSelected)
        menu.isBusy = false
        assertFalse(menu.isSelected)
    }

    @Test fun theAnswersToOneQuestionOpenFromItsOwnIcon() {
        val question = InkActionMenu(activity, R.drawable.ic_delete, "Delete").apply { actions = listOf(move, move) }
        assertEquals(R.drawable.ic_delete, question.icon)
        assertEquals("Delete", question.contentDescription)
    }

    @Test fun theBlockIsPureBlackAndWhite() {
        menu.actions = listOf(move, delete)
        menu.performClick()
        val block = render(popup()!!.contentView, popup()!!.width, popup()!!.height)
        val onPaper = createBitmap(block.width, block.height).applyCanvas {
            drawColor(Color.WHITE)
            drawBitmap(block, 0f, 0f, null)
        }
        assertPureBlackAndWhite(onPaper)
    }

    private fun popup(): PopupWindow? = shadowOf(ApplicationProvider.getApplicationContext<Application>()).latestPopupWindow

    private fun rows() = popup()!!.contentView.find<InkButton>()

    private fun labels() = rows().map { it.text.toString() }
}
