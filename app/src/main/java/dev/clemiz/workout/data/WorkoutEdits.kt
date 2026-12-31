package dev.clemiz.workout.data

import java.time.DayOfWeek

/**
 * An id for a workout made in the app at [now] (epoch ms). No workout in [plan] and no session in [history] has it, so
 * a new workout never takes over the history of a deleted one. It goes by the time rather than counting up, so an id
 * isn't used twice even if nothing is left of the first workout. The prefix keeps it apart from the ids written in
 * workout_plan.json.
 */
fun newWorkoutId(plan: Plan, history: List<SessionLog>, now: Long): String {
    val taken = history.mapTo(HashSet(plan.workouts.keys)) { it.workoutId }
    return generateSequence(now) { it + 1 }.map { "custom_$it" }.first { it !in taken }
}

/** True if another workout than [exceptId] has this name, ignoring case and spaces around it. */
fun isWorkoutNameTaken(plan: Plan, name: String, exceptId: String? = null): Boolean =
    plan.workouts.values.any { it.id != exceptId && it.name.trim().equals(name.trim(), ignoreCase = true) }

/** Names must not be blank or taken; see [isWorkoutNameTaken]. */
fun isWorkoutNameValid(plan: Plan, name: String, exceptId: String? = null): Boolean =
    name.isNotBlank() && !isWorkoutNameTaken(plan, name, exceptId)

/** The days on which [schedule] (its name) has a workout. */
data class ScheduleUse(val schedule: String, val days: List<DayOfWeek>)

/** Where the weekly plan uses the workout; schedules that don't use it are left out. */
fun usesOfWorkout(plan: Plan, workoutId: String): List<ScheduleUse> = plan.schedules.mapNotNull { s ->
    val days = s.days.filterValues { it == workoutId }.keys.sorted()
    if (days.isEmpty()) null else ScheduleUse(s.name, days)
}

/**
 * A workout can go unless it is the last one or a schedule still uses it: [PlanLoader] rejects a plan file with a
 * schedule that points to a missing workout.
 */
fun canDeleteWorkout(plan: Plan, workoutId: String): Boolean =
    plan.workouts.size > 1 && usesOfWorkout(plan, workoutId).isEmpty()
