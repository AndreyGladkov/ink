package io.github.andreygladkov.ink.ui

import android.view.View
import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class PickingBarTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val events = mutableListOf<String>()
    private val bar = PickingBar(context, { events += "cancel" }, { events += "all" }, { events += "none" }, { events += "delete" })

    private fun button(description: String) = bar.find<InkButton>().single { it.contentDescription == description }
    private fun title() = bar.find<InkTextView>().single { it !is InkButton }.text.toString()

    @Test fun showsHowManyArePickedAndRendersBlackAndWhite() {
        bar.show(picked = 3, allPicked = false)
        bar.setBackgroundColor(Color.WHITE)
        assertEquals("Выбрано: 3", title())
        assertEquals(R.drawable.ic_check_box_blank, button("Выбрать все").icon)
        assertPureBlackAndWhite(render(bar, height = 200))
    }

    @Test fun theFirstTapOnDeleteAsksAndTheSecondDeletes() {
        bar.show(picked = 2, allPicked = false)
        val delete = button("Удалить")
        assertTrue(delete.text.isEmpty())
        delete.performClick()
        assertEquals("Удалить 2?", delete.text.toString())
        assertTrue(delete.isSelected)
        assertEquals("Выбрано: 2", title())
        assertTrue(events.isEmpty())
        delete.performClick()
        assertEquals(listOf("delete"), events)
    }

    @Test fun theQuestionIsAnInvertedButtonInPlaceOfSelectAll() {
        bar.show(picked = 105, allPicked = true)
        button("Удалить").performClick()
        bar.setBackgroundColor(Color.WHITE)
        val bitmap = render(bar, height = 200)
        assertPureBlackAndWhite(bitmap)
        assertFalse(button("Снять выбор").isShown)
        val delete = button("Удалить")
        val area = (delete.left until delete.right).flatMap { x -> (delete.top until delete.bottom).map { y -> bitmap.getPixel(x, y) } }
        assertTrue(area.count { it == Color.BLACK } > area.size / 3)
        assertEquals(1, delete.lineCount)
        assertTrue(title().isNotEmpty())
    }

    @Test fun anyOtherChangeTakesTheQuestionBack() {
        bar.show(picked = 2, allPicked = false)
        button("Удалить").performClick()
        bar.show(picked = 3, allPicked = false)
        assertEquals("Выбрано: 3", title())
        assertTrue(button("Удалить").text.isEmpty())
        assertFalse(button("Удалить").isSelected)
        button("Удалить").performClick()
        assertTrue(events.isEmpty())
    }

    @Test fun nothingPickedCannotBeDeleted() {
        bar.show(picked = 0, allPicked = false)
        assertFalse(button("Удалить").isEnabled)
    }

    @Test fun theCheckBoxPicksAllUntilAllArePickedThenClears() {
        bar.show(picked = 1, allPicked = false)
        button("Выбрать все").performClick()
        bar.show(picked = 3, allPicked = true)
        assertEquals(R.drawable.ic_check_box, button("Снять выбор").icon)
        button("Снять выбор").performClick()
        assertEquals(listOf("all", "none"), events)
    }

    @Test fun deleteIsAtTheStartAndCancelAtTheEnd() {
        bar.show(picked = 1, allPicked = false)
        render(bar, height = 200)
        assertTrue(button("Удалить").left < button("Выбрать все").left && button("Выбрать все").left < button("Отмена").left)
    }

    @Test fun theCrossCancels() {
        bar.show(picked = 1, allPicked = false)
        button("Отмена").performClick()
        assertEquals(listOf("cancel"), events)
    }

    @Test fun aBarThatStaysHiddenLeavesTheTabsUnderAnotherBarHidden() {
        val tabs = View(context)
        val other = PickingBar(context, {}, {}, {}, {})
        listOf(bar, other).forEach {
            it.visibility = View.INVISIBLE
            it.covers = tabs
        }
        other.visibility = View.VISIBLE
        bar.visibility = View.INVISIBLE
        assertEquals(View.INVISIBLE, tabs.visibility)
        other.visibility = View.INVISIBLE
        assertEquals(View.VISIBLE, tabs.visibility)
    }
}
