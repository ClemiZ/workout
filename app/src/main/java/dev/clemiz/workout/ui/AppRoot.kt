package dev.clemiz.workout.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clemiz.workout.Screen
import dev.clemiz.workout.WorkoutViewModel

@Composable
fun AppRoot(vm: WorkoutViewModel = viewModel()) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val plan = vm.plan
        when {
            plan == null -> PlanError(vm.planError.orEmpty(), onReset = if (vm.planEdited) vm::resetPlan else null)
            !vm.loaded -> Box(Modifier.fillMaxSize())
            else -> {
                BackHandler(enabled = vm.screen != Screen.Home) { vm.back() }
                when (val s = vm.screen) {
                    Screen.Home -> HomeScreen(vm, plan)
                    Screen.Workout -> WorkoutScreen(vm)
                    Screen.History -> HistoryScreen(vm)
                    is Screen.Detail -> SessionDetailScreen(vm, s)
                    Screen.Editor -> EditorScreen(vm, plan)
                    is Screen.EditWorkout -> EditWorkoutScreen(vm, plan, s.workoutId)
                    // key: a fresh form (and saved state) per exercise
                    is Screen.EditExercise -> key(s) { EditExerciseScreen(vm, plan, s.workoutId, s.index) }
                    Screen.Schedules -> SchedulesScreen(vm, plan)
                    is Screen.EditSchedule -> key(s) { EditScheduleScreen(vm, plan, s.index) }
                }
            }
        }
    }
}

@Composable
private fun PlanError(message: String, onReset: (() -> Unit)?) {
    Column(Modifier.safeDrawingPadding().padding(24.dp)) {
        Text(
            if (onReset != null) "Couldn't read the plan edited in the app" else "Couldn't read workout_plan.json",
            style = MaterialTheme.typography.titleLarge,
        )
        Text(message, Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error)
        if (onReset != null) {
            Button(onClick = onReset, Modifier.padding(top = 20.dp)) { Text("Reset to the bundled plan") }
        }
    }
}
