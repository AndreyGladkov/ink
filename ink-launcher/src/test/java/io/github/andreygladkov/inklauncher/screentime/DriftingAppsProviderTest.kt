package io.github.andreygladkov.inklauncher.screentime

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Clock
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class DriftingAppsProviderTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val keeper = ScreenTimeKeeper(context) { Clock.systemUTC() }
    private val uri = DriftingAppsProvider.uri(context)

    init {
        Robolectric.setupContentProvider(DriftingAppsProvider::class.java, uri.authority)
    }

    @Test fun listsOnlyTheAppsMarkedAsDrifting() {
        keeper.setCategory("com.video", AppCategory.DRIFTING)
        keeper.setCategory("com.feed", AppCategory.DRIFTING)
        keeper.setCategory("com.maps", AppCategory.UNCOUNTED)

        assertEquals(listOf("com.feed", "com.video"), driftingApps())
    }

    @Test fun anAppMovedOutOfDriftingLeavesTheList() {
        keeper.setCategory("com.video", AppCategory.DRIFTING)
        keeper.setCategory("com.video", AppCategory.ON_PURPOSE)

        assertEquals(emptyList(), driftingApps())
    }

    @Test fun changingACategoryTellsTheReaders() {
        val changes = mutableListOf<Uri?>()
        context.contentResolver.registerContentObserver(uri, false, object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                changes += uri
            }
        })

        keeper.setCategory("com.video", AppCategory.DRIFTING)
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(listOf<Uri?>(uri), changes)
    }

    private fun driftingApps(): List<String> = context.contentResolver.query(uri, null, null, null, null)!!.use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
    }
}
