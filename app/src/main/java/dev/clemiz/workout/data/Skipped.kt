package dev.clemiz.workout.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A workout planned for [day]. */
data class PlannedDay(val workout: Workout, val day: LocalDate)

/**
 * Planned workouts from the last [lookbackDays] days (today not included) that weren't done.
 *
 * Each logged session is matched to the latest not-yet-matched planned day of the same workout on or before the day
 * it was done, so doing a skipped workout later (also today) makes up for it; failing that, to the earliest later
 * one, so swapping two days' workouts isn't a skip. Days before the first logged session
 * are ignored, so a fresh install doesn't start with a list of skips. Newest first.
 *
 * Each day is judged by the schedule it had ([pastSchedules]); workouts that are no longer in the plan are left out.
 */
fun findSkipped(
    plan: Plan,
    schedule: Int,
    pastSchedules: List<PastSchedule>,
    history: List<SessionLog>,
    today: LocalDate,
    lookbackDays: Int = 7,
    zone: ZoneId = ZoneId.systemDefault(),
): List<PlannedDay> {
    if (history.isEmpty()) return emptyList()
    fun dateOf(s: SessionLog): LocalDate = Instant.ofEpochMilli(s.startedAt).atZone(zone).toLocalDate()

    val currentDays = plan.schedules.getOrNull(schedule)?.days.orEmpty()
    val firstDay = history.minOf(::dateOf)
    val slots = (lookbackDays downTo 1)
        .map { today.minusDays(it.toLong()) }
        .filter { !it.isBefore(firstDay) }
        .mapNotNull { day -> plan.workouts[pastSchedules.plannedOn(day, currentDays)]?.let { PlannedDay(it, day) } }
    if (slots.isEmpty()) return emptyList()

    val matched = BooleanArray(slots.size)
    history.filter { !dateOf(it).isBefore(slots.first().day) }.sortedBy { it.startedAt }.forEach { s ->
        val date = dateOf(s)
        val open = slots.indices.filter { slots[it].workout.id == s.workoutId && !matched[it] }
        // Prefer making up a past day; otherwise it was done early (e.g. swapped with another day's workout).
        val i = open.lastOrNull { !slots[it].day.isAfter(date) } ?: open.firstOrNull()
        if (i != null) matched[i] = true
    }
    return slots.filterIndexed { i, _ -> !matched[i] }.reversed()
}

/** The next planned workout after [today] within a week, with its date. */
fun nextWorkout(plan: Plan, schedule: Int, today: LocalDate): PlannedDay? =
    (1L..7L).firstNotNullOfOrNull { d ->
        val day = today.plusDays(d)
        plan.workoutFor(day.dayOfWeek, schedule)?.let { PlannedDay(it, day) }
    }
