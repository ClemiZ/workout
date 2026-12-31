package dev.clemiz.workout.data

import java.net.URLDecoder
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * [days] (weekday → workout id) is what was planned on the days before [until], back to the previous entry, if any.
 * It holds the days themselves because the schedule they come from can be edited or deleted later.
 */
data class PastSchedule(val until: LocalDate, val days: Map<DayOfWeek, String>)

/** Id of the workout planned on [day] by the schedule used at that time; [current] are the days of the one in use now. */
fun List<PastSchedule>.plannedOn(day: LocalDate, current: Map<DayOfWeek, String>): String? =
    (firstOrNull { day.isBefore(it.until) }?.days ?: current)[day.dayOfWeek]

/** This list after the planned days changed on [today]: the days before it stay judged by [from]. */
fun List<PastSchedule>.afterChange(
    from: Map<DayOfWeek, String>,
    to: Map<DayOfWeek, String>,
    today: LocalDate,
): List<PastSchedule> {
    // After an earlier change today, the days before today already have their entry.
    val recordedToday = lastOrNull()?.until?.isBefore(today) == false
    return if (from == to || recordedToday) this else this + PastSchedule(today, from)
}

/** `until:DAY=id;DAY=id,…`, with the ids escaped as they can hold any character. */
fun List<PastSchedule>.encode(): String = joinToString(",") { past ->
    "${past.until}:" + past.days.entries.joinToString(";") { (day, id) -> "$day=${URLEncoder.encode(id, "UTF-8")}" }
}

/**
 * Reads what [encode] wrote, or the older `until:index,…`, where the index is looked up in [schedules]. What can't be
 * read counts as nothing planned, so a bad value never costs the user their streak.
 */
fun decodePastSchedules(text: String, schedules: List<Schedule>): List<PastSchedule> = text.split(",").mapNotNull { entry ->
    val until = runCatching { LocalDate.parse(entry.substringBefore(":")) }.getOrNull() ?: return@mapNotNull null
    val value = entry.substringAfter(":", "")
    val index = value.toIntOrNull()
    val days = if (index != null) {
        schedules.getOrNull(index)?.days.orEmpty()
    } else {
        value.split(";").mapNotNull {
            runCatching {
                DayOfWeek.valueOf(it.substringBefore("=")) to URLDecoder.decode(it.substringAfter("="), "UTF-8")
            }.getOrNull()
        }.toMap()
    }
    PastSchedule(until, days)
}

/**
 * The plan, the [index] of its schedule in use, and what was planned before that one. Everything that can change the
 * planned days goes through here, so that days before the change keep what they had.
 */
data class ScheduleState(val plan: Plan, val index: Int, val past: List<PastSchedule>) {

    private fun change(newPlan: Plan, newIndex: Int, today: LocalDate) = ScheduleState(
        newPlan,
        newIndex,
        past.afterChange(plan.schedules[index].days, newPlan.schedules[newIndex].days, today),
    )

    fun select(newIndex: Int, today: LocalDate): ScheduleState = change(plan, newIndex, today)

    /** Adds [schedule] at the end ([at] null) or replaces the one at [at]. The same one stays in use. */
    fun save(at: Int?, schedule: Schedule, today: LocalDate): ScheduleState {
        val schedules =
            if (at == null) plan.schedules + schedule else plan.schedules.mapIndexed { i, s -> if (i == at) schedule else s }
        return change(plan.copy(schedules = schedules), index, today)
    }

    /** Deletes the one at [at] unless it's the only one. If it was in use, the first one left is used instead. */
    fun delete(at: Int, today: LocalDate): ScheduleState {
        if (plan.schedules.size <= 1) return this
        val newIndex = when {
            at == index -> 0
            at < index -> index - 1
            else -> index
        }
        return change(plan.copy(schedules = plan.schedules.filterIndexed { i, _ -> i != at }), newIndex, today)
    }

    /** Goes back to the [bundled] plan, to its schedule with the same name as the one in use if there is one. */
    fun reset(bundled: Plan, today: LocalDate): ScheduleState {
        val sameName = bundled.schedules.indexOfFirst { it.name == plan.schedules[index].name }
        return change(bundled, if (sameName >= 0) sameName else index.coerceAtMost(bundled.schedules.lastIndex), today)
    }
}
