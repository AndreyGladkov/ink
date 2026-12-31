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
import android.provider.Settings
import android.widget.TextView
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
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

    private fun shown(text: String) = root.find<InkButton>().filter { it.isShown && it.text.toString() == text }

    /** On whichever page of the settings it is, going on from the one shown. */
    private fun button(text: String): InkButton {
        while (shown(text).isEmpty()) {
            root.find<InkButton>().single { it.isShown && it.contentDescription == "Следующая страница" }.performClick()
            repeat(3) { render(root, root.width, root.height) }
        }
        return shown(text).single()
    }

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
        listOf("DuckDuckGo", "100%", "175%", "И рекламу").forEach { assertEquals(0, button(it).layout.getEllipsisCount(0), it) }
    }

    @Test
    fun `trackers are blocked until chosen otherwise and the hint follows the choice`() {
        val browser = open()
        assertEquals(Blocking.TRACKERS, browser.blocking)
        assertTrue(button("Трекеры").isSelected)
        button("И рекламу").performClick()
        repeat(3) { render(root, 824, 1648) }
        assertEquals(Blocking.ADS, browser.blocking)
        assertTrue(root.find<TextView>().any { it.isShown && it.text.startsWith("С сайта Mozilla") })
        button("Трекеры").performClick()
        assertEquals(Blocking.TRACKERS, browser.blocking)
    }

    @Test
    fun `the password manager is chosen in Android`() {
        open()
        button("Выбрать менеджер паролей").performClick()
        val started = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, started.action)
    }
}
