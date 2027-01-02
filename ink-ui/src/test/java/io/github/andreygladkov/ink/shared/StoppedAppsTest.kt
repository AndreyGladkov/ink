package io.github.andreygladkov.ink.shared

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class StoppedAppsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun wakesOnlyTheInkAppsThatWereStopped() {
        listens("io.github.andreygladkov.inkclock", ApplicationInfo.FLAG_STOPPED)
        listens("io.github.andreygladkov.inkcalendar", 0)
        listens("com.stranger", ApplicationInfo.FLAG_STOPPED)
        StoppedApps.wake(context)
        val sent = shadowOf(context).broadcastIntents.single()
        assertEquals("io.github.andreygladkov.inkclock", sent.`package`)
        assertEquals(StoppedApps.ACTION_WAKE, sent.action)
        assertTrue(sent.flags and Intent.FLAG_INCLUDE_STOPPED_PACKAGES != 0)
    }

    @Suppress("DEPRECATION")
    private fun listens(app: String, state: Int) = shadowOf(context.packageManager).addResolveInfoForIntent(Intent(StoppedApps.ACTION_WAKE), ResolveInfo().apply {
        activityInfo = ActivityInfo().apply {
            packageName = app
            name = "$app.WakeReceiver"
            applicationInfo = ApplicationInfo().apply {
                packageName = app
                flags = state
            }
        }
    })
}
