package io.github.andreygladkov.ink.ui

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
        delete.performClick()
        assertEquals("Удалить 2?", title())
        assertTrue(delete.text.isEmpty())
        assertTrue(events.isEmpty())
        delete.performClick()
        assertEquals(listOf("delete"), events)
    }

    @Test fun anyOtherChangeTakesTheQuestionBack() {
        bar.show(picked = 2, allPicked = false)
        button("Удалить").performClick()
        bar.show(picked = 3, allPicked = false)
        assertEquals("Выбрано: 3", title())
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

    @Test fun theCrossCancels() {
        bar.show(picked = 1, allPicked = false)
        button("Отмена").performClick()
        assertEquals(listOf("cancel"), events)
    }
}
