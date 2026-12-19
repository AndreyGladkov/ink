package io.github.andreygladkov.ink.ui

import android.app.Activity
import android.app.Application
import android.content.pm.PackageInfo
import android.os.Looper
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.R
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.firstOnPages
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.openTab
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.selectedTab
import io.github.andreygladkov.ink.tabLabels
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class AppSettingsActivity : InkSettingsActivity() {
    override val appTab = AppTab(R.string.settings, R.drawable.ic_settings) { item { InkSettings.hint(this@AppSettingsActivity, "Своя настройка") } }

    override fun aboutNotes() = listOf("Заметка о приложении")
}

class SharedOnlySettingsActivity : InkSettingsActivity() {
    override fun aboutNotes() = emptyList<String>()
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class InkSettingsActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun theAppsOwnTabOpensFirstWithTheSharedTabsAfterIt() {
        val activity = open(AppSettingsActivity::class.java)
        assertEquals(listOf("Настройки", "Общие", "О приложении"), tabLabels(activity))
        assertEquals("Настройки", selectedTab(activity))
        assertTrue("Своя настройка" in texts(activity))
        assertPureBlackAndWhite(render(contentRoot(activity)))
    }

    @Test fun withoutSettingsOfItsOwnAnAppOpensOnTheGeneralTab() {
        val activity = open(SharedOnlySettingsActivity::class.java)
        assertEquals(listOf("Общие", "О приложении"), tabLabels(activity))
        assertTrue("Размер текста" in texts(activity))
    }

    @Test fun theGeneralTabHasTheDisplayRowsInOneOrderThenVibration() {
        val activity = open(AppSettingsActivity::class.java)
        openTab(activity, "Общие")
        val shown = texts(activity)
        val expected = listOf("Отображение", "Размер текста", "Толщина шрифта", "Списки", "Скругление кнопок", "Цвета", "Подписи вкладок",
            "Название выбранной вкладки", "Значок настроек под номером страницы", "Вибрация", "Кнопки")
        assertEquals(expected, shown.filter { it in expected })
        assertFalse("Своя настройка" in shown)
    }

    @Test fun theA9TabIsShownOnlyWithTheA9Service() {
        shadowOf(context.packageManager).installPackage(PackageInfo().apply { packageName = "com.lmqr.ha9_comp_service" })
        val activity = open(AppSettingsActivity::class.java)
        assertEquals(listOf("Настройки", "Общие", "A9", "О приложении"), tabLabels(activity))
        openTab(activity, "A9")
        assertTrue(texts(activity).containsAll(listOf(context.getString(R.string.a9_hint), "Полная перерисовка каждые N страниц")))
    }

    @Test fun theChosenTabIsKeptWhenAStyleChangeRecreatesTheScreen() {
        val controller = Robolectric.buildActivity(AppSettingsActivity::class.java).setup()
        openTab(controller.get(), "Общие")
        controller.recreate()
        assertEquals("Общие", selectedTab(controller.get()))
        assertTrue("Размер текста" in texts(controller.get()))
    }

    @Test fun theAboutTabShowsTheNotesAndOpensALicense() {
        val activity = open(AppSettingsActivity::class.java)
        openTab(activity, "О приложении")
        assertTrue("Заметка о приложении" in texts(activity))
        contentRoot(activity).firstOnPages<InkButton> { it.text.toString().startsWith("Иконки Material") }.performClick()
        val license = Robolectric.buildActivity(InkLicenseActivity::class.java, shadowOf(activity).nextStartedActivity).setup().get()
        assertTrue(texts(license).joinToString("\n").let { it.contains("Apache License") && it.length > 1000 })
    }

    @Test fun backSitsAtTheStartOfThePageRowUnderTheTabsAndThereIsNoHeader() {
        val activity = open(AppSettingsActivity::class.java)
        val root = contentRoot(activity)
        render(root)
        assertTrue(root.find<InkTextView>().none { it.tag == "ink_header_title" })
        val back = root.find<InkButton>().single { it.contentDescription == "Назад" }
        val tabs = root.find<InkTabBar<*>>().single()
        assertTrue(IntArray(2).also(back::getLocationInWindow)[1] > IntArray(2).also(tabs::getLocationInWindow)[1])
        assertEquals(0, IntArray(2).also(back::getLocationInWindow)[0])
        back.performClick()
        assertTrue(activity.isFinishing)
    }

    private fun open(type: Class<out InkSettingsActivity>) = Robolectric.buildActivity(type).setup().get()

    private fun texts(activity: Activity) = contentRoot(activity).findOnPages<InkTextView>().map { it.text.toString() }

    @Test fun aLookChangedInAnotherAppRebuildsTheScreenOnReturnOnTheSameTab() {
        val controller = Robolectric.buildActivity(AppSettingsActivity::class.java).setup()
        val shown = controller.get()
        openTab(shown, "Общие")
        controller.pause().stop()
        context.inkPrefs().edit(commit = true) { putFloat(InkStyle.PREF_TEXT_SIZE_SP, 22f) }
        controller.restart().start().resume()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotSame(shown, controller.get())
        assertEquals("Общие", selectedTab(controller.get()))
    }
}
