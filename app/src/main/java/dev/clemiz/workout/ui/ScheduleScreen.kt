package dev.clemiz.workout.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.clemiz.workout.R
import dev.clemiz.workout.Screen
import dev.clemiz.workout.WorkoutViewModel
import dev.clemiz.workout.data.Plan
import dev.clemiz.workout.data.Schedule
import dev.clemiz.workout.data.Workout
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** The weekly schedules: tap to edit, add at the end. Which one is used is picked on Home. */
@Composable
fun SchedulesScreen(vm: WorkoutViewModel, plan: Plan) {
    var confirmDelete by remember { mutableStateOf<Int?>(null) }
    val locked = vm.active != null

    EditorScaffold(
        "Weekly schedules",
        onBack = { vm.back() },
        floatingActionButton = {
            if (!locked) {
                ExtendedFloatingActionButton(
                    onClick = { vm.navigate(Screen.EditSchedule(null)) },
                    // The button hides its text from screen readers, so the icon has to say it.
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = "Add schedule") },
                    text = { Text("Add schedule") },
                )
            }
        },
    ) { padding ->
        if (locked) {
            WorkoutInProgressNotice(padding)
            return@EditorScaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            // Bottom space so the last row isn't hidden behind the Add button.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(plan.schedules) { i, schedule ->
                Card(onClick = { vm.navigate(Screen.EditSchedule(i)) }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(schedule.name, style = MaterialTheme.typography.titleMedium)
                            val days = DayOfWeek.entries.filter { it in schedule.days }
                                .joinToString { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
                            Text(
                                if (i == vm.scheduleIndex) "In use · $days" else days,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // The app needs at least one schedule.
                        IconButton(onClick = { confirmDelete = i }, enabled = plan.schedules.size > 1) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete")
                        }
                    }
                }
            }
        }
    }

    confirmDelete?.let { i ->
        val schedule = plan.schedules.getOrNull(i)
        if (schedule == null) {
            confirmDelete = null
            return@let
        }
        val replacement = plan.schedules.filterIndexed { other, _ -> other != i }.firstOrNull()?.takeIf { i == vm.scheduleIndex }
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete “${schedule.name}”?") },
            text = {
                Text(
                    listOfNotNull(
                        replacement?.let { "It is in use now; “${it.name}” will be used instead." },
                        "Your history and streak are kept.",
                    ).joinToString(" ")
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; vm.deleteSchedule(i) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

/** Form for a new schedule ([index] null) or an existing one. Back discards the changes. */
@Composable
fun EditScheduleScreen(vm: WorkoutViewModel, plan: Plan, index: Int?) {
    val original = index?.let { plan.schedules.getOrNull(it) }
    if (index != null && original == null) return

    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var days by rememberSaveable { mutableStateOf(original?.days.orEmpty()) }

    val trimmedName = name.trim()
    val duplicate = plan.schedules.withIndex().any { (i, s) -> i != index && s.name.equals(trimmedName, ignoreCase = true) }
    val valid = trimmedName.isNotEmpty() && !duplicate && days.isNotEmpty()
    val locked = vm.active != null

    fun save() {
        if (!valid) return
        vm.saveSchedule(index, Schedule(trimmedName, days))
        vm.navigate(Screen.Schedules)
    }

    EditorScaffold(
        if (original == null) "Add schedule" else "Edit schedule",
        onBack = { vm.back() },
        actions = { if (!locked) TextButton(onClick = ::save, enabled = valid) { Text("Save") } },
    ) { padding ->
        if (locked) {
            WorkoutInProgressNotice(padding)
            return@EditorScaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                placeholder = { Text("5 days") },
                singleLine = true,
                isError = duplicate,
                supportingText = if (duplicate) ({ Text("There is already a schedule with this name") }) else null,
            )
            Card(Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEachIndexed { i, day ->
                    if (i > 0) HorizontalDivider()
                    DayRow(day, plan.workouts[days[day]], plan.workouts.values) { picked ->
                        days = if (picked == null) days - day else days + (day to picked.id)
                    }
                }
            }
            Text(
                if (days.isEmpty()) "Tap a day to pick its workout. A schedule needs at least one."
                else "Tap a day to change its workout.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = ::save, enabled = valid, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) {
                Text(if (original == null) "Add schedule" else "Save")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** A weekday with its [workout] (null = rest); tapping it opens a menu with all [workouts]. */
@Composable
private fun DayRow(day: DayOfWeek, workout: Workout?, workouts: Collection<Workout>, onPick: (Workout?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Choose a workout") { open = true }
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(day.getDisplayName(TextStyle.FULL, Locale.ENGLISH), Modifier.width(112.dp))
            Text(
                workout?.name ?: "Rest",
                Modifier.weight(1f),
                color = if (workout == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Icon(
                painterResource(R.drawable.ic_arrow_drop_down),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Opens over the workout names, not the weekdays.
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, offset = DpOffset(112.dp, 0.dp)) {
            DropdownMenuItem(text = { Text("Rest") }, onClick = { open = false; onPick(null) })
            workouts.forEach { w ->
                DropdownMenuItem(text = { Text(w.name) }, onClick = { open = false; onPick(w) })
            }
        }
    }
}
