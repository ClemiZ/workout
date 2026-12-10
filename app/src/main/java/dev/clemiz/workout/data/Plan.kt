package dev.clemiz.workout.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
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

/**
 * The plan ships in assets/workout_plan.json. Once it is changed in the app's editor, the edited copy is saved to
 * filesDir/workout_plan.json and used instead, until [reset] deletes it.
 */
object PlanLoader {
    private const val FILE = "workout_plan.json"
    private const val DEFAULT_INCREMENT = 2.5

    private fun editedFile(context: Context) = AtomicFile(File(context.filesDir, FILE))

    fun isEdited(context: Context): Boolean = editedFile(context).baseFile.exists()

    fun bundledText(context: Context): String = context.assets.open(FILE).bufferedReader().use { it.readText() }

    /** The edited copy if there is one, else the bundled plan. Errors carry a message meant for whoever edits the file. */
    fun load(context: Context): Result<Plan> = runCatching {
        val edited = editedFile(context)
        val text = if (edited.baseFile.exists()) edited.readFully().decodeToString() else bundledText(context)
        parse(JSONObject(text))
    }

    fun save(context: Context, plan: Plan) {
        val file = editedFile(context)
        val out = file.startWrite()
        try {
            out.write(toJson(plan).toString(2).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    /** Drops the in-app edits; the bundled plan is used again. */
    fun reset(context: Context) = editedFile(context).delete()

    private fun toJson(plan: Plan): JSONObject = JSONObject()
        .put("schedules", JSONArray(plan.schedules.map { s ->
            JSONObject().put("name", s.name).put("days", JSONObject().apply { s.days.forEach { (d, id) -> put(d.name, id) } })
        }))
        .put("workouts", JSONArray(plan.workouts.values.map { w ->
            JSONObject().put("id", w.id).put("name", w.name).put("exercises", JSONArray(w.exercises.map { e ->
                JSONObject()
                    .put("name", e.name)
                    .put("sets", e.sets)
                    .put("reps", e.reps)
                    .apply {
                        e.rest?.let { put("rest", it) }
                        e.notes?.let { put("notes", it) }
                        e.gif?.let { put("gif", it) }
                    }
                    .put("weighted", e.weighted)
                    .put("optional", e.optional)
                    .put("increment", e.increment)
            }))
        }))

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
                require(exercises.isNotEmpty()) { "Workout \"$id\" has no exercises" }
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
