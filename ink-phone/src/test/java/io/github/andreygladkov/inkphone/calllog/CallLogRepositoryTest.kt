package io.github.andreygladkov.inkphone.calllog

import android.content.Context
import android.provider.CallLog
import android.provider.CallLog.Calls
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
class CallLogRepositoryTest {
    private val repository = CallLogRepository(ApplicationProvider.getApplicationContext<Context>().contentResolver)

    @Before fun setUp() {
        FakeCallLogProvider.reset()
        Robolectric.setupContentProvider(FakeCallLogProvider::class.java, CallLog.AUTHORITY)
    }

    @Test fun deletesOnlyTheGivenCalls() {
        repeat(4) { FakeCallLogProvider.add("+7701000000$it", Calls.OUTGOING_TYPE, it.toLong()) }
        repository.delete(listOf(1, 3))
        assertEquals(listOf(2L, 4L), FakeCallLogProvider.calls.map { it[Calls._ID] })
    }

    @Test fun aLongListIsDeletedInParts() {
        repeat(1200) { FakeCallLogProvider.add("+7701000000", Calls.OUTGOING_TYPE, it.toLong()) }
        repository.delete((1L..1200L).toList())
        assertEquals(0, FakeCallLogProvider.calls.size)
        assertEquals(3, FakeCallLogProvider.deleteCalls)
    }
}
