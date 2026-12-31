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
import dev.clemiz.workout.data.PastSchedule
import dev.clemiz.workout.data.Plan
import dev.clemiz.workout.data.PlanLoader
import dev.clemiz.workout.data.Recommendation
import dev.clemiz.workout.data.Schedule
import dev.clemiz.workout.data.ScheduleState
import dev.clemiz.workout.data.SessionLog
import dev.clemiz.workout.data.Store
import dev.clemiz.workout.data.Workout
import dev.clemiz.workout.data.addKg
import dev.clemiz.workout.data.canDeleteWorkout
import dev.clemiz.workout.data.decodePastSchedules
import dev.clemiz.workout.data.encode
import dev.clemiz.workout.data.isWorkoutNameValid
import dev.clemiz.workout.data.newWorkoutId
import dev.clemiz.workout.data.recommend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

sealed interface Screen {
    data object Home : Screen
    data object Workout : Screen
    data object History : Screen
    data class Detail(val startedAt: Long, val justFinished: Boolean = false) : Screen
    /** Workout editor: list of workouts. */
    data object Editor : Screen
    data class EditWorkout(val workoutId: String) : Screen
    /** [index] null = add a new exercise at the end. */
    data class EditExercise(val workoutId: String, val index: Int?) : Screen
    /** Weekly schedules: list of schedules. */
    data object Schedules : Screen
    /** [index] null = add a new schedule at the end. */
    data class EditSchedule(val index: Int?) : Screen
}

class WorkoutViewModel(private val app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val prefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    /** All disk writes go through one thread so they land in order. */
    private val io = Dispatchers.IO.limitedParallelism(1)

    var plan by mutableStateOf<Plan?>(null); private set
    var planError by mutableStateOf<String?>(null); private set

    /** True when the plan in use was changed in the app's editor (and is saved on the phone). */
    var planEdited by mutableStateOf(false); private set

    /** The bundled workout_plan.json changed since the in-app edits were made, so those edits hide it. */
    var bundledPlanChanged by mutableStateOf(false); private set

    private fun loadPlan() {
        val result = PlanLoader.load(app)
        plan = result.getOrNull()
        planError = result.exceptionOrNull()?.let { it.message ?: it.toString() }
        planEdited = PlanLoader.isEdited(app)
        bundledPlanChanged = planEdited && prefs.getString("bundledPlanHash", null) != bundledHash()
    }

    private fun bundledHash(): String = runCatching { PlanLoader.bundledText(app).hashCode().toString() }.getOrDefault("")

    init {
        loadPlan()
    }

    var loaded by mutableStateOf(false); private set
    var screen by mutableStateOf<Screen>(Screen.Home); private set
    var history by mutableStateOf<List<SessionLog>>(emptyList()); private set
    var active by mutableStateOf<ActiveSession?>(null); private set

    /** Which weekly schedule from the plan is in use (e.g. 3 or 4 days a week). */
    var scheduleIndex by mutableStateOf(0); private set

    /** What was planned before the current schedule, oldest first, so past days are judged by the schedule they had. */
    var pastSchedules by mutableStateOf<List<PastSchedule>>(emptyList()); private set

    private fun loadSchedules() {
        val schedules = plan?.schedules ?: return // unreadable plan: resetPlan calls this again
        scheduleIndex = prefs.getInt("schedule", 0).coerceIn(schedules.indices)
        pastSchedules = decodePastSchedules(prefs.getString("pastSchedules", null).orEmpty(), schedules)
        // Older versions stored past schedules by index: save the days now, before the schedules can change.
        saveSchedulePrefs()
    }

    init {
        loadSchedules()
    }

    private fun scheduleState(): ScheduleState? = plan?.let { ScheduleState(it, scheduleIndex, pastSchedules) }

    private fun useSchedules(new: ScheduleState) {
        plan = new.plan
        scheduleIndex = new.index
        pastSchedules = new.past
        saveSchedulePrefs()
    }

    private fun saveSchedulePrefs() = prefs.edit()
        .putInt("schedule", scheduleIndex)
        .putString("pastSchedules", pastSchedules.encode())
        .apply()

    fun selectSchedule(index: Int) {
        scheduleState()?.let { useSchedules(it.select(index, LocalDate.now())) }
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
        val to = index.coerceIn(0, count - 1)
        updateActive(a.copy(index = to, furthest = maxOf(a.furthest, to)))
    }

    /** [a] with exercise [exercise] marked as touched (counts as done when stopping early). */
    private fun touch(a: ActiveSession, exercise: Int): ActiveSession =
        a.copy(touched = List(a.weights.size) { i -> i == exercise || a.touched.getOrElse(i) { false } })

    fun setWeight(exercise: Int, set: Int, value: String) {
        val a = active ?: return
        val weights = a.weights.mapIndexed { i, sets ->
            if (i != exercise) sets else sets.mapIndexed { j, w -> if (j == set) value else w }
        }
        updateActive(touch(a, exercise).copy(weights = weights))
    }

    /** Weights per exercise from just before "Use for all sets" was tapped, for Undo. Not persisted. */
    private val weightsBeforeUseAll = mutableStateMapOf<Int, List<String>>()

    /** Puts the same weight into every set of one exercise (the "Use" button on the recommendation). */
    fun setAllWeights(exercise: Int, value: String) {
        val a = active ?: return
        weightsBeforeUseAll[exercise] = a.weights.getOrElse(exercise) { emptyList() }
        updateActive(touch(a, exercise).copy(weights = a.weights.mapIndexed { i, sets -> if (i == exercise) sets.map { value } else sets }))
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
        updateActive(touch(a, exercise).copy(repsReached = flags.mapIndexed { i, f -> if (i == exercise) !f else f }))
    }

    fun togglePause() {
        val a = active ?: return
        val now = System.currentTimeMillis()
        val pausedAt = a.pausedAt
        updateActive(
            if (pausedAt == null) a.copy(pausedAt = now)
            else a.copy(pausedAt = null, pausedMs = a.pausedMs + (now - pausedAt).coerceAtLeast(0))
        )
    }

    /**
     * True when more than half of the workout's non-optional weighted exercises aren't done yet (see
     * [ActiveSession.isDone]), so Stop asks whether the workout was started by accident. Workouts with no such
     * exercises use all non-optional exercises instead.
     */
    fun looksAccidental(): Boolean {
        val a = active ?: return false
        val exercises = activeWorkout?.exercises ?: return false
        val required = exercises.indices.filter { !exercises[it].optional && exercises[it].weighted }
            .ifEmpty { exercises.indices.filter { !exercises[it].optional } }
        if (required.isEmpty()) return false
        val notDone = required.count { !a.isDone(it) }
        return notDone * 2 > required.size
    }

    fun finishWorkout() = saveWorkout(stoppedEarly = false)

    /** Ends the workout early and saves it; exercises not done are saved without their pre-filled weights. */
    fun stopWorkout() = saveWorkout(stoppedEarly = true)

    private fun saveWorkout(stoppedEarly: Boolean) {
        val a = active ?: return
        val workout = activeWorkout ?: return
        val session = SessionLog(
            startedAt = a.startedAt,
            durationMs = a.elapsedAt(System.currentTimeMillis()),
            workoutId = workout.id,
            workoutName = workout.name,
            exercises = workout.exercises.mapIndexed { i, ex ->
                if (stoppedEarly && !a.isDone(i)) {
                    // Not done: no weights, so the pre-fill doesn't look like it was lifted.
                    ExerciseLog(ex.name, ex.reps, emptyList())
                } else if (ex.weighted) {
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

    // --- Workout editor. Editing is blocked while a workout is in progress, because the session's weights are
    // stored by exercise position.

    /**
     * A new workout that has no exercises yet. The plan needs at least one per workout, so it isn't in [plan] or on
     * disk, and can't be started, until its first exercise is saved. Going back before that drops it.
     */
    private var newWorkout by mutableStateOf<Workout?>(null)

    /** The new workout without exercises, if [workoutId] is that one. */
    fun draftWorkout(workoutId: String): Workout? = newWorkout?.takeIf { it.id == workoutId }

    /** Opens the editor for a new workout. */
    fun createWorkout(name: String) {
        val p = plan ?: return
        if (active != null || !isWorkoutNameValid(p, name)) return
        val w = Workout(newWorkoutId(p, history, System.currentTimeMillis()), name.trim(), emptyList())
        newWorkout = w
        screen = Screen.EditWorkout(w.id)
    }

    /** Keeps the id, so the workout keeps its history (past sessions still show the name they were done under). */
    fun renameWorkout(workoutId: String, name: String) {
        val p = plan ?: return
        if (active != null || !isWorkoutNameValid(p, name, exceptId = workoutId)) return
        val draft = draftWorkout(workoutId)
        if (draft != null) {
            newWorkout = draft.copy(name = name.trim())
            return
        }
        val w = p.workouts[workoutId] ?: return
        if (w.name != name.trim()) savePlan(p.copy(workouts = p.workouts + (workoutId to w.copy(name = name.trim()))))
    }

    /** Does nothing if the workout is still needed, see [canDeleteWorkout]. */
    fun deleteWorkout(workoutId: String) {
        val p = plan ?: return
        if (active != null || !canDeleteWorkout(p, workoutId)) return
        savePlan(p.copy(workouts = p.workouts - workoutId))
        screen = Screen.Editor
    }

    /** Adds [exercise] at the end ([index] null) or replaces the one at [index]. */
    fun saveExercise(workoutId: String, index: Int?, exercise: Exercise) = editWorkout(workoutId) { list ->
        if (index == null) list + exercise else list.mapIndexed { i, e -> if (i == index) exercise else e }
    }

    fun moveExercise(workoutId: String, from: Int, to: Int) = editWorkout(workoutId) { list ->
        if (to !in list.indices) list else list.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun deleteExercise(workoutId: String, index: Int) = editWorkout(workoutId) { list ->
        if (list.size <= 1) list else list.filterIndexed { i, _ -> i != index }
    }

    private fun editWorkout(workoutId: String, change: (List<Exercise>) -> List<Exercise>) {
        val p = plan ?: return
        if (active != null) return
        val w = p.workouts[workoutId] ?: draftWorkout(workoutId) ?: return
        val exercises = change(w.exercises)
        if (exercises.isEmpty()) return
        savePlan(p.copy(workouts = p.workouts + (workoutId to w.copy(exercises = exercises))))
        newWorkout = null // now part of the plan
    }

    /** Uses [updated] from now on and saves it on the phone as the in-app edited plan. */
    private fun savePlan(updated: Plan) {
        plan = updated
        // A fresh edit keeps whatever the bundled plan is now as "seen", so the "bundled plan changed" note only
        // shows when workout_plan.json is changed after this.
        if (!planEdited) prefs.edit().putString("bundledPlanHash", bundledHash()).apply()
        planEdited = true
        viewModelScope.launch(io) { PlanLoader.save(app, updated) }
    }

    // --- Schedule editor. Saved with the rest of the plan, and blocked during a workout like the workout editor.

    /** Adds [schedule] at the end ([index] null) or replaces the one at [index]. */
    fun saveSchedule(index: Int?, schedule: Schedule) = editSchedules { it.save(index, schedule, LocalDate.now()) }

    fun deleteSchedule(index: Int) = editSchedules { it.delete(index, LocalDate.now()) }

    private fun editSchedules(change: (ScheduleState) -> ScheduleState) {
        if (active != null) return
        val updated = change(scheduleState() ?: return)
        useSchedules(updated)
        savePlan(updated.plan)
    }

    /** Throws away the in-app edits and goes back to the bundled workout_plan.json. */
    fun resetPlan() {
        if (active != null) return
        viewModelScope.launch {
            withContext(io) { PlanLoader.reset(app) }
            val before = scheduleState()
            loadPlan()
            val bundled = plan
            if (before != null && bundled != null) useSchedules(before.reset(bundled, LocalDate.now()))
            else loadSchedules() // the edited plan couldn't be read, so they weren't loaded yet
        }
    }

    /** Where the system back gesture goes. Returns false when the app should close. */
    fun back(): Boolean {
        screen = when (val s = screen) {
            Screen.Home -> return false
            Screen.Workout -> Screen.Home // the workout keeps running; Home shows "Resume"
            Screen.History -> Screen.Home
            is Screen.Detail -> if (s.justFinished) Screen.Home else Screen.History
            Screen.Editor -> Screen.Home
            is Screen.EditWorkout -> {
                newWorkout = null
                Screen.Editor
            }
            is Screen.EditExercise -> Screen.EditWorkout(s.workoutId)
            Screen.Schedules -> Screen.Home
            is Screen.EditSchedule -> Screen.Schedules
        }
        return true
    }

    private fun updateActive(session: ActiveSession?) {
        if (session?.startedAt != active?.startedAt) weightsBeforeUseAll.clear() // workout started or ended
        active = session
        viewModelScope.launch(io) { store.saveActive(session) }
    }
}
