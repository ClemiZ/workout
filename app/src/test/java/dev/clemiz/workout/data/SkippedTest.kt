package dev.clemiz.workout.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.ZoneOffset

class SkippedTest {
    private val chest = Workout("chest", "Chest", emptyList())
    private val back = Workout("back", "Back", emptyList())
    private val arms = Workout("arms", "Arms", emptyList())
    private val workouts = listOf(chest, back, arms).associateBy { it.id }

    // 3 days: Tue chest, Fri back, Sun arms. 4 days: Tue chest, Wed arms, Fri chest, Sun back.
    private val plan = Plan(
        listOf(
            Schedule("3", mapOf(TUESDAY to "chest", FRIDAY to "back", SUNDAY to "arms")),
            Schedule("4", mapOf(TUESDAY to "chest", WEDNESDAY to "arms", FRIDAY to "chest", SUNDAY to "back")),
        ),
        workouts,
    )

    private fun log(workout: Workout, date: String) = SessionLog(
        LocalDate.parse(date).atTime(18, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), 3_600_000, workout.id, workout.name, emptyList(),
    )

    private fun skipped(
        history: List<SessionLog>, today: String, schedule: Int = 0, past: List<PastSchedule> = emptyList(),
    ) =
        findSkipped(plan, schedule, past, history, LocalDate.parse(today), zone = ZoneOffset.UTC)
            .map { it.workout.id to it.day.toString() }

    @Test fun noHistoryMeansNoSkips() = assertEquals(emptyList<Any>(), skipped(emptyList(), "2026-12-15"))

    @Test fun missedWorkoutIsSkipped() = assertEquals(
        listOf("back" to "2026-12-11"),
        skipped(listOf(log(chest, "2026-12-08"), log(arms, "2026-12-13")), "2026-12-15"),
    )

    @Test fun doingItLaterMakesUpForIt() = assertEquals(
        emptyList<Any>(),
        skipped(listOf(log(chest, "2026-12-08"), log(back, "2026-12-12"), log(arms, "2026-12-13")), "2026-12-15"),
    )

    @Test fun doingItTodayMakesUpForIt() = assertEquals(
        emptyList<Any>(),
        skipped(listOf(log(chest, "2026-12-08"), log(arms, "2026-12-13"), log(back, "2026-12-15")), "2026-12-15"),
    )

    @Test fun daysBeforeTheFirstSessionAreIgnored() = assertEquals(
        emptyList<Any>(),
        skipped(listOf(log(arms, "2026-12-13")), "2026-12-15"),
    )

    @Test fun swappingTwoDaysIsNotASkip() = assertEquals(
        emptyList<Any>(),
        skipped(listOf(log(chest, "2026-12-08"), log(arms, "2026-12-11"), log(back, "2026-12-13")), "2026-12-15"),
    )

    @Test fun doingItEarlyCountsOnlyOnce() = assertEquals(
        // Back done early on Wednesday covers Friday; Sunday's arms is still missing.
        listOf("arms" to "2026-12-13"),
        skipped(listOf(log(chest, "2026-12-08"), log(back, "2026-12-09")), "2026-12-15"),
    )

    @Test fun sameWorkoutTwiceAWeekNeedsTwoSessions() {
        val history = listOf(log(chest, "2026-12-08"), log(arms, "2026-12-09"), log(back, "2026-12-13"))
        assertEquals(listOf("chest" to "2026-12-11"), skipped(history, "2026-12-14", schedule = 1))
        assertEquals(emptyList<Any>(), skipped(history + log(chest, "2026-12-12"), "2026-12-14", schedule = 1))
    }

    @Test fun substitutingLeavesThePlannedOneSkipped() = assertEquals(
        // Did arms on Friday instead of back and nothing on Sunday: back is the one missing.
        listOf("back" to "2026-12-11"),
        skipped(listOf(log(chest, "2026-12-08"), log(arms, "2026-12-11")), "2026-12-15"),
    )

    @Test fun daysAreJudgedByTheScheduleTheyHad() {
        // On the 3-day schedule everything was done; the 4-day one, picked today, also has arms on Wednesday, chest on
        // Friday and back on Sunday.
        val done = listOf(log(chest, "2026-12-08"), log(back, "2026-12-11"), log(arms, "2026-12-13"))
        val past = listOf(PastSchedule(LocalDate.parse("2026-12-15"), plan.schedules[0].days))
        assertEquals(listOf("chest" to "2026-12-11"), skipped(done, "2026-12-15", schedule = 1))
        assertEquals(emptyList<Any>(), skipped(done, "2026-12-15", schedule = 1, past = past))
        // A workout that was planned and missed stays skipped, also if the schedule in use now doesn't have it that day.
        assertEquals(
            listOf("back" to "2026-12-11"),
            skipped(done.filter { it.workoutId != "back" }, "2026-12-15", schedule = 1, past = past),
        )
    }

    @Test fun workoutsNoLongerInThePlanAreNotSkipped() {
        val past = listOf(PastSchedule(LocalDate.parse("2026-12-15"), mapOf(TUESDAY to "chest", FRIDAY to "gone")))
        assertEquals(emptyList<Any>(), skipped(listOf(log(chest, "2026-12-08")), "2026-12-15", past = past))
    }

    @Test fun nextWorkoutSkipsRestDays() =
        assertEquals("back" to "2026-12-18", nextWorkout(plan, 0, LocalDate.parse("2026-12-15"))!!.let { it.workout.id to it.day.toString() })
}
