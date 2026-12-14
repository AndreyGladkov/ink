package io.github.andreygladkov.inkclock.settings

import android.app.Activity
import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.acrossTabs
import io.github.andreygladkov.ink.pages
import io.github.andreygladkov.ink.firstOnPages
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.openTab
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkLicenseActivity
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkclock.BuildConfig
import io.github.andreygladkov.inkclock.ClockPrefs
import io.github.andreygladkov.inkclock.pomodoro.PomodoroPlan
import io.github.andreygladkov.inkclock.pomodoro.PomodoroStore
import org.junit.runner.RunWith
import org.robolectric.Robolectric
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
class SettingsActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun showsEverySectionInPureBlackAndWhite() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java, SettingsActivity.intent(context)).setup().get()
        val texts = acrossTabs(activity) { texts(activity) }
        listOf("Будильник", "Откладывать на", "Звонить не дольше", "Помодоро", "Длинный перерыв после", "Цель на день", "Заставка", "Ink Clock не выбрана заставкой.", "Отображение", "Вибрация", "Ink Clock")
            .forEach { assertTrue(it in texts, "missing $it in $texts") }
        acrossTabs(activity) { contentRoot(activity).pages().toList() }.forEach { assertPureBlackAndWhite(render(it)) }
    }

    @Test fun theSnoozeLengthIsRemembered() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java, SettingsActivity.intent(context)).setup().get()
        contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == "5 мин" }.performClick()
        assertEquals(5, ClockPrefs.snoozeMinutes(context))
        assertEquals(10, ClockPrefs.ringMinutes(context))
    }

    @Test fun thePomodoroPlanIsRemembered() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java, SettingsActivity.intent(context)).setup().get()
        contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == "50 мин" }.performClick()
        assertEquals(PomodoroPlan(workMinutes = 50), PomodoroStore.of(context).plan())
    }

    @Test fun theScreensaverButtonOpensTheSystemChoice() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java, SettingsActivity.intent(context)).setup().get()
        contentRoot(activity).firstOnPages<InkButton> { it.text.toString() == "Выбрать заставку" }.performClick()
        assertEquals(Settings.ACTION_DREAM_SETTINGS, shadowOf(activity).nextStartedActivity.action)
    }

    @Test fun aboutShowsTheVersionAndTheLicenses() {
        val about = Robolectric.buildActivity(SettingsActivity::class.java).setup().get().also { openTab(it, "О приложении") }
        assertTrue(texts(about).contains("Версия ${BuildConfig.VERSION_NAME}"))
        contentRoot(about).firstOnPages<InkButton> { it.text.toString().startsWith("Иконки Material") }.performClick()
        val license = Robolectric.buildActivity(InkLicenseActivity::class.java, shadowOf(about).nextStartedActivity).setup().get()
        assertTrue(texts(license).joinToString("\n").let { it.contains("Apache License") && it.length > 1000 })
    }

    @Test fun returningWithNothingChangedKeepsThePageAsDrawn() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val shown = contentRoot(controller.get()).pages().first().find<InkButton>().first()
        controller.pause().resume()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(shown.isAttachedToWindow)
    }

    private fun texts(activity: Activity) = contentRoot(activity).findOnPages<InkTextView>().map { it.text.toString() }
}
