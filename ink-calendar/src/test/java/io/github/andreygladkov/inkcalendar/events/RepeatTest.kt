package io.github.andreygladkov.inkcalendar.events

import io.github.andreygladkov.inkcalendar.Fixtures.TODAY
import kotlin.test.Test
import kotlin.test.assertEquals

class RepeatTest {
    @Test fun theRulesCalendarAppsWriteForTheOfferedRepeatsAreRecognised() {
        assertEquals(
            listOf(Repeat.DAY, Repeat.WEEKDAY, Repeat.WEEK, Repeat.WEEK, Repeat.WEEK, Repeat.MONTH, Repeat.YEAR),
            listOf("FREQ=DAILY", "FREQ=WEEKLY;BYDAY=FR,MO,TU,WE,TH", "FREQ=WEEKLY", "FREQ=WEEKLY;WKST=SU;BYDAY=TH", "freq=weekly;interval=1;byday=th",
                "FREQ=MONTHLY", "FREQ=YEARLY").map(Repeat::of),
        )
    }

    @Test fun anyOtherRuleIsNotOneOfTheOfferedRepeats() {
        assertEquals(List(6) { null },
            listOf(null, "", "FREQ=WEEKLY;INTERVAL=2", "FREQ=WEEKLY;BYDAY=MO,WE", "FREQ=DAILY;COUNT=5", "FREQ=MONTHLY;BYDAY=3TH").map(Repeat::of))
    }

    @Test fun aWeekIsWrittenWithTheDayTheSeriesStartsOnAndOtherRulesAsTheyAre() {
        assertEquals("FREQ=WEEKLY;BYDAY=TH", Repeat.written("FREQ=WEEKLY;BYDAY=MO", TODAY))
        assertEquals("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", Repeat.written(Repeat.WEEKDAY.rule, TODAY))
        assertEquals("FREQ=DAILY;COUNT=5", Repeat.written("FREQ=DAILY;COUNT=5", TODAY))
    }
}
