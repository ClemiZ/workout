package dev.clemiz.workout.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** [index] was the schedule in use on the days before [until] (back to the previous entry, if any). */
data class PastSchedule(val until: LocalDate, val index: Int)

/** The state of the streak on one day; see [findStreak] for the rules. */
data class Streak(
    /** Workouts in the streak; 0 = no streak. */
    val count: Int = 0,
    /** Day of the workout that started it. */
    val startDay: LocalDate? = null,
    /** Day of the last workout before today that counted. */
    val lastDay: LocalDate? = null,
    /** Nothing left to do today: the planned workout is done, or it's a rest day and the streak isn't frozen. */
    val renewed: Boolean = false,
    /** When frozen, the day a workout has to be done to save the streak (today or later); null = not frozen. */
    val saveOn: LocalDate? = null,
) {
    val isFrozen: Boolean get() = saveOn != null
}

/**
 * The streak on [today], worked out from the saved sessions, so discarded and deleted workouts never count.
 *
 * - Any workout starts a streak at 1. After that it goes up by 1 for each planned day with a workout. Which workout
 *   doesn't matter ("Do a different workout" counts too); extra workouts on rest days don't add anything.
 * - A planned day without a workout freezes the streak once the day is over. A workout the day after, or on the next
 *   planned day, saves it and counts. If neither happens, the streak is back to 0.
 *
 * [pastSchedules] (oldest first) are the schedules used before the current one, so switching schedules doesn't
 * change which days were planned in the past.
 */
fun findStreak(
    plan: Plan,
    schedule: Int,
    pastSchedules: List<PastSchedule>,
    history: List<SessionLog>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
): Streak {
    val workoutDays = history.mapTo(HashSet()) { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
    fun isPlanned(day: LocalDate): Boolean {
        val index = pastSchedules.firstOrNull { day.isBefore(it.until) }?.index ?: schedule
        return plan.workoutFor(day.dayOfWeek, index) != null
    }

    var count = 0
    var startDay: LocalDate? = null
    var lastDay: LocalDate? = null
    var missed: LocalDate? = null
    var day = workoutDays.minOrNull() ?: return Streak()
    while (!day.isAfter(today)) {
        val done = day in workoutDays
        val planned = isPlanned(day)
        val counts = done && (count == 0 || planned || missed == day.minusDays(1))
        if (counts) {
            if (count == 0) startDay = day
            count++
            missed = null
            if (day != today) lastDay = day
        } else if (count > 0 && planned && day != today) { // today isn't over yet
            if (missed == null) {
                missed = day
            } else {
                count = 0
                startDay = null
                lastDay = null
                missed = null
            }
        }
        day = day.plusDays(1)
    }
    if (count == 0) return Streak()

    val saveOn = missed?.let {
        if (it == today.minusDays(1) || isPlanned(today)) today
        else (1L..7L).map(today::plusDays).firstOrNull(::isPlanned) ?: today
    }
    return Streak(
        count = count,
        startDay = startDay,
        lastDay = lastDay,
        renewed = missed == null && (today in workoutDays || !isPlanned(today)),
        saveOn = saveOn,
    )
}

/**
 * "7 days", "1 month" … "11 months", "1 year", "2 years" …: how long the streak has lasted, if it got there since the
 * last workout before today. So a milestone shows from the day it is reached until the end of the next workout day,
 * also when it falls on a rest day. Null while frozen.
 */
fun Streak.milestone(today: LocalDate): String? {
    val start = startDay ?: return null
    if (isFrozen) return null
    fun label(n: Long, unit: String) = if (n == 1L) "1 $unit" else "$n ${unit}s"
    val milestones = sequence {
        yield(start.plusDays(7) to "7 days")
        for (m in 1L..11L) yield(start.plusMonths(m) to label(m, "month"))
        for (y in 1L..100L) yield(start.plusYears(y) to label(y, "year"))
    }
    val (reached, label) = milestones.takeWhile { !it.first.isAfter(today) }.lastOrNull() ?: return null
    return label.takeIf { lastDay == null || reached.isAfter(lastDay) }
}
