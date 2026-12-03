package dev.clemiz.workout.data

import android.content.Context
import org.json.JSONObject
import java.time.DayOfWeek

data class Exercise(
    val name: String,
    val sets: Int,
    val reps: String,
    val rest: String?,
    val notes: String?,
    /** https:// URL or a path inside the assets folder, e.g. "gifs/squat.gif". */
    val gif: String?,
    val weighted: Boolean,
    /** Can be dropped when tired (red rows in the plan). */
    val optional: Boolean,
    /** kg added to the recommended weight after a session where "Reps reached" was tapped. */
    val increment: Double,
) {
    /** "8-12 reps", but "30-45 sec" / "near failure" stay as written. */
    val repsLabel: String get() = repsLabel(reps)
}

fun repsLabel(reps: String): String = if (Regex("""[\d\s\-–]+""").matches(reps)) "$reps reps" else reps

data class Workout(val id: String, val name: String, val exercises: List<Exercise>)

data class Schedule(val name: String, val days: Map<DayOfWeek, String>)

data class Plan(val schedules: List<Schedule>, val workouts: Map<String, Workout>) {
    fun workoutFor(day: DayOfWeek, schedule: Int): Workout? =
        schedules.getOrNull(schedule)?.days?.get(day)?.let { workouts[it] }
}

object PlanLoader {
    private const val FILE = "workout_plan.json"
    private const val DEFAULT_INCREMENT = 2.5

    /** Reads assets/workout_plan.json. Errors carry a message meant for whoever edits the file. */
    fun load(context: Context): Result<Plan> = runCatching {
        val text = context.assets.open(FILE).bufferedReader().use { it.readText() }
        parse(JSONObject(text))
    }

    private fun parse(root: JSONObject): Plan {
        val workouts = buildMap {
            val arr = root.getJSONArray("workouts")
            for (i in 0 until arr.length()) {
                val w = arr.getJSONObject(i)
                val exArr = w.getJSONArray("exercises")
                val exercises = (0 until exArr.length()).map { j ->
                    val e = exArr.getJSONObject(j)
                    Exercise(
                        name = e.getString("name"),
                        sets = e.optInt("sets", 3).coerceIn(1, 20),
                        reps = e.opt("reps")?.toString().orEmpty(),
                        rest = e.optString("rest").ifBlank { null },
                        notes = e.optString("notes").ifBlank { null },
                        gif = e.optString("gif").ifBlank { null },
                        weighted = e.optBoolean("weighted", true),
                        optional = e.optBoolean("optional", false),
                        increment = e.optDouble("increment", DEFAULT_INCREMENT).takeIf { it > 0 } ?: DEFAULT_INCREMENT,
                    )
                }
                val id = w.getString("id")
                put(id, Workout(id, w.optString("name", id), exercises))
            }
        }
        fun parseDays(s: JSONObject): Map<DayOfWeek, String> = buildMap {
            for (key in s.keys()) {
                val day = runCatching { DayOfWeek.valueOf(key.uppercase()) }
                    .getOrElse { error("Unknown day \"$key\" in schedule (use MONDAY…SUNDAY)") }
                val id = s.getString(key)
                require(id in workouts) { "Schedule says $key → \"$id\", but there is no workout with that id" }
                put(day, id)
            }
        }
        // Either a list of named "schedules" or a single "schedule".
        val schedules = root.optJSONArray("schedules")?.let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Schedule(o.optString("name", "Schedule ${i + 1}"), parseDays(o.getJSONObject("days")))
            }
        } ?: listOf(Schedule("Default", parseDays(root.getJSONObject("schedule"))))
        require(schedules.isNotEmpty()) { "\"schedules\" is empty" }
        return Plan(schedules, workouts)
    }
}
