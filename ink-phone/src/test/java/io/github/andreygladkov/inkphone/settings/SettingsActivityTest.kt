package io.github.andreygladkov.inkphone.settings

import android.content.Context
import android.os.VibratorManager
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.acrossTabs
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.pages
import io.github.andreygladkov.ink.firstOnPages
import io.github.andreygladkov.ink.findOnPages
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.openTab
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkLicenseActivity
import io.github.andreygladkov.ink.ui.InkPagedList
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
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun launch() = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()

    private fun row(root: android.view.View, title: String) =
        root.firstOnPages<InkChoiceRow<*>> { (it.getChildAt(0) as android.widget.TextView).text.toString() == title }

    private fun option(row: InkChoiceRow<*>, label: String) = row.find<InkButton>().single { it.text.toString() == label }

    @Test fun opensWithoutContactsAccess() {
        io.github.andreygladkov.inkphone.contacts.FakeContactsProvider.reset()
        Robolectric.setupContentProvider(io.github.andreygladkov.inkphone.contacts.FakeContactsProvider::class.java, android.provider.ContactsContract.AUTHORITY)
        val root = contentRoot(launch())
        assertTrue(root.findOnPages<android.widget.TextView>().none { it.text.toString() == "Аккаунты в списке" })
    }

    @Test fun rendersPureBlackAndWhiteWithRoundedButtons() {
        val activity = launch()
        acrossTabs(activity) { contentRoot(activity).pages().toList() }.forEach { assertPureBlackAndWhite(render(it)) }
    }

    @Test fun defaultsAreSelected() {
        val activity = launch()
        assertTrue(option(row(contentRoot(activity), "Размер номера в наборе"), "27").isSelected)
        openTab(activity, "Общие")
        val root = contentRoot(activity)
        assertTrue(option(row(root, "Размер текста"), "18").isSelected)
        assertTrue(option(row(root, "Скругление кнопок"), "8").isSelected)
        assertTrue(option(row(root, "Клавиши набора"), "3").isSelected)
    }

    @Test fun theDialerRowsAreOnThePhoneTab() {
        val texts = contentRoot(launch()).findOnPages<android.widget.TextView>().map { it.text.toString() }
        assertTrue(listOf("Набор", "Размер номера в наборе", "Буквы на кнопках набора").all { it in texts }, "$texts")
    }

    @Test fun choosingTextSizeAndCornersIsSaved() {
        val activity = launch().also { openTab(it, "Общие") }
        option(row(contentRoot(activity), "Размер текста"), "22").performClick()
        assertEquals(22f, InkStyle.of(context).textSizeSp)
        option(row(contentRoot(activity), "Скругление кнопок"), "0").performClick()
        assertEquals(0f, InkStyle.of(context).cornerRadiusDp)
    }

    @Test fun weightAndListModeAreSaved() {
        val activity = launch().also { openTab(it, "Общие") }
        option(row(contentRoot(activity), "Толщина шрифта"), "Плотный").performClick()
        assertEquals(600, InkStyle.of(context).weight)
        option(row(contentRoot(activity), "Списки"), "Прокрутка").performClick()
        assertTrue(context.inkPrefs().getBoolean(io.github.andreygladkov.ink.ui.InkPagedList.PREF_SCROLL, false))
    }

    @Test fun recreatingAfterAStyleChangeKeepsThePage() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val root = contentRoot(controller.get())
        root.pages().drop(1).first()
        val firstShown = root.find<InkPagedList>().single().firstPosition
        controller.recreate()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val list = contentRoot(controller.get()).find<InkPagedList>().single()
        assertEquals(1, list.page)
        assertEquals(firstShown, list.firstPosition)
    }

    @Test fun aboutShowsVersionAndLicenses() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get().also { openTab(it, "О приложении") }
        val root = contentRoot(activity)
        val texts = root.findOnPages<android.widget.TextView>().map { it.text.toString() }
        assertTrue(texts.any { it.startsWith("Версия ") }, texts.toString())
        assertTrue("Шрифт Noto Emoji — SIL Open Font License 1.1" in texts)
        root.pages().forEach { assertPureBlackAndWhite(render(it)) }
    }

    @Test fun licenseScreenShowsBundledText() {
        val intent = InkLicenseActivity.intent(context, "OFL-1.1.txt")
        val root = contentRoot(Robolectric.buildActivity(InkLicenseActivity::class.java, intent).setup().get())
        assertTrue(root.findOnPages<android.widget.TextView>().any { "SIL Open Font License" in it.text })
    }

    @Test fun choosingVibrationSavesAndPlaysIt() {
        val root = contentRoot(launch().also { openTab(it, "Общие") })
        option(row(root, "Клавиши набора"), "5").performClick()
        assertEquals(5, context.inkPrefs().getInt(HapticChannel.KEYS.prefKey, -1))
        val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
        assertEquals(48L, shadowOf(vibrator).milliseconds)
    }
}
