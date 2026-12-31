package dev.clemiz.workout.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.ZoneOffset

class StreakTest {
    private val chest = Workout("chest", "Chest", emptyList())
    private val back = Workout("back", "Back", emptyList())
    private val arms = Workout("arms", "Arms", emptyList())

    // Index 0: Tue, Fri, Sun. Index 1: Tue, Wed, Fri, Sun.
    private val plan = Plan(
        listOf(
            Schedule("3", mapOf(TUESDAY to "chest", FRIDAY to "back", SUNDAY to "arms")),
            Schedule("4", mapOf(TUESDAY to "chest", WEDNESDAY to "arms", FRIDAY to "chest", SUNDAY to "back")),
        ),
        listOf(chest, back, arms).associateBy { it.id },
    )

    private fun log(date: LocalDate, workout: Workout = chest) = SessionLog(
        date.atTime(18, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), 3_600_000, workout.id, workout.name, emptyList(),
    )

    /** December 2026: the 1st, 8th, 15th, 22nd and 29th are Tuesdays. */
    private fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)

    private fun streak(
        today: LocalDate, vararg days: Int, schedule: Int = 0, past: List<PastSchedule> = emptyList(),
    ) = findStreak(plan, schedule, past, days.map { log(dec(it)) }, today, ZoneOffset.UTC)

    private fun check(s: Streak, count: Int, renewed: Boolean, saveOn: LocalDate? = null) =
        assertEquals(Triple(count, renewed, saveOn), Triple(s.count, s.renewed, s.saveOn))

    @Test fun noWorkoutsMeansNoStreak() = check(streak(dec(8)), 0, renewed = false)

    @Test fun firstWorkoutStartsAStreak() = check(streak(dec(8), 8), 1, renewed = true)

    @Test fun firstWorkoutOnARestDayStartsAStreakToo() = check(streak(dec(10), 10), 1, renewed = true)

    @Test fun eachPlannedWorkoutCounts() = check(streak(dec(13), 8, 11, 13), 3, renewed = true)

    @Test fun plannedDayIsNotRenewedUntilTheWorkoutIsDone() {
        check(streak(dec(11), 8), 1, renewed = false)
        check(streak(dec(11), 8, 11), 2, renewed = true)
    }

    @Test fun restDayStaysRenewed() = check(streak(dec(9), 8), 1, renewed = true)

    @Test fun extraWorkoutOnARestDayCounts() {
        check(streak(dec(10), 8, 10), 2, renewed = true)
        check(streak(dec(11), 8, 9, 10, 11), 4, renewed = true)
    }

    @Test fun extraWorkoutDoesNotStandInForThePlannedOne() =
        check(streak(dec(12), 8, 10), 2, renewed = false, saveOn = dec(12))

    @Test fun twoWorkoutsOnOneDayCountOnce() = check(streak(dec(8), 8, 8), 1, renewed = true)

    @Test fun aDifferentWorkoutOnAPlannedDayCounts() {
        val history = listOf(log(dec(8), chest), log(dec(11), arms)) // Friday is back
        check(findStreak(plan, 0, emptyList(), history, dec(11), ZoneOffset.UTC), 2, renewed = true)
    }

    @Test fun missingOneFreezes() = check(streak(dec(12), 8), 1, renewed = false, saveOn = dec(12))

    @Test fun workoutTheNextDaySavesAndCounts() {
        check(streak(dec(12), 8, 12), 2, renewed = true)
        check(streak(dec(13), 8, 12, 13), 3, renewed = true)
    }

    @Test fun nextPlannedWorkoutOnTimeSaves() {
        check(streak(dec(13), 8), 1, renewed = false, saveOn = dec(13))
        check(streak(dec(13), 8, 13), 2, renewed = true)
    }

    @Test fun missingTheNextPlannedOneTooResets() = check(streak(dec(14), 8), 0, renewed = false)

    @Test fun workoutAfterAResetStartsOver() {
        val s = streak(dec(14), 8, 14)
        check(s, 1, renewed = true)
        assertEquals(dec(14), s.startDay)
    }

    @Test fun workoutTwoDaysAfterAMissCountsButDoesNotSaveIt() {
        // Tuesday missed; Thursday is a rest day, so only Friday can save it now.
        check(streak(dec(10), 6, 10), 2, renewed = false, saveOn = dec(11))
        check(streak(dec(11), 6, 10, 11), 3, renewed = true)
        check(streak(dec(12), 6, 10), 0, renewed = false)
    }

    @Test fun plannedDayRightAfterAMissIsTheLastChance() {
        // 4 days: Tuesday missed, Wednesday is both the day after and the next planned day.
        check(streak(dec(9), 6, schedule = 1), 1, renewed = false, saveOn = dec(9))
        check(streak(dec(9), 6, 9, schedule = 1), 2, renewed = true)
        check(streak(dec(10), 6, schedule = 1), 0, renewed = false)
    }

    @Test fun aSavedStreakCanFreezeAgain() = check(streak(dec(16), 8, 13), 2, renewed = false, saveOn = dec(16))

    @Test fun switchingSchedulesKeepsThePastAsItWas() {
        // Friday the 4th was missed and saved on Sunday. On the 4-day schedule, Wednesday the 2nd would have been
        // missed as well and the streak lost; it was only picked on the 14th.
        val days = intArrayOf(1, 6, 8, 11, 13)
        val past = listOf(PastSchedule(until = dec(14), plan.schedules[0].days))
        check(streak(dec(14), *days, schedule = 1), 4, renewed = true)
        check(streak(dec(14), *days, schedule = 1, past = past), 5, renewed = true)
        // From then on Wednesday is planned.
        check(streak(dec(16), *days, 15, schedule = 1, past = past), 6, renewed = false)
        // 4 days until the 7th (the 2nd and 4th are missed: starts over on the 6th), 3 days until the 14th (only the
        // 8th is missed, not the 9th), then 4 days.
        val twice = listOf(PastSchedule(dec(7), plan.schedules[1].days), PastSchedule(dec(14), plan.schedules[0].days))
        check(streak(dec(14), 1, 6, 11, 13, schedule = 1, past = twice), 3, renewed = true)
    }

    @Test fun aPastDayStaysPlannedWhenItsWorkoutIsDeleted() {
        // Friday the 4th was missed and saved on Tuesday the 8th, a planned day then. As a rest day it wouldn't save
        // the streak, and missing Friday the 11th would have ended it.
        val past = listOf(PastSchedule(dec(14), mapOf(TUESDAY to "deleted", FRIDAY to "back")))
        check(streak(dec(14), 1, 8, past = past), 2, renewed = false, saveOn = dec(15))
    }

    /** A streak from [start] with every planned workout done up to and including [last]. */
    private fun unbroken(start: LocalDate, last: LocalDate, today: LocalDate): Streak {
        val days = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }
            .filter { plan.workoutFor(it.dayOfWeek, 0) != null }
        return findStreak(plan, 0, emptyList(), days.map { log(it) }.toList(), today, ZoneOffset.UTC)
    }

    @Test fun sevenDaysMilestone() {
        val start = dec(1)
        assertNull(unbroken(start, dec(6), dec(7)).milestone(dec(7)))
        assertEquals("7 days", unbroken(start, dec(6), dec(8)).milestone(dec(8))) // before the workout
        assertEquals("7 days", unbroken(start, dec(8), dec(8)).milestone(dec(8))) // and after it
        assertNull(unbroken(start, dec(8), dec(9)).milestone(dec(9)))
    }

    @Test fun milestoneOnARestDayShowsUntilTheNextWorkoutDayIsOver() {
        val start = LocalDate.of(2026, 9, 1) // 1 month: Thursday 1 October
        fun on(last: LocalDate, today: LocalDate) = unbroken(start, last, today).milestone(today)
        val tue = LocalDate.of(2026, 9, 29)
        val fri = LocalDate.of(2026, 10, 2)
        assertNull(on(tue, tue.plusDays(1)))
        assertEquals("1 month", on(tue, tue.plusDays(2)))
        assertEquals("1 month", on(tue, fri))
        assertEquals("1 month", on(fri, fri))
        assertNull(on(fri, fri.plusDays(1)))
    }

    @Test fun monthAndYearMilestones() {
        val start = LocalDate.of(2026, 1, 30) // a Friday; February has no 30th
        fun on(date: LocalDate) = unbroken(start, date.minusDays(1), date).milestone(date)
        assertEquals("1 month", on(LocalDate.of(2026, 2, 28)))
        assertEquals("2 months", on(LocalDate.of(2026, 3, 30)))
        assertEquals("11 months", on(LocalDate.of(2026, 12, 30)))
        assertEquals("1 year", on(LocalDate.of(2027, 1, 30)))
        assertNull(on(LocalDate.of(2027, 2, 28))) // after a year, only whole years
        assertEquals("2 years", on(LocalDate.of(2028, 1, 30)))
    }

    @Test fun noMilestoneWhileFrozen() {
        val frozen = unbroken(dec(1), dec(6), dec(9)) // the 8th, day 7, was missed
        assertEquals(dec(9), frozen.saveOn)
        assertNull(frozen.milestone(dec(9)))
        // Saved on the 9th: the milestone is still news.
        assertEquals("7 days", streak(dec(9), 1, 4, 6, 9).milestone(dec(9)))
        // Also when an extra workout on the 10th came before the one that saved it.
        assertEquals("7 days", streak(dec(11), 1, 4, 6, 10, 11).milestone(dec(11)))
    }
}
