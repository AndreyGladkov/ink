package io.github.andreygladkov.ink.shared

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ProviderInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.BadParcelableException
import android.os.Bundle
import android.os.Looper
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.eink.A9Panel
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.haptics.HapticChannel
import io.github.andreygladkov.ink.inkPrefs
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OtherInkAppProvider : ContentProvider() {
    private var authority: String? = null

    override fun attachInfo(context: Context?, info: ProviderInfo?) {
        authority = info?.authority
        super.attachInfo(context, info)
    }

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        calls++
        return served[authority]
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        val served = mutableMapOf<String?, Bundle>()
        var calls = 0
    }
}

@RunWith(RobolectricTestRunner::class)
class SharedSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = context.inkPrefs()

    @Test fun aChangeSendsOnlyWhatItChangedAndOnlyToTheOtherInkApps() {
        listOf("io.github.andreygladkov.inkclock", "com.example.stranger", context.packageName).forEach(::installReceiver)
        SharedSettings.edit(context) { putFloat(InkStyle.PREF_TEXT_SIZE_SP, 22f) }

        val sent = sentBroadcasts()
        assertEquals(listOf("io.github.andreygladkov.inkclock"), sent.map { it.`package` })
        assertEquals(22f, sent.single().getFloatExtra(InkStyle.PREF_TEXT_SIZE_SP, 0f))
        assertFalse(sent.single().hasExtra(InkStyle.PREF_WEIGHT))
        assertTrue(sent.single().flags and Intent.FLAG_INCLUDE_STOPPED_PACKAGES != 0)
        assertEquals(22f, InkStyle.of(context).textSizeSp)
    }

    @Test fun choosingTheSameValueAgainSendsNothing() {
        installReceiver("io.github.andreygladkov.inkclock")
        SharedSettings.edit(context) { putFloat(InkStyle.PREF_TEXT_SIZE_SP, InkStyle.DEFAULT_TEXT_SIZE_SP) }
        assertTrue(sentBroadcasts().isEmpty())
    }

    @Test fun aSettingNobodyChangedSinceTheUpdateIsNotTaken() {
        prefs.edit(commit = true) { putBoolean(InkStyle.PREF_INVERTED, true) }
        val othersDefaults = Robolectric.setupContentProvider(SharedSettingsProvider::class.java, "other.sharedsettings")
            .call(SharedSettings.METHOD_GET, null, null)!!.apply { putBoolean(InkStyle.PREF_INVERTED, false) }
        assertFalse(SharedSettings.adopt(context) { othersDefaults })
        assertTrue(SharedSettings.adopt(context) { sentBy(-1_000) { putFloat(InkStyle.PREF_CORNER_RADIUS_DP, 0f) } })
        assertTrue(InkStyle.of(context).inverted)
    }

    @Test fun eachSettingIsTakenWhenNewerThanThisAppsOwn() {
        SharedSettings.edit(context) { putInt(InkStyle.PREF_WEIGHT, 400) }
        later()
        assertTrue(SharedSettings.adopt(context) { sentBy(0) { putInt(InkStyle.PREF_WEIGHT, 600) } })
        assertEquals(600, InkStyle.of(context).weight)

        val mixed = sentBy(-60_000) { putInt(InkStyle.PREF_WEIGHT, 500) }.apply {
            putFloat(InkStyle.PREF_TEXT_SIZE_SP, 24f)
            putLong(STAMP + InkStyle.PREF_TEXT_SIZE_SP, System.currentTimeMillis())
        }
        assertTrue(SharedSettings.adopt(context) { mixed })
        assertEquals(600, InkStyle.of(context).weight)
        assertEquals(24f, InkStyle.of(context).textSizeSp)
    }

    @Test fun aValueOutsideItsChoicesIsLeftAsItWas() {
        val settings = sentBy(-1_000) {
            putFloat(InkStyle.PREF_TEXT_SIZE_SP, 99f)
            putInt(A9Panel.PREF_CLEAR_EVERY_PAGES, 7)
            putString(InkStyle.PREF_WEIGHT, "600")
            putInt(HapticChannel.BUTTONS.prefKey, 5)
        }
        assertTrue(SharedSettings.adopt(context) { settings })
        assertEquals(InkStyle.DEFAULT_TEXT_SIZE_SP, InkStyle.of(context).textSizeSp)
        assertEquals(0, prefs.getInt(A9Panel.PREF_CLEAR_EVERY_PAGES, 0))
        assertEquals(InkStyle.DEFAULT_WEIGHT, InkStyle.of(context).weight)
        assertEquals(5, prefs.getInt(HapticChannel.BUTTONS.prefKey, 0))
    }

    @Test fun aStampFromTheFutureDoesNotHoldBackLaterChanges() {
        val forged = Bundle().apply {
            putBoolean(InkStyle.PREF_INVERTED, true)
            putLong(STAMP + InkStyle.PREF_INVERTED, Long.MAX_VALUE)
        }
        assertTrue(SharedSettings.adopt(context) { forged })
        later()
        assertTrue(SharedSettings.adopt(context) { sentBy(0) { putBoolean(InkStyle.PREF_INVERTED, false) } })
        assertFalse(InkStyle.of(context).inverted)

        installReceiver("io.github.andreygladkov.inkclock")
        SharedSettings.edit(context) { putBoolean(InkStyle.PREF_INVERTED, true) }
        assertTrue(sentBroadcasts().single().getLongExtra(STAMP + InkStyle.PREF_INVERTED, 0) in 1..System.currentTimeMillis() + 1)
    }

    @Test fun settingsThatCannotBeReadAreTakenAsNothing() {
        assertFalse(SharedSettings.adopt(context) { throw BadParcelableException("ClassNotFoundException when unmarshalling") })
        assertEquals(InkStyle(), InkStyle.of(context))
    }

    @Test fun theAppsOwnVibrationChannelsStayItsOwn() {
        prefs.edit(commit = true) { putInt(HapticChannel.KEYS.prefKey, 1) }
        assertFalse(SharedSettings.snapshot(context).containsKey(HapticChannel.KEYS.prefKey))
    }

    @Test fun theReceiverTakesWhatAnotherAppSentUnderItsAction() {
        val settings = sentBy(-1_000) { putFloat(InkStyle.PREF_CORNER_RADIUS_DP, 0f) }
        SharedSettingsReceiver().onReceive(context, Intent("other.ACTION").putExtras(settings))
        assertEquals(InkStyle.DEFAULT_CORNER_RADIUS_DP, InkStyle.of(context).cornerRadiusDp)
        SharedSettingsReceiver().onReceive(context, Intent(SharedSettings.ACTION).putExtras(settings))
        assertEquals(0f, InkStyle.of(context).cornerRadiusDp)
    }

    @Test fun theProviderHandsOutThisAppsSettings() {
        SharedSettings.edit(context) { putBoolean(InkStyle.PREF_INVERTED, true) }
        Robolectric.setupContentProvider(SharedSettingsProvider::class.java, "test.sharedsettings")
        val served = context.contentResolver.call("test.sharedsettings", SharedSettings.METHOD_GET, null, null)!!
        assertTrue(served.getBoolean(InkStyle.PREF_INVERTED))
        assertTrue(served.getLong(STAMP + InkStyle.PREF_INVERTED) > 0)
    }

    @Test fun onItsFirstRunAnAppTakesTheNewestOfEachSettingFromTheOthersOnce() {
        serve("inkclock", sentBy(-3_000) { putFloat(InkStyle.PREF_TEXT_SIZE_SP, 20f) }.apply {
            putInt(InkStyle.PREF_WEIGHT, 600)
            putLong(STAMP + InkStyle.PREF_WEIGHT, System.currentTimeMillis() - 1_000)
        })
        serve("inknotes", sentBy(-2_000) { putFloat(InkStyle.PREF_TEXT_SIZE_SP, 24f) })

        assertTrue(SharedSettings.pullOnce(context))
        assertEquals(24f, InkStyle.of(context).textSizeSp)
        assertEquals(600, InkStyle.of(context).weight)
        assertEquals(2, OtherInkAppProvider.calls)

        assertFalse(SharedSettings.pullOnce(context))
        assertEquals(2, OtherInkAppProvider.calls)
    }

    @Test fun whenNoOtherAppAnswersItAsksAgainNextTime() {
        installProvider("io.github.andreygladkov.inkclock")
        assertFalse(SharedSettings.pullOnce(context))
        OtherInkAppProvider.served["io.github.andreygladkov.inkclock.sharedsettings"] = sentBy(-1_000) { putFloat(InkStyle.PREF_TEXT_SIZE_SP, 20f) }
        assertTrue(SharedSettings.pullOnce(context))
        assertEquals(20f, InkStyle.of(context).textSizeSp)
    }

    @Test fun withNoOtherInkAppThereIsNothingToTakeAndNoSecondLook() {
        installProvider("com.example.stranger")
        assertFalse(SharedSettings.pullOnce(context))
        assertEquals(0, OtherInkAppProvider.calls)
    }

    @Test fun aTakenChangeRedrawsThisAppsWidgets() {
        val widget = ComponentName(context, "io.github.andreygladkov.ink.Widget")
        shadowOf(context.packageManager).addResolveInfoForIntent(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(context.packageName),
            ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = widget.packageName; name = widget.className } })
        shadowOf(context.getSystemService(AppWidgetManager::class.java)).bindAppWidgetId(7, widget)

        SharedSettings.adopt(context) { sentBy(-1_000) { putBoolean(InkStyle.PREF_INVERTED, true) } }

        val update = shadowOf(context).broadcastIntents.single { it.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE }
        assertEquals(widget, update.component)
        assertContentEquals(intArrayOf(7), update.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS))
    }

    @Before fun noOtherApps() {
        OtherInkAppProvider.calls = 0
        OtherInkAppProvider.served.clear()
    }

    private fun sentBroadcasts() = shadowOf(context).broadcastIntents.filter { it.action == SharedSettings.ACTION }

    /** Settings are stamped by System.currentTimeMillis(), which Robolectric leaves real, unlike the looper's clock. */
    private fun later() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        val before = System.currentTimeMillis()
        while (System.currentTimeMillis() == before) Thread.sleep(1)
    }

    private fun sentBy(changedFromNow: Long, put: Bundle.() -> Unit) = Bundle().apply {
        put()
        keySet().toList().forEach { putLong(STAMP + it, System.currentTimeMillis() + changedFromNow) }
    }

    private fun serve(app: String, settings: Bundle) {
        installProvider("io.github.andreygladkov.$app")
        OtherInkAppProvider.served["io.github.andreygladkov.$app.sharedsettings"] = settings
    }

    private fun installReceiver(packageName: String) = shadowOf(context.packageManager).addResolveInfoForIntent(Intent(SharedSettings.ACTION),
        ResolveInfo().apply { activityInfo = ActivityInfo().apply { this.packageName = packageName; name = "Receiver" } })

    private fun installProvider(packageName: String) {
        val authority = "$packageName.sharedsettings"
        Robolectric.setupContentProvider(OtherInkAppProvider::class.java, authority)
        shadowOf(context.packageManager).addResolveInfoForIntent(Intent(SharedSettings.ACTION),
            ResolveInfo().apply { providerInfo = ProviderInfo().apply { this.packageName = packageName; this.authority = authority; name = "Provider" } })
    }

    private companion object {
        const val STAMP = "shared_settings_changed_at:"
    }
}
