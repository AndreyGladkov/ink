package io.github.andreygladkov.inkbrowser

import android.os.Looper
import android.view.ViewGroup
import android.widget.TextView
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.inkbrowser.places.LibraryActivity
import org.junit.Before
import io.github.andreygladkov.inkbrowser.places.PageNameView
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class LibraryTest {
    private val activity = Robolectric.buildActivity(LibraryActivity::class.java).setup().get()
    private val root: ViewGroup = contentRoot(activity)
    private val places = Browser.of(activity).places

    @Before
    fun forgetPlaces() {
        places.clearHistory()
        draw()
    }

    private fun draw() = repeat(3) {
        render(root, 824, 1648)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun shown(text: String) = root.find<TextView>().filter { it.isShown && it.text.toString() == text }

    private fun icons(description: String) = root.find<InkButton>().filter { it.isShown && it.contentDescription == description }

    private fun open(tab: String) {
        icons(tab).single().performClick()
        draw()
    }

    @Test
    fun `a list is named only beside the icon of its tab`() {
        assertEquals(1, shown("Нет открытых вкладок").size)
        assertEquals(1, shown("Вкладки").size)
        open("История")
        assertEquals(1, shown("История пуста").size)
        assertEquals(0, shown("Вкладки").size)
        assertEquals(1, shown("История").size)
    }

    @Test
    fun `a private tab opens from the end of the page row of the tabs alone`() {
        assertEquals(1, icons("Новая вкладка").size)
        assertEquals(0, icons("Назад").size)
        assertTrue(icons("Новая приватная вкладка").single().run { IntArray(2).also(::getLocationInWindow)[0] } > root.width / 2)
        open("Закладки")
        assertEquals(0, icons("Новая приватная вкладка").size)
        assertEquals(1, icons("Назад").size)
    }

    @Test
    fun `the history is cleared from the start of the page row once asked`() {
        places.visit("https://example.org/", 1)
        open("История")
        assertEquals(0, icons("Новая вкладка").size)
        icons("Очистить историю").single().performClick()
        assertEquals(1, places.history().size)
        val question = shadowOf(RuntimeEnvironment.getApplication()).latestPopupWindow.contentView as ViewGroup
        question.find<InkButton>().single { it.text.toString() == "Очистить? Закладки останутся" }.performClick()
        draw()
        assertEquals(0, places.history().size)
        assertEquals(1, shown("История пуста").size)
        assertEquals(0, icons("Очистить историю").size)
    }

    @Test
    fun `a closed tab moves to the end of the list and opens again from there`() {
        val browser = Browser.of(activity)
        val tab = browser.tabs.openBlank().apply {
            url = "https://example.org/"
            title = "Пример"
        }
        open("История")
        open("Вкладки")
        assertEquals(0, shown("Недавно закрытые").size)
        icons("Закрыть вкладку").single().performClick()
        draw()
        assertEquals(listOf(tab), browser.tabs.closed)
        assertEquals(1, shown("Недавно закрытые").size)
        assertEquals(1, shown("Нет открытых вкладок").size)
        assertEquals(1, icons("Убрать из закрытых").size)
        root.find<PageNameView>().single { it.isShown }.performClick()
        assertEquals(tab, browser.tabs.current)
        assertTrue(browser.tabs.closed.isEmpty() && activity.isFinishing)
        browser.tabs.close(tab)
    }

    @Test
    fun `clearing the history forgets the closed tabs`() {
        val browser = Browser.of(activity)
        val tab = browser.tabs.openBlank().apply { url = "https://example.org/" }
        browser.putAway(tab)
        assertEquals(1, browser.tabs.closed.size)
        browser.removeVisit("https://example.org/")
        assertTrue(browser.tabs.closed.isEmpty())
        browser.tabs.keepClosed(tab)
        browser.clearHistory()
        assertTrue(browser.tabs.closed.isEmpty())
    }
}
