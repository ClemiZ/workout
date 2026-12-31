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
