package io.github.andreygladkov.inkcalendar

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.andreygladkov.ink.shared.StoppedApps
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class WakeTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun theLauncherCanWakeTheAppAfterAForceStop() {
        @Suppress("DEPRECATION")
        val receiver = context.packageManager.queryBroadcastReceivers(Intent(StoppedApps.ACTION_WAKE), 0).single().activityInfo
        assertTrue(receiver.exported)
    }
}
