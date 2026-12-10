package dev.clemiz.workout

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.clemiz.workout.data.ActiveSession
import dev.clemiz.workout.data.Exercise
import dev.clemiz.workout.data.ExerciseLog
import dev.clemiz.workout.data.Plan
import dev.clemiz.workout.data.PlanLoader
import dev.clemiz.workout.data.Recommendation
import dev.clemiz.workout.data.SessionLog
import dev.clemiz.workout.data.Store
import dev.clemiz.workout.data.Workout
import dev.clemiz.workout.data.addKg
import dev.clemiz.workout.data.recommend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

sealed interface Screen {
    data object Home : Screen
    data object Workout : Screen
    data object History : Screen
    data class Detail(val startedAt: Long, val justFinished: Boolean = false) : Screen
}

class WorkoutViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val prefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    /** All disk writes go through one thread so they land in order. */
    private val io = Dispatchers.IO.limitedParallelism(1)

    private val planResult = PlanLoader.load(app)
    val plan: Plan? = planResult.getOrNull()
    val planError: String? = planResult.exceptionOrNull()?.let { it.message ?: it.toString() }

    var loaded by mutableStateOf(false); private set
    var screen by mutableStateOf<Screen>(Screen.Home); private set
    var history by mutableStateOf<List<SessionLog>>(emptyList()); private set
    var active by mutableStateOf<ActiveSession?>(null); private set

    /** Which weekly schedule from the plan is in use (e.g. 3 or 4 days a week). */
    var scheduleIndex by mutableStateOf(
        prefs.getInt("schedule", 0).coerceIn(0, ((plan?.schedules?.size ?: 1) - 1).coerceAtLeast(0))
    ); private set

    fun selectSchedule(index: Int) {
        scheduleIndex = index
        prefs.edit().putInt("schedule", index).apply()
    }

    val activeWorkout: Workout? get() = active?.let { plan?.workouts?.get(it.workoutId) }

    init {
        viewModelScope.launch {
            val (h, a) = withContext(io) { store.loadHistory() to store.loadActive() }
            history = h
            // Drop a saved session whose workout no longer exists in the plan.
            active = a?.takeIf { plan?.workouts?.containsKey(it.workoutId) == true }
            if (active != null) screen = Screen.Workout
            loaded = true
        }
    }

    /** Sessions from the last 30 days, newest first. */
    val recentHistory: List<SessionLog>
        get() {
            val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)
            return history.filter { it.startedAt >= cutoff }
        }

    fun lastSessionOf(workoutId: String): SessionLog? = history.firstOrNull { it.workoutId == workoutId }

    /** The exercise's log from the most recent session that has at least one weight entered for it. */
    fun lastLog(exerciseName: String): ExerciseLog? = history.firstNotNullOfOrNull { s ->
        s.exercises.firstOrNull { it.name == exerciseName }?.takeIf { e -> e.weights.any { it.isNotBlank() } }
    }

    /** Last weight used, plus the exercise's increment if "Reps reached" was tapped last time. */
    fun recommendation(exercise: Exercise): Recommendation? = recommend(exercise, lastLog(exercise.name))

    fun navigate(to: Screen) {
        screen = to
    }

    fun startWorkout(workout: Workout) {
        if (active != null) {
            screen = Screen.Workout
            return
        }
        // Pre-fill each set with last time's weight, bumped by the increment if the reps were reached.
        val weights = workout.exercises.map { ex ->
            if (!ex.weighted) return@map List(ex.sets) { "" }
            val log = lastLog(ex.name)
            val last = log?.weights
            List(ex.sets) { i ->
                val w = last?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: last?.lastOrNull { it.isNotBlank() } ?: ""
                if (log?.repsReached == true) addKg(w, ex.increment) else w
            }
        }
        val repsReached = List(workout.exercises.size) { false }
        updateActive(ActiveSession(workout.id, System.currentTimeMillis(), 0, weights, repsReached))
        screen = Screen.Workout
    }

    fun goTo(index: Int) {
        val a = active ?: return
        val count = activeWorkout?.exercises?.size ?: return
        updateActive(a.copy(index = index.coerceIn(0, count - 1)))
    }

    fun setWeight(exercise: Int, set: Int, value: String) {
        val a = active ?: return
        val weights = a.weights.mapIndexed { i, sets ->
            if (i != exercise) sets else sets.mapIndexed { j, w -> if (j == set) value else w }
        }
        updateActive(a.copy(weights = weights))
    }

    /** Weights per exercise from just before "Use for all sets" was tapped, for Undo. Not persisted. */
    private val weightsBeforeUseAll = mutableStateMapOf<Int, List<String>>()

    /** Puts the same weight into every set of one exercise (the "Use" button on the recommendation). */
    fun setAllWeights(exercise: Int, value: String) {
        val a = active ?: return
        weightsBeforeUseAll[exercise] = a.weights.getOrElse(exercise) { emptyList() }
        updateActive(a.copy(weights = a.weights.mapIndexed { i, sets -> if (i == exercise) sets.map { value } else sets }))
    }

    /** True while the exercise still holds what "Use for all sets" put in, so Undo can put the old weights back. */
    fun canUndoUseAll(exercise: Int, value: String): Boolean =
        weightsBeforeUseAll.containsKey(exercise) && active?.weights?.getOrNull(exercise)?.all { it == value } == true

    fun undoUseAll(exercise: Int) {
        val a = active ?: return
        val before = weightsBeforeUseAll.remove(exercise) ?: return
        updateActive(a.copy(weights = a.weights.mapIndexed { i, sets -> if (i == exercise) before else sets }))
    }

    fun toggleRepsReached(exercise: Int) {
        val a = active ?: return
        val flags = List(a.weights.size) { i -> a.repsReached.getOrElse(i) { false } }
        updateActive(a.copy(repsReached = flags.mapIndexed { i, f -> if (i == exercise) !f else f }))
    }

    fun finishWorkout() {
        val a = active ?: return
        val workout = activeWorkout ?: return
        val session = SessionLog(
            startedAt = a.startedAt,
            durationMs = System.currentTimeMillis() - a.startedAt,
            workoutId = workout.id,
            workoutName = workout.name,
            exercises = workout.exercises.mapIndexed { i, ex ->
                if (ex.weighted) {
                    ExerciseLog(ex.name, ex.reps, a.weights.getOrElse(i) { emptyList() }, a.repsReached.getOrElse(i) { false })
                } else {
                    ExerciseLog(ex.name, ex.reps, emptyList())
                }
            },
        )
        history = listOf(session) + history
        val snapshot = history
        viewModelScope.launch(io) { store.saveHistory(snapshot) }
        updateActive(null)
        screen = Screen.Detail(session.startedAt, justFinished = true)
    }

    fun discardWorkout() {
        updateActive(null)
        screen = Screen.Home
    }

    fun deleteSession(startedAt: Long) {
        history = history.filterNot { it.startedAt == startedAt }
        val snapshot = history
        viewModelScope.launch(io) { store.saveHistory(snapshot) }
        screen = Screen.History
    }

    /** Where the system back gesture goes. Returns false when the app should close. */
    fun back(): Boolean {
        screen = when (val s = screen) {
            Screen.Home -> return false
            Screen.Workout -> Screen.Home // the workout keeps running; Home shows "Resume"
            Screen.History -> Screen.Home
            is Screen.Detail -> if (s.justFinished) Screen.Home else Screen.History
        }
        return true
    }

    private fun updateActive(session: ActiveSession?) {
        if (session?.startedAt != active?.startedAt) weightsBeforeUseAll.clear() // workout started or ended
        active = session
        viewModelScope.launch(io) { store.saveActive(session) }
    }
}
