package io.github.andreygladkov.inkbrowser

import android.view.ViewGroup
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.inkbrowser.settings.SettingsActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class SettingsTest {
    private lateinit var root: ViewGroup

    private fun open(width: Int = 824, height: Int = 1648): Browser {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        root = contentRoot(activity)
        repeat(3) { render(root, width, height) }
        return Browser.of(activity)
    }

    private fun button(text: String) = root.find<InkButton>().single { it.isShown && it.text.toString() == text }

    @Test
    fun `the search and the text of sites are kept as chosen`() {
        val browser = open()
        button("Яндекс").performClick()
        button("150%").performClick()
        assertEquals(SearchEngine.YANDEX to 150, browser.searchEngine to browser.textPercent)
        open()
        assertTrue(button("Яндекс").isSelected && button("150%").isSelected)
        button("DuckDuckGo").performClick()
        button("100%").performClick()
        assertEquals(SearchEngine.DUCKDUCKGO to 100, browser.searchEngine to browser.textPercent)
    }

    @Test
    fun `site data is not cleared by one tap`() {
        open()
        button("Удалить данные сайтов").performClick()
        assertTrue(button("Удалить? На сайты придётся входить заново").isShown)
    }

    @Test
    @Config(qualifiers = SMALL_QUALIFIERS)
    fun `the choices fit a small screen`() {
        open(SMALL_WIDTH, SMALL_HEIGHT)
        listOf("DuckDuckGo", "100%", "175%").forEach { assertEquals(0, button(it).layout.getEllipsisCount(0), it) }
    }
}
