package dev.clemiz.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.clemiz.workout.R
import dev.clemiz.workout.Screen
import dev.clemiz.workout.WorkoutViewModel
import dev.clemiz.workout.data.repsLabel
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: WorkoutViewModel) {
    val sessions = vm.recentHistory
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.navigate(Screen.Home) }) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                title = { Text("Last 30 days") },
            )
        },
    ) { padding ->
        if (sessions.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text("No workouts yet", style = MaterialTheme.typography.titleLarge)
                Text("Finished workouts show up here with how long they took.")
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                val total = sessions.sumOf { it.durationMs }
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Row(Modifier.padding(20.dp)) {
                        Stat("Workouts", sessions.size.toString(), Modifier.weight(1f))
                        Stat("Total time", formatDuration(total), Modifier.weight(1f))
                        Stat("Average", formatDuration(total / sessions.size), Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            items(sessions, key = { it.startedAt }) { s ->
                Card(onClick = { vm.navigate(Screen.Detail(s.startedAt)) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.workoutName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${formatDay(s.startedAt)} · ${formatTime(s.startedAt)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(formatClock(s.durationMs), style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(vm: WorkoutViewModel, screen: Screen.Detail) {
    val session = vm.history.firstOrNull { it.startedAt == screen.startedAt } ?: return
    // Previous session of the same workout, to compare durations.
    val previous = vm.history
        .filter { it.workoutId == session.workoutId && it.startedAt < session.startedAt }
        .maxByOrNull { it.startedAt }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                title = { Text(session.workoutName) },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (screen.justFinished) {
                Text("Workout complete!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
            }
            Text(
                "${formatDay(session.startedAt)} · started ${formatTime(session.startedAt)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Duration", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(formatClock(session.durationMs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                        if (previous != null) {
                            // Whole seconds, so the difference matches the two clocks as shown.
                            val diffMs = (session.durationMs / 1000 - previous.durationMs / 1000) * 1000
                            if (diffMs != 0L) {
                                Text(
                                    (if (diffMs > 0) "+" else "−") + formatClock(abs(diffMs)),
                                    Modifier.padding(start = 10.dp, bottom = 6.dp),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (diffMs > 0) FinishGreen else MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    if (previous != null) {
                        Text(
                            "Last time: ${formatClock(previous.durationMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Exercises", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Card(Modifier.fillMaxWidth()) {
                session.exercises.forEachIndexed { i, ex ->
                    if (i > 0) HorizontalDivider()
                    Column(Modifier.padding(16.dp)) {
                        Text(ex.name, style = MaterialTheme.typography.titleSmall)
                        val weights = ex.weights.mapNotNull(::weightLabel)
                        Text(
                            if (weights.isEmpty()) repsLabel(ex.reps) else repsLabel(ex.reps) + " · " + weights.joinToString(" / "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (ex.repsReached) {
                            Text("✓ Reps reached", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (screen.justFinished) {
                Spacer(Modifier.height(24.dp))
                Button(onClick = { vm.navigate(Screen.Home) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Done") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this workout?") },
            text = { Text("It will be removed from your history.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.deleteSession(session.startedAt) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
