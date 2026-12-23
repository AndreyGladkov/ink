package io.github.andreygladkov.inkphone.dialer

import android.text.style.RelativeSizeSpan
import android.text.Spanned
import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.provider.ContactsContract
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_HEIGHT
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_WIDTH
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.ink.inkPrefs
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkphone.MainActivity
import io.github.andreygladkov.inkphone.Tab
import io.github.andreygladkov.inkphone.contacts.FakeContactsProvider
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowRoleManager
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS)
class DialerScreenTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setUp() {
        FakeContactsProvider.reset()
        FakeContactsProvider.addContact(1, "Иван Петров", phones = listOf("+7 701 111 22 33"))
        FakeContactsProvider.addContact(2, "Пётр Иванов", phones = listOf("+7 702 222 33 44"))
        listOf("Галина", "Гена", "Игорь", "Илья").forEachIndexed { i, name ->
            FakeContactsProvider.addContact(10L + i, name, phones = listOf("+7 705 000 00 0$i"))
        }
        Robolectric.setupContentProvider(FakeContactsProvider::class.java, ContactsContract.AUTHORITY)
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CONTACTS)
        context.inkPrefs().edit { putString("last_tab", Tab.DIALER.name) }
    }

    @Test fun asksToBecomeDefaultDialer() {
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        assertTrue(root.find<InkButton>().any { it.isShown && it.text.toString() == "Сделать по умолчанию" })
        assertPureBlackAndWhite(render(root))
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun onASmallScreenTheKeypadShrinksSoTheCallButtonStaysAboveTheTabs() {
        Shadow.extract<ShadowRoleManager>(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_DIALER)
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        render(root, SMALL_WIDTH, SMALL_HEIGHT)
        fun top(view: View) = IntArray(2).also(view::getLocationInWindow)[1]
        val call = root.find<InkButton>().single { it.isShown && it.text.toString() == "Вызов" }
        val tabs = root.find<InkButton>().filter { it.isShown && it.contentDescription == "Набор" }.minOf(::top)
        assertTrue(top(call) + call.height <= tabs, "call ends at ${top(call) + call.height}, tabs start at $tabs")
        val two = root.find<InkButton>().single { it.contentDescription == "2" }
        assertTrue(two.layout.height <= two.height - two.totalPaddingTop - two.totalPaddingBottom, "the key's label is cut")
        assertPureBlackAndWhite(render(root, SMALL_WIDTH, SMALL_HEIGHT))
    }

    @Test fun typingShowsT9SuggestionsAndTapFillsNumber() {
        Shadow.extract<ShadowRoleManager>(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_DIALER)
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        press(root, '4')
        press(root, '2')
        press(root, '2')
        idleUntil { suggestions(root).size == 2 }
        assertEquals(listOf("Иван Петров\n+7 701 111 22 33", "Пётр Иванов\n+7 702 222 33 44"), suggestions(root))
        assertEquals("422", number(root))
        assertPureBlackAndWhite(render(root))
        root.find<InkButton>().first { it.text.toString().startsWith("Пётр Иванов") }.performClick()
        assertEquals("+7 702 222 33 44", number(root))
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun aSmallScreenKeepsRoomForASuggestionAndTheLettersOnTheKeys() {
        Shadow.extract<ShadowRoleManager>(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_DIALER)
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        render(root, SMALL_WIDTH, SMALL_HEIGHT)
        press(root, '4')
        idleUntil { suggestions(root).isNotEmpty() }
        val row = root.find<InkButton>().first { it.isShown && "\n+" in it.text.toString() }
        val room = generateSequence(row as View) { it.parent as? View }.first { it is InkPagedList }
        assertTrue(row.layout.height + row.totalPaddingTop + row.totalPaddingBottom <= room.height, "row ${row.layout.height}, room ${room.height}")
        assertTrue("АБВГ" in key(root, '2').text.toString(), key(root, '2').text.toString())
        assertPureBlackAndWhite(render(root, SMALL_WIDTH, SMALL_HEIGHT))
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun aSmallScreenKeepsTheButtonThatMakesTheAppDefault() {
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        val systemBars = (72 * context.resources.displayMetrics.density).toInt()
        render(root, SMALL_WIDTH, SMALL_HEIGHT - systemBars)
        val button = root.find<InkButton>().single { it.isShown && it.text.toString() == "Сделать по умолчанию" }
        val banner = button.parent as View
        assertTrue(button.top >= 0 && button.bottom <= banner.height && button.height >= 48 * context.resources.displayMetrics.density, "button ${button.top}..${button.bottom} in ${banner.height}")
    }

    @Test fun fourSuggestionsFitAboveKeypad() {
        Shadow.extract<ShadowRoleManager>(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_DIALER)
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        press(root, '4')
        idleUntil { suggestions(root).size == 4 }
        assertPureBlackAndWhite(render(root))
    }

    @Test fun defaultDialerAsksForCallPermissionsOnce() {
        Shadow.extract<ShadowRoleManager>(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_DIALER)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val requested = shadowOf(activity).lastRequestedPermission
        assertTrue(Manifest.permission.READ_PHONE_STATE in requested!!.requestedPermissions)
    }

    @Test fun longPressZeroTypesPlus() {
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        val zero = key(root, '0')
        press(root, '0')
        zero.performLongClick()
        assertEquals("+", number(root))
    }

    @Test fun dialIntentPrefillsNumber() {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+77015550000"))
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java, intent).setup().get())
        assertEquals("+77015550000", number(root))
    }

    @Test fun russianSystemShowsCyrillicOnKeys() {
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        assertEquals("2\nABC АБВГ", key(root, '2').text.toString())
    }

    @Test fun latinChoiceHidesCyrillicOnKeys() {
        context.inkPrefs().edit { putString(KeypadLetters.PREF, KeypadLetters.LATIN.name) }
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        idleUntil { key(root, '2').text.toString() == "2\nABC" }
        assertPureBlackAndWhite(render(root))
    }

    @Test @Config(qualifiers = "en-w366dp-h732dp-360dpi")
    fun englishSystemWithLatinContactsHidesCyrillicOnKeys() {
        FakeContactsProvider.reset()
        FakeContactsProvider.addContact(1, "Anna Smith", phones = listOf("+1 555 0100"))
        Shadow.extract<ShadowRoleManager>(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_DIALER)
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        press(root, '2')
        idleUntil { suggestions(root).isNotEmpty() }
        assertEquals("2\nABC", key(root, '2').text.toString())
    }

    @Test @Config(qualifiers = "en-w366dp-h732dp-360dpi")
    fun englishSystemWithCyrillicContactShowsCyrillicOnKeys() {
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        idleUntil { key(root, '2').text.toString() == "2\nABC АБВГ" }
    }

    @Test fun theKeysKeepTheirLettersAtEveryTextSize() {
        InkStyle.TEXT_SIZES_SP.forEach { size ->
            context.inkPrefs().edit { putFloat(InkStyle.PREF_TEXT_SIZE_SP, size) }
            val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
            render(root)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("АБВГ" in key(root, '2').text.toString(), "text size $size: ${key(root, '2').text}")
        }
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun lettersMoveBesideTheDigitOnAKeypadLaidOutShortFromTheStart() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val pad = DialPad(activity, object : DialPad.Listener {})
        val height = (160 * context.resources.displayMetrics.density).toInt()
        activity.setContentView(FrameLayout(activity).apply { addView(pad, FrameLayout.LayoutParams(SMALL_WIDTH, height)) })
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("2 ABC АБВГ", key(pad, '2').text.toString())
    }

    @Test fun keypadKeysHaveBorders() {
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        assertTrue("0123456789*#".all { key(root, it).isBordered })
    }

    @Test fun settingsSitInThePageRowAndNotOnTheKeypadScreen() {
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        assertTrue(root.find<DialerScreen>().single().find<InkButton>().none { it.contentDescription == "Настройки" })
        assertEquals(1, root.find<InkButton>().count { it.isShown && it.contentDescription == "Настройки" })
    }

    @Test fun moreMatchesThanFitArePagedWithThePageRow() {
        Shadow.extract<ShadowRoleManager>(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_DIALER)
        (10L..30L).forEach { FakeContactsProvider.addContact(it, "Илья $it", phones = listOf("+7 700 000 00 ${it}")) }
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        press(root, '4')
        idleUntil { root.find<InkButton>().any { it.isShown && it.contentDescription == "Следующая страница" } }
        val counted = Regex("1 / \\d+")
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        val pages = root.find<InkTextView>().single { it.isShown && it.text.matches(counted) }
        assertTrue(pages.text.toString() != "1 / 1", pages.text.toString())
    }

    @Test fun dialedNumberStaysLargerThanKeyDigitsAtEveryTextSize() {
        InkStyle.TEXT_SIZES_SP.forEach { size ->
            context.inkPrefs().edit { putFloat(InkStyle.PREF_TEXT_SIZE_SP, size) }
            val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
            val digit = key(root, '5').textSize * InkStyle.TITLE_SCALE
            val dialed = root.find<InkTextView>().first { it.isSingleLine() }.textSize
            assertTrue(dialed > digit, "text size $size: number $dialed, key digit $digit")
        }
    }

    @Test fun numberScaleDefaultsToDisplayScale() {
        assertEquals(InkStyle.DISPLAY_SCALE, DialerScreen.numberScale(context.inkPrefs()))
    }

    @Test fun legacyNumberSizeMapsToNearestScaleUntilSaved() {
        val prefs = context.inkPrefs()
        prefs.edit {
            putFloat(InkStyle.PREF_TEXT_SIZE_SP, 18f)
            putFloat("dialer_number_size_sp", 32f)
        }
        assertEquals(1.75f, DialerScreen.numberScale(prefs))
        DialerScreen.saveNumberScale(prefs, 2f)
        assertEquals(2f, DialerScreen.numberScale(prefs))
        assertTrue(!prefs.contains("dialer_number_size_sp"))
    }

    private fun key(root: View, key: Char) = root.find<InkButton>().single { it.contentDescription == key.toString() }

    private fun press(root: View, key: Char) {
        val button = key(root, key)
        val now = SystemClock.uptimeMillis()
        button.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 5f, 5f, 0))
        button.dispatchTouchEvent(MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, 5f, 5f, 0))
    }

    private fun suggestions(root: View) = root.find<InkButton>().filter { it.isShown && it.contentDescription == null }
        .map { it.text.toString() }.filter { "\n+" in it }

    private fun number(root: View) = root.find<InkTextView>().first { it.isSingleLine() }.text.toString()

    private fun InkTextView.isSingleLine() = maxLines == 1 && this !is InkButton

    @Test fun theCallButtonStandsAtTheBottomUnderTheBanner() {
        val root = contentRoot(Robolectric.buildActivity(MainActivity::class.java).setup().get())
        render(root)
        val screen = root.find<DialerScreen>().single()
        val call = screen.find<InkButton>().single { it.text.toString() == "Вызов" }
        assertEquals(screen.height - screen.paddingBottom, call.bottom)
    }

    @Config(qualifiers = SMALL_QUALIFIERS)
    @Test fun cyrillicTurnedOnLaterLooksAsIfItWasThereFromTheStart() {
        InkStyle.TEXT_SIZES_SP.forEach { size ->
            context.inkPrefs().edit { putFloat(InkStyle.PREF_TEXT_SIZE_SP, size) }
            for (heightDp in 140..240 step 20) {
                fun pad(cyrillicAtFirst: Boolean) = Robolectric.buildActivity(Activity::class.java).setup().get().let { activity ->
                    DialPad(activity, object : DialPad.Listener {}).apply {
                        showsCyrillic = cyrillicAtFirst
                        val height = (heightDp * resources.displayMetrics.density).toInt()
                        activity.setContentView(FrameLayout(activity).also { it.addView(this, FrameLayout.LayoutParams(SMALL_WIDTH, height)) })
                        shadowOf(Looper.getMainLooper()).idle()
                        showsCyrillic = true
                    }
                }
                fun look(pad: DialPad) = "0123456789".map { key ->
                    val text = key(pad, key).text as Spanned
                    text.toString() to text.getSpans(0, text.length, RelativeSizeSpan::class.java).map { it.sizeChange }
                }
                assertEquals(look(pad(true)), look(pad(false)), "$heightDp dp at $size")
            }
        }
    }
}
