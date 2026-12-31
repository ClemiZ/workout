package dev.clemiz.workout.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY

class WorkoutEditsTest {
    private fun workout(id: String, name: String) = Workout(id, name, emptyList())

    // 3 days: Tue chest, Fri back. 4 days: Tue chest, Fri chest, Sun back. Legs and custom_1000 are not planned.
    private val plan = Plan(
        listOf(
            Schedule("3 days", mapOf(TUESDAY to "chest", FRIDAY to "back")),
            Schedule("4 days", mapOf(SUNDAY to "back", FRIDAY to "chest", TUESDAY to "chest")),
        ),
        listOf(workout("chest", "Chest + Abs"), workout("back", "Back"), workout("legs", "Legs"), workout("custom_1000", "Core "))
            .associateBy { it.id },
    )

    private fun log(workoutId: String) = SessionLog(0, 3_600_000, workoutId, "Some workout", emptyList())

    // --- Ids

    @Test fun newIdGoesByTheTime() = assertEquals("custom_2000", newWorkoutId(plan, listOf(log("chest")), now = 2000))

    @Test fun newIdIsNotInThePlan() = assertEquals("custom_1001", newWorkoutId(plan, emptyList(), now = 1000))

    @Test fun newIdIsNotOneOfADeletedWorkoutWithHistory() =
        assertEquals("custom_1003", newWorkoutId(plan, listOf(log("custom_1002"), log("custom_1001")), now = 1000))

    // --- Names

    @Test fun newNameIsValid() = assertTrue(isWorkoutNameValid(plan, " Arms "))

    @Test fun blankNameIsInvalid() {
        assertFalse(isWorkoutNameValid(plan, ""))
        assertFalse(isWorkoutNameValid(plan, "  "))
    }

    @Test fun nameOfAnotherWorkoutIsTaken() {
        assertTrue(isWorkoutNameTaken(plan, "Legs"))
        assertTrue(isWorkoutNameTaken(plan, " lEGS  "))
        assertTrue("spaces in the plan are ignored too", isWorkoutNameTaken(plan, "core"))
        assertFalse(isWorkoutNameValid(plan, "legs"))
    }

    @Test fun renamingMayKeepTheOwnName() {
        assertTrue(isWorkoutNameValid(plan, "LEGS", exceptId = "legs"))
        assertFalse(isWorkoutNameValid(plan, "Back", exceptId = "legs"))
    }

    // --- Deleting

    @Test fun usesListEverySchedulesDaysInWeekOrder() = assertEquals(
        listOf(ScheduleUse("3 days", listOf(TUESDAY)), ScheduleUse("4 days", listOf(TUESDAY, FRIDAY))),
        usesOfWorkout(plan, "chest"),
    )

    @Test fun unplannedWorkoutCanBeDeleted() {
        assertEquals(emptyList<ScheduleUse>(), usesOfWorkout(plan, "legs"))
        assertTrue(canDeleteWorkout(plan, "legs"))
    }

    @Test fun plannedWorkoutCannotBeDeleted() = assertFalse(canDeleteWorkout(plan, "chest"))

    @Test fun workoutPlannedOnlyInTheOtherScheduleCannotBeDeleted() {
        val other = plan.copy(schedules = listOf(Schedule("3 days", emptyMap()), Schedule("4 days", mapOf(WEDNESDAY to "legs"))))
        assertFalse(canDeleteWorkout(other, "legs"))
    }

    @Test fun lastWorkoutCannotBeDeleted() {
        val single = Plan(listOf(Schedule("Default", emptyMap())), mapOf("legs" to workout("legs", "Legs")))
        assertFalse(canDeleteWorkout(single, "legs"))
    }
}
