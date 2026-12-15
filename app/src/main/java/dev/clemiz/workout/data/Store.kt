package dev.clemiz.workout.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One weight entry per set; strings exactly as typed ("" = not entered).
 * [repsReached]: the user tapped "Reps reached" (top of the rep range on every set) → go heavier next time.
 */
data class ExerciseLog(val name: String, val reps: String, val weights: List<String>, val repsReached: Boolean = false)

data class SessionLog(
    val startedAt: Long,
    val durationMs: Long,
    val workoutId: String,
    val workoutName: String,
    val exercises: List<ExerciseLog>,
)

/** The workout in progress. Persisted on every change so the timer survives the app being killed. */
data class ActiveSession(
    val workoutId: String,
    val startedAt: Long,
    val index: Int,
    /** weights[exercise][set] */
    val weights: List<List<String>>,
    /** repsReached[exercise] */
    val repsReached: List<Boolean> = List(weights.size) { false },
    /** Total time spent in finished pauses. */
    val pausedMs: Long = 0,
    /** Wall-clock time the current pause began; null while the timer is running. */
    val pausedAt: Long? = null,
    /** Furthest exercise page reached; every exercise before it counts as done when stopping early. */
    val furthest: Int = index,
    /** touched[exercise]: a weight was edited, or "Use for all sets" / "Reps reached" was tapped. */
    val touched: List<Boolean> = List(weights.size) { false },
) {
    /** Done = touched, or moved past with Next. Pre-filled weights alone don't count. */
    fun isDone(exercise: Int): Boolean = exercise < furthest || touched.getOrElse(exercise) { false }

    val isPaused: Boolean get() = pausedAt != null

    /** Workout time at wall-clock [now], not counting pauses. */
    fun elapsedAt(now: Long): Long = ((pausedAt ?: now) - startedAt - pausedMs).coerceAtLeast(0)
}

class Store(context: Context) {
    private val historyFile = AtomicFile(File(context.filesDir, "history.json"))
    private val activeFile = AtomicFile(File(context.filesDir, "active_session.json"))

    fun loadHistory(): List<SessionLog> = read(historyFile)?.let { text ->
        val arr = JSONArray(text)
        (0 until arr.length()).map { sessionFromJson(arr.getJSONObject(it)) }
    }.orEmpty().sortedByDescending { it.startedAt }

    fun saveHistory(sessions: List<SessionLog>) =
        write(historyFile, JSONArray(sessions.map(::sessionToJson)).toString())

    fun loadActive(): ActiveSession? = read(activeFile)?.let { text ->
        val o = JSONObject(text)
        ActiveSession(
            workoutId = o.getString("workoutId"),
            startedAt = o.getLong("startedAt"),
            index = o.getInt("index"),
            weights = o.getJSONArray("weights").let { arr ->
                (0 until arr.length()).map { arr.getJSONArray(it).toStrings() }
            },
            // Missing in sessions saved before "Reps reached" existed.
            repsReached = o.optJSONArray("repsReached")?.let { arr -> (0 until arr.length()).map { arr.getBoolean(it) } }
                ?: List(o.getJSONArray("weights").length()) { false },
            // Missing in sessions saved before pausing existed.
            pausedMs = o.optLong("pausedMs", 0),
            pausedAt = if (o.has("pausedAt")) o.getLong("pausedAt") else null,
            // Missing in sessions saved before the Stop button existed.
            furthest = o.optInt("furthest", o.getInt("index")),
            touched = o.optJSONArray("touched")?.let { arr -> (0 until arr.length()).map { arr.getBoolean(it) } }
                ?: List(o.getJSONArray("weights").length()) { false },
        )
    }

    fun saveActive(session: ActiveSession?) {
        if (session == null) {
            activeFile.delete()
            return
        }
        val o = JSONObject()
            .put("workoutId", session.workoutId)
            .put("startedAt", session.startedAt)
            .put("index", session.index)
            .put("weights", JSONArray(session.weights.map { JSONArray(it) }))
            .put("repsReached", JSONArray(session.repsReached))
            .put("pausedMs", session.pausedMs)
            .put("furthest", session.furthest)
            .put("touched", JSONArray(session.touched))
        session.pausedAt?.let { o.put("pausedAt", it) }
        write(activeFile, o.toString())
    }

    private fun sessionToJson(s: SessionLog) = JSONObject()
        .put("startedAt", s.startedAt)
        .put("durationMs", s.durationMs)
        .put("workoutId", s.workoutId)
        .put("workoutName", s.workoutName)
        .put("exercises", JSONArray(s.exercises.map { e ->
            JSONObject().put("name", e.name).put("reps", e.reps).put("weights", JSONArray(e.weights))
                .put("repsReached", e.repsReached)
        }))

    private fun sessionFromJson(o: JSONObject) = SessionLog(
        startedAt = o.getLong("startedAt"),
        durationMs = o.getLong("durationMs"),
        workoutId = o.optString("workoutId"),
        workoutName = o.getString("workoutName"),
        exercises = o.getJSONArray("exercises").let { arr ->
            (0 until arr.length()).map {
                val e = arr.getJSONObject(it)
                ExerciseLog(
                    e.getString("name"),
                    e.optString("reps"),
                    e.getJSONArray("weights").toStrings(),
                    e.optBoolean("repsReached", false),
                )
            }
        },
    )

    private fun JSONArray.toStrings() = (0 until length()).map { getString(it) }

    private fun read(file: AtomicFile): String? =
        if (file.baseFile.exists()) file.readFully().decodeToString() else null

    private fun write(file: AtomicFile, text: String) {
        val out = file.startWrite()
        try {
            out.write(text.encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }
}
