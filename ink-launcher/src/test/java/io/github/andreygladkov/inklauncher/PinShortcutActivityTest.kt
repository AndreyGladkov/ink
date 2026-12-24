package io.github.andreygladkov.inklauncher

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inklauncher.home.AppKey
import io.github.andreygladkov.inklauncher.home.AppTile
import io.github.andreygladkov.inklauncher.home.LayoutStore
import io.github.andreygladkov.inklauncher.home.PinnedShortcut
import io.github.andreygladkov.inklauncher.ui.TileView
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class PinShortcutActivityTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LayoutStore(context)
    private var accepted = 0
    private var isValid = true

    @Test fun anAppsShortcutIsAskedAboutAndAddedToTheHomeScreen() {
        val activity = open()
        val root = contentRoot(activity)
        assertTrue(root.find<InkTextView>().any { it.text.toString() == "Добавить «Оплата» на главный экран?" })
        assertPureBlackAndWhite(render(root))
        press(activity, "На главный экран")
        assertTrue(activity.isFinishing)
        assertEquals(1, accepted)
        assertEquals(listOf(AppTile(1, bank, shortcut = PinnedShortcut("pay", "Оплата"))), store.load()!!.placed.map { it.tile })

        val home = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        assertEquals(listOf("Оплата"), contentRoot(home).find<TileView>().map { it.label })
    }

    @Test fun aShortcutAlreadyThereIsNotAddedTwice() {
        repeat(2) { press(open(), "На главный экран") }
        assertEquals(2, accepted)
        assertEquals(1, store.load()!!.placed.size)
    }

    @Test fun cancellingAddsNothing() {
        val activity = open()
        press(activity, "Отмена")
        assertTrue(activity.isFinishing)
        assertEquals(0, accepted)
        assertNull(store.load())
    }

    @Test fun aRequestAlreadyAnsweredClosesTheScreen() {
        isValid = false
        assertTrue(open().isFinishing)
        assertTrue(Robolectric.buildActivity(PinShortcutActivity::class.java).setup().get().isFinishing)
    }

    private fun press(activity: PinShortcutActivity, text: String) =
        contentRoot(activity).find<InkButton>().single { it.text.toString() == text }.performClick()

    private fun open(): PinShortcutActivity {
        val intent = Intent(LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT).putExtra(LauncherApps.EXTRA_PIN_ITEM_REQUEST, request())
        return Robolectric.buildActivity(PinShortcutActivity::class.java, intent).setup().get()
    }

    private fun request(): LauncherApps.PinItemRequest {
        val shortcut = ShortcutInfo.Builder(context, "pay").setShortLabel("Оплата").setActivity(ComponentName(bank.packageName, bank.className))
            .setIntent(Intent(Intent.ACTION_VIEW)).build()
        val service = Class.forName("android.content.pm.IPinItemRequest")
        val answers = Proxy.newProxyInstance(service.classLoader, arrayOf(service)) { _, method, _ ->
            when (method.name) {
                "isValid" -> isValid
                "accept" -> true.also { accepted++ }
                "getShortcutInfo" -> shortcut
                else -> null
            }
        }
        return LauncherApps.PinItemRequest::class.java.getDeclaredConstructor(service, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }.newInstance(answers, LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT)
    }

    private val bank get() = AppKey(context.packageName, "bank.Main")
}
