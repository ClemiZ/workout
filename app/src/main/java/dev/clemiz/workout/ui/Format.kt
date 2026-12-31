package dev.clemiz.workout.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

/** 0:07, 12:34, 1:02:09 */
fun formatClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** 45 min, 1 h 05 min */
fun formatDuration(ms: Long): String {
    val minutes = (ms / 60_000).coerceAtLeast(0)
    return if (minutes >= 60) "%d h %02d min".format(minutes / 60, minutes % 60) else "$minutes min"
}

fun formatDay(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(dayFormat)

fun formatTime(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(timeFormat)

fun daysAgo(epochMs: Long): String {
    val then = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
    return when (val d = java.time.temporal.ChronoUnit.DAYS.between(then, LocalDate.now())) {
        0L -> "today"
        1L -> "yesterday"
        else -> "$d days ago"
    }
}

/** "62.5 kg" for a typed weight, or null if nothing was entered. */
fun weightLabel(w: String): String? = w.trim().takeIf { it.isNotEmpty() }?.let { "$it kg" }

/** 1 exercise, 8 exercises */
fun exerciseCount(n: Int): String = if (n == 1) "1 exercise" else "$n exercises"
