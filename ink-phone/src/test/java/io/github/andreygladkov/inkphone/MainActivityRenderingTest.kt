package io.github.andreygladkov.inkphone

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Insets
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.pixels
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTabBar
import io.github.andreygladkov.inkphone.settings.SettingsActivity
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class MainActivityRenderingTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun tabsAndPageRowHideWhileKeyboardIsShown() {
        val root = contentRoot(launch())
        val bottom = tabBar(root).parent.parent.parent as View
        root.dispatchApplyWindowInsets(keyboardInsets(visible = true))
        assertEquals(View.GONE, bottom.visibility)
        root.dispatchApplyWindowInsets(keyboardInsets(visible = false))
        assertEquals(View.VISIBLE, bottom.visibility)
    }

    private fun keyboardInsets(visible: Boolean) = WindowInsets.Builder()
        .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, if (visible) KEYBOARD_PX else 0))
        .setVisible(WindowInsets.Type.ime(), visible)
        .build()

    @Test fun listsStartAtTheTopWithTheirSwitchInThePageRow() {
        val root = contentRoot(launch())
        val bar = tabBar(root)
        mapOf(Tab.CALL_LOG to listOf("Все", "Пропущенные"), Tab.FAVORITES to listOf("Избранное", "Быстрый набор")).forEach { (tab, options) ->
            bar.select(tab)
            render(root)
            assertEquals(boundsIn(root, content(root)).top, boundsIn(root, root.find<InkPagedList>().single { it.isShown }).top, "$tab")
            val (start, end) = options.map { option ->
                boundsIn(root, root.find<InkButton>().single { it.isShown && it.parent !== bar && it.contentDescription == option })
            }
            assertTrue(start.top >= boundsIn(root, bar).bottom && start.top == end.top, "$tab")
            assertTrue(start.right < root.width / 2 && end.left > root.width / 2, "$tab")
        }
    }

    @Test fun tabsFloatAsACompactCentredBlockAbovePageRow() {
        val root = contentRoot(launch())
        render(root)
        val density = context.resources.displayMetrics.density
        val bar = tabBar(root)
        val bounds = boundsIn(root, bar)
        assertTrue(bar.height <= 64 * density, "tab bar ${bar.height / density}dp")
        assertTrue(abs(bounds.centerX() - root.width / 2) <= 1 && bar.width < root.width, "$bounds")
        (0 until bar.childCount).forEach { assertTrue(bar.getChildAt(it).height >= 40 * density) }
        val settings = root.find<InkButton>().single { it.isShown && it.contentDescription == "Настройки" }
        assertTrue(boundsIn(root, settings).top >= bounds.bottom)
    }

    @Test fun selectedTabIsFilledFromTopToBottom() {
        val root = contentRoot(launch())
        val bitmap = render(root)
        val bar = tabBar(root)
        val tab = boundsIn(root, (0 until bar.childCount).map(bar::getChildAt).single { it.isSelected })
        assertEquals(Color.BLACK, bitmap.getPixel(tab.centerX(), tab.top))
        assertEquals(Color.BLACK, bitmap.getPixel(tab.centerX(), tab.bottom - 1))
    }

    @Test fun blackOnWhiteIsPureBlackAndWhite() {
        val bitmap = render(launch())
        assertPureBlackAndWhite(bitmap)
        assertEquals(Color.WHITE, bitmap.getPixel(0, 0))
    }

    @Test fun whiteOnBlackIsPureBlackAndWhite() {
        context.inkPrefs().edit { putBoolean(InkStyle.PREF_INVERTED, true) }
        val bitmap = render(launch())
        assertPureBlackAndWhite(bitmap)
        assertEquals(Color.BLACK, bitmap.getPixel(0, 0))
    }

    @Test fun pressedButtonIsPureBlackAndWhite() {
        val activity = launch()
        val root = contentRoot(activity)
        val unpressed = render(activity)
        tabBar(root).getChildAt(0).isPressed = true
        val pressed = render(activity)
        assertPureBlackAndWhite(pressed)
        assertTrue(blackPixels(pressed) > blackPixels(unpressed))
    }

    @Test fun tabLabelsFitWithoutTruncation() {
        context.inkPrefs().edit { putBoolean(InkTabBar.PREF_LABELS, true) }
        val root = contentRoot(launch())
        render(root)
        val bar = tabBar(root)
        (0 until bar.childCount).map { bar.getChildAt(it) as TextView }.forEach { tab ->
            val textWidth = tab.paint.measureText(tab.text.toString())
            assertTrue(textWidth <= tab.width - tab.totalPaddingLeft - tab.totalPaddingRight, "\"${tab.text}\" does not fit")
        }
    }

    @Test fun iconOnlyTabsArePureBlackAndWhite() {
        context.inkPrefs().edit { putBoolean(InkTabBar.PREF_LABELS, false) }
        val root = contentRoot(launch())
        val bitmap = render(root)
        assertPureBlackAndWhite(bitmap)
        val bar = tabBar(root)
        (0 until bar.childCount).map { bar.getChildAt(it) as TextView }.forEach { tab ->
            assertEquals(if (tab.isSelected) tab.contentDescription.toString() else "", tab.text.toString())
            assertTrue(!tab.contentDescription.isNullOrEmpty())
        }
    }

    @Test fun selectedTabIsInverted() {
        listOf(true, false).forEach { labels ->
            context.inkPrefs().edit { putBoolean(InkTabBar.PREF_LABELS, labels) }
            val root = contentRoot(launch())
            val bitmap = render(root)
            val bar = tabBar(root)
            val selected = bar.getChildAt(Tab.DIALER.ordinal)
            val unselected = bar.getChildAt(Tab.FAVORITES.ordinal)
            assertTrue(pixelsIn(bitmap, root, selected).count { it == Color.WHITE } > 0, "labels=$labels: no icon on selected tab")
            assertTrue(pixelsIn(bitmap, root, unselected).count { it == Color.BLACK } > 0, "labels=$labels: no icon on tab")
        }
    }

    @Test fun switchingTabsReusesScreensAndShowsOnlyOne() {
        val root = contentRoot(launch())
        val bar = tabBar(root)
        val content = content(root)
        bar.select(Tab.CONTACTS)
        val contacts = content.find<io.github.andreygladkov.inkphone.contacts.ContactsScreen>().single()
        bar.select(Tab.DIALER)
        bar.select(Tab.CONTACTS)
        assertTrue(contacts === content.find<io.github.andreygladkov.inkphone.contacts.ContactsScreen>().single())
        assertEquals(1, (0 until content.childCount).count { content.getChildAt(it).visibility == View.VISIBLE })
    }

    @Test fun tappedTabIsSelectedBeforeItsContentIsBuilt() {
        val root = contentRoot(launch())
        val bar = tabBar(root)
        val content = content(root)
        bar.getChildAt(Tab.FAVORITES.ordinal).performClick()
        assertEquals(Tab.FAVORITES, bar.selected)
        assertTrue(content.find<io.github.andreygladkov.inkphone.favorites.FavoritesScreen>().none { it.visibility == View.VISIBLE })
        idleUntil { content.find<io.github.andreygladkov.inkphone.favorites.FavoritesScreen>().any { it.visibility == View.VISIBLE } }
    }

    @Test fun otherTabsArePreparedInBackground() {
        val root = contentRoot(launch())
        val content = content(root)
        idleUntil { content.childCount == Tab.entries.size }
        assertEquals(1, (0 until content.childCount).count { content.getChildAt(it).visibility == View.VISIBLE })
    }

    @Test fun everyTabOpensSettingsFromTheMiddleOfItsPageRow() {
        val activity = launch()
        val root = contentRoot(activity)
        val bar = tabBar(root)
        Tab.entries.forEach { tab ->
            bar.select(tab)
            idleUntil { root.find<InkButton>().any { it.isShown && it.contentDescription == "Настройки" } }
            render(root)
            val gear = root.find<InkButton>().single { it.isShown && it.contentDescription == "Настройки" }
            assertTrue(abs(boundsIn(root, gear).centerX() - root.width / 2) <= 1, "$tab")
            assertTrue(boundsIn(root, gear).top > boundsIn(root, bar).bottom, "$tab")
            gear.performClick()
            assertEquals(SettingsActivity::class.java.name, shadowOf(activity).nextStartedActivity?.component?.className, "$tab")
        }
    }

    @Suppress("DEPRECATION")
    @Test fun backReturnsToTheTabTheAppOpenedOnBeforeClosing() {
        val activity = launch()
        val bar = tabBar(contentRoot(activity))
        bar.select(Tab.FAVORITES)
        activity.onBackPressed()
        assertEquals(Tab.DIALER, bar.selected)
        assertFalse(activity.isFinishing)
        activity.onBackPressed()
        assertTrue(activity.isFinishing)
    }

    @Test fun opensOnKeypadByDefault() {
        assertEquals(Tab.DIALER, tabBar(contentRoot(launch())).selected)
    }

    @Test fun reopensOnLastTab() {
        tabBar(contentRoot(launch())).select(Tab.CONTACTS)
        assertEquals(Tab.CONTACTS, tabBar(contentRoot(launch())).selected)
    }

    @Test fun antialiasedTextWouldBeCaughtAsGray() {
        val view = TextView(context).apply {
            text = "Контакты"
            textSize = 22f
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.WHITE)
        }
        assertTrue(render(view).pixels().any { it != Color.BLACK && it != Color.WHITE })
    }

    private fun launch(): Activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun content(root: ViewGroup): ViewGroup = (0 until root.childCount).map(root::getChildAt).filterIsInstance<FrameLayout>().single()

    private fun tabBar(root: ViewGroup): InkTabBar<Tab> = root.find<InkTabBar<Tab>>().single()

    private fun boundsIn(root: ViewGroup, view: View) = Rect(0, 0, view.width, view.height).also { root.offsetDescendantRectToMyCoords(view, it) }

    private fun render(activity: Activity) = render(contentRoot(activity))

    private fun pixelsIn(bitmap: Bitmap, root: ViewGroup, tab: View): IntArray {
        val bounds = boundsIn(root, tab)
        return IntArray(tab.width * tab.height).also { bitmap.getPixels(it, 0, tab.width, bounds.left, bounds.top, tab.width, tab.height) }
    }

    private fun blackPixels(bitmap: Bitmap) = bitmap.pixels().count { it == Color.BLACK }

    @Test fun sharedLookSettingsChangedWhileAwayRebuildTheScreenOnReturn() {
        listOf(InkTabBar.PREF_CHOSEN_NAME, InkPagedList.PREF_NUMBER_ICON).forEach { key ->
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            val shown = controller.get()
            controller.pause().stop()
            context.inkPrefs().edit(commit = true) { putBoolean(key, !context.inkPrefs().getBoolean(key, true)) }
            controller.restart().start().resume()
            shadowOf(Looper.getMainLooper()).idle()
            assertNotSame(shown, controller.get(), key)
        }
    }

    private companion object {
        const val KEYBOARD_PX = 700
    }
}
