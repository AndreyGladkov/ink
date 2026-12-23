package io.github.andreygladkov.inkphone.call

import android.content.Context
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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
