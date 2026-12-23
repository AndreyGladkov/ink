package io.github.andreygladkov.ink.ui

import android.content.Context
import android.os.Looper
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.A9_WIDTH
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InkTabBarTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private enum class Tab(override val title: Int, override val icon: Int) : InkTab {
        BACK(R.string.back, R.drawable.ic_arrow_back),
        SETTINGS(R.string.settings, R.drawable.ic_settings),
        NEXT(R.string.page_next, R.drawable.ic_page_down),
    }

    private fun bar(showLabels: Boolean) = InkTabBar(context, Tab.entries, showLabels, onSelect = {}, floating = true).apply {
        select(Tab.SETTINGS)
        render(this, A9_WIDTH, 300)
    }

    @Test fun floatingIconsNameOnlyTheChosenTabAndFillItWhole() {
        val buttons = bar(showLabels = false).find<InkButton>()
        assertEquals(listOf("", "Настройки", ""), buttons.map { it.text.toString() })
        assertEquals(listOf("Назад", "Настройки", "Следующая страница"), buttons.map { it.contentDescription.toString() })
        assertTrue(buttons.none { it.isPlated })
    }

    @Test fun theRoomBesideTheTabsTurnsToTheNextOneAndShowsAStopPastTheLast() {
        val chosen = mutableListOf<Tab>()
        val bar = InkTabBar(context, Tab.entries, false, onSelect = { chosen += it }, floating = true)
        val row = InkTabRow(context, bar)
        bar.select(Tab.BACK)
        val (before, after) = row.find<InkButton>().filter { it.contentDescription == "Предыдущая вкладка" || it.contentDescription == "Следующая вкладка" }
        after.performClick()
        after.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Tab.NEXT, bar.selected)
        assertEquals(0, after.icon)
        after.performClick()
        assertEquals(R.drawable.ic_stop, after.icon)
        before.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Tab.SETTINGS, bar.selected)
        assertEquals(0, after.icon)
    }

    @Test fun theChosenTabsNameCanBeTurnedOff() {
        context.inkPrefs().edit(commit = true) { putBoolean(InkTabBar.PREF_CHOSEN_NAME, false) }
        assertTrue(bar(showLabels = false).find<InkButton>().all { it.text.isEmpty() })
    }

    private enum class LongTab(override val title: Int, override val icon: Int) : InkTab {
        CHOSEN_NAME(R.string.settings_tab_chosen_name, R.drawable.ic_settings),
        LABELS(R.string.settings_tab_labels, R.drawable.ic_settings),
        NEXT(R.string.page_next, R.drawable.ic_page_down),
        PREV(R.string.page_prev, R.drawable.ic_page_up),
    }

    @Test fun floatingWordsShrinkToFitTheScreen() {
        val bar = InkTabBar(context, LongTab.entries, true, onSelect = {}, floating = true)
        render(bar, A9_WIDTH, 300)
        val buttons = bar.find<InkButton>()
        assertTrue(buttons.first().textScale < InkStyle.SECONDARY_SCALE)
        assertTrue(buttons.sumOf { it.width } <= A9_WIDTH - bar.paddingLeft - bar.paddingRight, "${buttons.map { it.width }}")
        buttons.forEach { assertTrue(it.layout.getLineWidth(0) <= it.width - it.totalPaddingLeft - it.totalPaddingRight, it.text.toString()) }
    }

    @Test fun theNamedTabCarriesItsCountInTheNameAndTheOthersInABadge() {
        val bar = bar(showLabels = false)
        Tab.entries.forEach { bar.setBadge(it, 8) }
        assertEquals(listOf("", "Настройки 8", ""), bar.find<InkButton>().map { it.text.toString() })
        assertEquals(listOf("8", null, "8"), bar.find<InkButton>().map { it.badge })
        bar.select(Tab.NEXT)
        assertEquals(listOf("8", "8", null), bar.find<InkButton>().map { it.badge })
        bar.setBadge(Tab.NEXT, 0)
        assertEquals("Следующая страница", bar.find<InkButton>().last().text.toString())
    }

    @Test fun aChosenTabWithoutANameKeepsItsBadge() {
        context.inkPrefs().edit(commit = true) { putBoolean(InkTabBar.PREF_CHOSEN_NAME, false) }
        val bar = bar(showLabels = false)
        bar.setBadge(Tab.SETTINGS, 8)
        assertEquals(listOf(null, "8", null), bar.find<InkButton>().map { it.badge })
    }
}
