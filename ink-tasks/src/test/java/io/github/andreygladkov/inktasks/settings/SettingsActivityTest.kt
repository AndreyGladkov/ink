package io.github.andreygladkov.inktasks.settings

import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.tabLabels
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.openTab
import io.github.andreygladkov.ink.ui.InkTextView
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class SettingsActivityTest {
    @Test fun settingsHaveTheStorageThenTheSharedTabs() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertEquals(listOf("Задачи", "Общие", "О приложении"), tabLabels(activity))
        assertTrue(contentRoot(activity).findOnPages<InkTextView>().any { it.text.toString() == "Хранение" })
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun aboutNamesTheAppAndWhatItDoesWithData() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get().also { openTab(it, "О приложении") }
        val texts = contentRoot(activity).findOnPages<InkTextView>().map { it.text.toString() }
        assertTrue(texts.any { it.startsWith("Ink Tasks не ходит в интернет") }, "$texts")
    }
}
