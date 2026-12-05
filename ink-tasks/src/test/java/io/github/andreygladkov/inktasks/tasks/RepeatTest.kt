package io.github.andreygladkov.inktasks.tasks

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RepeatTest {
    private fun next(rule: String, from: String): LocalDate? = Repeat.parse(rule)!!.after(LocalDate.parse(from))

    @Test fun daysAndYearsMoveByTheirCount() {
        assertEquals(LocalDate.parse("2026-12-06"), next("every day", "2026-12-05"))
        assertEquals(LocalDate.parse("2026-12-08"), next("every 3 days", "2026-12-05"))
        assertEquals(LocalDate.parse("2027-12-05"), next("every year", "2026-12-05"))
        assertEquals(LocalDate.parse("2028-02-28"), next("every 2 years", "2026-02-28"))
    }

    @Test fun weeksKeepTheWeekdayOrGoToTheNamedDays() {
        assertEquals(LocalDate.parse("2026-12-12"), next("every week", "2026-12-05"))
        assertEquals(LocalDate.parse("2026-12-19"), next("every 2 weeks", "2026-12-05"))
        assertEquals(LocalDate.parse("2026-12-06"), next("every week on Sunday", "2026-12-05"))
        assertEquals(LocalDate.parse("2026-12-11"), next("every week on Tuesday, Friday", "2026-12-08"))
        assertEquals(LocalDate.parse("2026-12-15"), next("every week on Tuesday, Friday", "2026-12-11"))
        assertEquals(LocalDate.parse("2026-12-13"), next("every Sunday", "2026-12-06"))
        assertEquals(LocalDate.parse("2026-12-25"), next("every 3 weeks on Friday", "2026-12-04"))
        assertEquals(LocalDate.parse("2026-12-10"), next("every 2 weeks on Monday and Thursday", "2026-12-07"))
    }

    @Test fun weekdaysSkipTheWeekend() {
        assertEquals(LocalDate.parse("2026-12-07"), next("every weekday", "2026-12-04"))
        assertEquals(LocalDate.parse("2026-12-07"), next("every weekday", "2026-12-05"))
        assertEquals(LocalDate.parse("2026-12-08"), next("every weekday", "2026-12-07"))
    }

    @Test fun monthsWithoutADayMoveBackToTheLastValidOne() {
        assertEquals(LocalDate.parse("2027-01-05"), next("every month", "2026-12-05"))
        assertEquals(LocalDate.parse("2021-11-30"), next("every month", "2021-10-31"))
        assertEquals(LocalDate.parse("2022-04-30"), next("every 3 months", "2022-01-31"))
    }

    @Test fun monthsOnADaySkipMonthsWithoutIt() {
        assertEquals(LocalDate.parse("2026-12-15"), next("every month on the 15th", "2026-12-05"))
        assertEquals(LocalDate.parse("2027-01-01"), next("every month on the 1st", "2026-12-05"))
        assertEquals(LocalDate.parse("2022-03-31"), next("every month on the 31st", "2022-01-31"))
        assertEquals(LocalDate.parse("2022-02-28"), next("every month on the last", "2022-01-31"))
        assertEquals(LocalDate.parse("2027-02-02"), next("every 2 months on the 2nd", "2026-12-02"))
    }

    @Test fun aMonthDayThatTheStepNeverReachesHasNoNextDate() {
        assertNull(Repeat.parse("every 12 months on the 31st")!!.after(LocalDate.parse("2026-04-30")))
        assertNull(Repeat.parse("every 12 months on the 30th")!!.after(LocalDate.parse("2026-02-28")))
        assertEquals(LocalDate.parse("2028-02-29"), next("every 12 months on the 29th", "2026-02-28"))
    }

    @Test fun whenDoneIsReadAndTheRuleIsCaseInsensitive() {
        assertTrue(Repeat.parse("every 10 days when done")!!.isWhenDone)
        assertTrue(!Repeat.parse("Every Week")!!.isWhenDone)
        assertEquals(LocalDate.parse("2026-12-12"), next("Every Week", "2026-12-05"))
    }

    @Test fun rulesItCannotFollowAreNotRead() {
        listOf(
            "every month on the last Friday",
            "every January on the 15th",
            "every 0 days",
            "every weekday on Monday",
            "every day on the 1st",
            "every week on Someday",
            "daily",
            "",
        ).forEach { assertNull(Repeat.parse(it), it) }
    }
}
