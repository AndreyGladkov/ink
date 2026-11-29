package io.github.andreygladkov.inknotes.browse

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ru")
class ModifiedLabelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val zone = ZoneId.of("Asia/Almaty")
    private val now = ZonedDateTime.of(2026, 11, 28, 15, 0, 0, 0, zone)

    private fun label(year: Int, month: Int, day: Int, hour: Int = 9, minute: Int = 5) =
        ModifiedLabel.of(context, ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli(), now)

    @Test fun todayShowsTheTime() = assertEquals("09:05", label(2026, 11, 28))

    @Test fun yesterdayIsNamed() = assertEquals("вчера", label(2026, 11, 27, hour = 23))

    @Test fun thisYearShowsDayAndMonth() = assertEquals("3 мар.", label(2026, 3, 3))

    @Test fun earlierYearsShowTheYear() {
        val label = label(2025, 3, 3)
        assertTrue(label.startsWith("3 мар. 2025"), label)
    }
}
