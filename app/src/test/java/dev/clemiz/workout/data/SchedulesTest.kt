package dev.clemiz.workout.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate
import java.time.ZoneOffset

class SchedulesTest {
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
            decodePastSchedules(
                "2026-12-07:0,2026-12-08:9,2026-12-09:-1,2026-12-10,x,2026-12-14:MONDAY=chest;FUNDAY=x;TUESDAY=%zz",
                schedules,
            ),
        )
    }

    // --- Changing schedules: 1-13 December with every workout of the "3" schedule (Tue, Fri, Sun) done, then a change on
    // Monday the 14th.

    private val chest = Workout("chest", "Chest", emptyList())
    private val back = Workout("back", "Back", emptyList())
    private val arms = Workout("arms", "Arms", emptyList())
    private val everyDay = Schedule("Every day", DayOfWeek.entries.associateWith { "chest" })
    private val plan = Plan(listOf(Schedule("3", three), Schedule("1", one)), listOf(chest, back, arms).associateBy { it.id })
    private val today = dec(14)

    private fun log(day: Int, workout: Workout) = SessionLog(
        dec(day).atTime(18, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), 3_600_000, workout.id, workout.name, emptyList(),
    )

    private val history =
        listOf(log(1, chest), log(4, back), log(6, arms), log(8, chest), log(11, back), log(13, arms)).reversed()

    private fun streak(s: ScheduleState, on: LocalDate = today) = findStreak(s.plan, s.index, s.past, history, on, ZoneOffset.UTC)

    private fun skipped(s: ScheduleState) =
        findSkipped(s.plan, s.index, s.past, history, today, zone = ZoneOffset.UTC).map { it.workout.id to it.day }

    /** The full streak and no skips, although both are lost when the past is judged by the schedule in use now. */
    private fun checkPastKept(s: ScheduleState) {
        assertEquals(6, streak(s).count)
        assertEquals(emptyList<Any>(), skipped(s))
        val forgotten = s.copy(past = emptyList())
        assertEquals(2, streak(forgotten).count) // started over on the 11th
        assertEquals(true, skipped(forgotten).isNotEmpty())
    }

    @Test fun editingTheScheduleInUseKeepsThePast() {
        val edited = ScheduleState(plan, 0, emptyList()).save(0, everyDay, today)
        assertEquals(listOf(everyDay, plan.schedules[1]), edited.plan.schedules)
        checkPastKept(edited)
        // The new days count from today on: today's workout is open, and frozen tomorrow without it.
        assertEquals(false, streak(edited).renewed)
        assertEquals(dec(15), streak(edited, dec(15)).saveOn)
    }

    @Test fun editingAgainOnTheSameDayKeepsThePast() {
        val once = ScheduleState(plan, 0, emptyList()).save(0, Schedule("3", one), today)
        checkPastKept(once.save(0, everyDay, today))
    }

    @Test fun aNewScheduleIsAddedButNotUsedYet() {
        val added = ScheduleState(plan, 1, emptyList()).save(null, everyDay, today)
        assertEquals(ScheduleState(plan.copy(schedules = plan.schedules + everyDay), 1, emptyList()), added)
        checkPastKept(ScheduleState(plan, 0, emptyList()).save(null, everyDay, today).select(2, today))
    }

    @Test fun renamingChangesNothingElse() {
        val renamed = ScheduleState(plan, 0, emptyList()).save(0, Schedule("Tue Fri Sun", three), today)
        assertEquals("Tue Fri Sun", renamed.plan.schedules[0].name)
        assertEquals(emptyList<PastSchedule>(), renamed.past)
    }

    @Test fun deletingTheScheduleInUseKeepsThePast() {
        val state = ScheduleState(plan.copy(schedules = plan.schedules + everyDay), 0, emptyList())
        val deleted = state.delete(0, today)
        assertEquals("1", deleted.plan.schedules[deleted.index].name)
        checkPastKept(deleted.delete(0, today))
    }

    @Test fun deletingAnotherOneKeepsTheSameInUse() {
        val state = ScheduleState(plan.copy(schedules = plan.schedules + everyDay), 1, emptyList())
        for (other in listOf(0, 2)) {
            val deleted = state.delete(other, today)
            assertEquals("1", deleted.plan.schedules[deleted.index].name)
            assertEquals(emptyList<PastSchedule>(), deleted.past)
        }
    }

    @Test fun deletingAScheduleUsedInThePastKeepsThePast() {
        // Used "3" (by index, as older versions saved it) until today, then switched to every day and deleted "3".
        val schedules = listOf(everyDay, plan.schedules[0])
        val past = decodePastSchedules("2026-12-14:1", schedules)
        val deleted = ScheduleState(plan.copy(schedules = schedules), 0, past).delete(1, today)
        assertEquals(listOf(everyDay), deleted.plan.schedules)
        checkPastKept(deleted)
    }

    @Test fun theOnlyScheduleIsNotDeleted() {
        val state = ScheduleState(plan.copy(schedules = listOf(everyDay)), 0, emptyList())
        assertEquals(state, state.delete(0, today))
    }

    @Test fun resettingThePlanKeepsThePast() {
        val bundled = plan.copy(schedules = listOf(everyDay))
        checkPastKept(ScheduleState(plan, 0, emptyList()).reset(bundled, today))
    }

    @Test fun resettingGoesToTheScheduleWithTheSameNameOrAValidOne() {
        val bundled = plan.copy(schedules = plan.schedules + everyDay)
        assertEquals(1, ScheduleState(plan.copy(schedules = listOf(Schedule("1", three))), 0, emptyList()).reset(bundled, today).index)
        assertEquals(1, ScheduleState(bundled, 2, emptyList()).reset(plan, today).index)
    }
}
