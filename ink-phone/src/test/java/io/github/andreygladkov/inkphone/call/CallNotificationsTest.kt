package io.github.andreygladkov.inkphone.call

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.os.PowerManager
import android.provider.CallLog
import android.telecom.TelecomManager
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.idleUntil
import io.github.andreygladkov.inkphone.calllog.FakeCallLogProvider
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowRoleManager
import org.robolectric.shadows.ShadowTelecomManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class CallNotificationsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun answerOpensCallScreenDirectly() {
        val pending = shadowOf(CallNotifications.answerIntent(context, "call7"))
        assertTrue(pending.isActivityIntent)
        assertEquals(CallActivity::class.java.name, pending.savedIntent.component?.className)
        assertEquals("call7", pending.savedIntent.getStringExtra("answer"))
    }

    @Test fun theIncomingCallIsNotAnnouncedOverTheCallScreen() {
        val call = CallSnapshot("call1", "+79005550102", null, CallPhase.RINGING, null)
        val away = CallNotifications.notification(context, CallScreenModel.Incoming(call))!!
        assertEquals("incoming", away.channelId)
        assertNotNull(away.fullScreenIntent)
        CallNotifications.onCallScreenShown(context)
        val onScreen = CallNotifications.notification(context, CallScreenModel.Incoming(call))!!
        CallNotifications.onCallScreenHidden(context)
        assertEquals("ongoing", onScreen.channelId)
        assertNull(onScreen.fullScreenIntent)
        assertEquals(away.actions.size, onScreen.actions.size)
    }

    @Config(shadows = [MissedCallsTelecom::class])
    @Test fun dismissingTheMissedCallsMakesTelecomForgetThem() {
        Shadow.extract<ShadowRoleManager>(context.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_DIALER)
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)
        Robolectric.setupContentProvider(FakeCallLogProvider::class.java, CallLog.AUTHORITY)
        FakeCallLogProvider.reset()
        FakeCallLogProvider.add("+77011112233", CallLog.Calls.MISSED_TYPE, 1, unread = true)
        CallNotifications.createChannels(context)
        CallNotifications.showMissed(context, count = 1, number = null, callBack = null)
        val missed = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        val telecom = Shadow.extract<MissedCallsTelecom>(context.getSystemService(TelecomManager::class.java))
        assertEquals(0, telecom.forgotten)
        missed.deleteIntent.send()
        idleUntil { telecom.forgotten == 1 }
        assertEquals(0, FakeCallLogProvider.calls.single()[CallLog.Calls.NEW])
    }

    private fun openCallScreen() = Robolectric.buildActivity(CallActivity::class.java, CallActivity.intent(context)).setup()

    @Test fun aClosingCallScreenLeavesTheNewOneShown() {
        val old = openCallScreen()
        val new = openCallScreen()
        old.pause().stop().destroy()
        assertTrue(CallNotifications.isCallScreenShown)
        new.pause().stop().destroy()
        assertFalse(CallNotifications.isCallScreenShown)
    }

    @Test fun aCallAddedWithTheScreenOffIsAnnouncedThoughTheOldCallScreenIsStillOpen() {
        val power = shadowOf(context.getSystemService(PowerManager::class.java))
        val screen = openCallScreen()
        power.turnScreenOn(false)
        screen.pause().stop()
        assertTrue(CallNotifications.isCallScreenShown)
        CallNotifications.onCallAdded()
        assertFalse(CallNotifications.isCallScreenShown)
        power.turnScreenOn(true)
        screen.restart().resume()
        CallNotifications.onCallAdded()
        assertTrue(CallNotifications.isCallScreenShown)
        screen.pause().stop().destroy()
    }
}

@Implements(TelecomManager::class)
class MissedCallsTelecom : ShadowTelecomManager() {
    @Volatile var forgotten = 0
        private set

    @Implementation
    override fun cancelMissedCallsNotification() {
        forgotten++
    }
}
