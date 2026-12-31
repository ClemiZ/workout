package dev.clemiz.workout.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate

class PastScheduleTest {
    private val three = mapOf(TUESDAY to "chest", FRIDAY to "back", SUNDAY to "arms")
    private val one = mapOf(MONDAY to "chest")
    private val schedules = listOf(Schedule("3", three), Schedule("1", one))

    private fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)

    @Test fun eachDayUsesTheScheduleItHad() {
        val past = listOf(PastSchedule(dec(7), one), PastSchedule(dec(14), three))
        val current = mapOf(MONDAY to "back")
        assertEquals("chest", past.plannedOn(dec(1).minusDays(1), current)) // Monday 30 November
        assertEquals(null, past.plannedOn(dec(1), current)) // Tuesday
        assertEquals(null, past.plannedOn(dec(7), current)) // the day of the change has the new days
        assertEquals("chest", past.plannedOn(dec(8), current))
        assertEquals("back", past.plannedOn(dec(14), current))
        assertEquals(null, past.plannedOn(dec(15), current))
    }

    @Test fun aChangeKeepsTheDaysFromBefore() =
        assertEquals(listOf(PastSchedule(dec(14), three)), emptyList<PastSchedule>().afterChange(three, one, dec(14)))

    @Test fun severalChangesOnOneDayKeepOnlyTheFirst() {
        val once = emptyList<PastSchedule>().afterChange(three, one, dec(14))
        assertEquals(once, once.afterChange(one, emptyMap(), dec(14)))
        assertEquals(once + PastSchedule(dec(15), one), once.afterChange(one, emptyMap(), dec(15)))
    }

    @Test fun sameDaysAreNoChange() =
        assertEquals(emptyList<PastSchedule>(), emptyList<PastSchedule>().afterChange(three, three.toMap(), dec(14)))

    @Test fun savedValueLoadsAgain() {
        val past = listOf(
            PastSchedule(dec(7), three),
            PastSchedule(dec(9), emptyMap()),
            PastSchedule(dec(14), mapOf(MONDAY to "a:b;c=d, é%", TUESDAY to "7")),
        )
        // No schedules: nothing may be looked up by index.
        assertEquals(past, decodePastSchedules(past.encode(), emptyList()))
        assertEquals(emptyList<PastSchedule>(), decodePastSchedules(emptyList<PastSchedule>().encode(), schedules))
    }

    @Test fun oldValueWithIndexesLoads() = assertEquals(
        listOf(PastSchedule(dec(7), one), PastSchedule(dec(14), three)),
        decodePastSchedules("2026-12-07:1,2026-12-14:0", schedules),
    )

    @Test fun badValuesDoNotCrash() {
        assertEquals(emptyList<PastSchedule>(), decodePastSchedules("", schedules))
        assertEquals(emptyList<PastSchedule>(), decodePastSchedules("nonsense,:,2026-13-40:0,:1", schedules))
        // The good entries around a bad one are kept, and so are the good days in an entry.
        assertEquals(
            listOf(
                PastSchedule(dec(7), three),
                PastSchedule(dec(8), emptyMap()),
                PastSchedule(dec(9), emptyMap()),
                PastSchedule(dec(10), emptyMap()),
                PastSchedule(dec(14), one),
            ),
            decodePastSchedules("2026-12-07:0,2026-12-08:9,2026-12-09:-1,2026-12-10,x,2026-12-14:MONDAY=chest;FUNDAY=x;TUESDAY=%zz", schedules),
        )
    }
}
