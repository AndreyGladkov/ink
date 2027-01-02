package io.github.andreygladkov.inkclock.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.A9_QUALIFIERS
import io.github.andreygladkov.ink.SMALL_QUALIFIERS
import io.github.andreygladkov.ink.assertPureBlackAndWhite
import io.github.andreygladkov.ink.contentRoot
import io.github.andreygladkov.ink.find
import io.github.andreygladkov.ink.render
import io.github.andreygladkov.ink.shared.StoppedApps
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.inkclock.ClockPrefs
import io.github.andreygladkov.inkclock.MainActivity
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager
import java.time.DayOfWeek
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Implements(NotificationManager::class)
class FullScreenAllowed : ShadowNotificationManager() {
    @Implementation fun canUseFullScreenIntent() = true
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = A9_QUALIFIERS, shadows = [FullScreenAllowed::class])
class ErasedAlarmsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = context.getSystemService(AlarmManager::class.java)

    @Before fun setAnAlarm() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AlarmActions.save(context, Alarm(1, 6, 30, days = DayOfWeek.entries.toSet()))
    }

    @Test fun theSignalOfTheLauncherSetsTheAlarmAgainAndTheClockTellsWhy() {
        forceStop()
        wake()
        assertNotNull(manager.nextAlarmClock)
        val activity = open()
        assertTrue(warning(activity).isNotEmpty())
        assertPureBlackAndWhite(render(contentRoot(activity)))
        contentRoot(activity).find<InkButton>().single { it.isShown && it.text.toString() == "Понятно" }.performClick()
        assertTrue(warning(activity).isEmpty())
        assertTrue(warning(open()).isEmpty())
    }

    @Test fun openingAfterAForceStopTellsOfItToo() {
        forceStop()
        val activity = open()
        assertTrue(ClockPrefs.wereAlarmsErased(context))
        assertTrue(warning(activity).isNotEmpty(), "${contentRoot(activity).find<InkTextView>().filter { it.isShown }.map { it.text }}")
    }

    @Test @Config(qualifiers = SMALL_QUALIFIERS) fun theWarningLeavesRoomForTheAlarmsOnASmallScreen() {
        forceStop()
        val activity = open()
        render(contentRoot(activity))
        val text = warning(activity).single()
        assertTrue(text.height >= text.layout.height, "${text.height} < ${text.layout.height}")
        assertTrue(text.height < contentRoot(activity).height / 2)
    }

    @Test fun anAlarmStillSetIsNoReasonToWarn() {
        wake()
        assertFalse(ClockPrefs.wereAlarmsErased(context))
    }

    @Test fun anAlarmThatPassedWithoutRingingIsWarnedOf() {
        ClockPrefs.saveSetAlarm(context, ClockPrefs.setAlarm(context)!!.copy(at = System.currentTimeMillis() - 5 * 60_000))
        assertTrue(warning(open()).isNotEmpty())
    }

    @Test fun anAlarmDueThisVeryMomentIsNotWarnedOf() {
        ClockPrefs.saveSetAlarm(context, ClockPrefs.setAlarm(context)!!.copy(at = System.currentTimeMillis() - 1_000))
        wake()
        assertFalse(ClockPrefs.wereAlarmsErased(context))
    }

    @Test fun aClockMovedForwardIsNoReasonToWarn() {
        ClockPrefs.saveSetAlarm(context, ClockPrefs.setAlarm(context)!!.copy(at = System.currentTimeMillis() - 5 * 60_000))
        AlarmScheduler.RescheduleReceiver().onReceive(context, Intent(Intent.ACTION_TIME_CHANGED))
        assertFalse(ClockPrefs.wereAlarmsErased(context))
    }

    @Test fun aRebootIsNoReasonToWarn() {
        forceStop()
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        wake()
        assertNotNull(manager.nextAlarmClock)
        assertFalse(ClockPrefs.wereAlarmsErased(context))
    }

    @Test fun aStopWithNoAlarmOnIsNoReasonToWarn() {
        AlarmActions.delete(context, 1)
        forceStop()
        wake()
        assertFalse(ClockPrefs.wereAlarmsErased(context))
    }

    @Test fun anotherActionSetsNothing() {
        forceStop()
        WakeReceiver().onReceive(context, Intent("other.ACTION"))
        assertNull(manager.nextAlarmClock)
    }

    private fun forceStop() {
        manager.cancel(PendingIntent.getBroadcast(context, 0, Intent(context, AlarmScheduler.FireReceiver::class.java), PendingIntent.FLAG_IMMUTABLE))
        assertNull(manager.nextAlarmClock)
    }

    private fun wake() = WakeReceiver().onReceive(context, Intent(StoppedApps.ACTION_WAKE))

    private fun open() = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun warning(activity: MainActivity) = contentRoot(activity).find<InkTextView>().filter { it.isShown && it.text.startsWith("Телефон остановил Ink Clock") }
}
