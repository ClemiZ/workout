package dev.clemiz.workout.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.clemiz.workout.R
import dev.clemiz.workout.Screen
import dev.clemiz.workout.WorkoutViewModel
import dev.clemiz.workout.data.Exercise
import dev.clemiz.workout.data.Plan
import dev.clemiz.workout.data.Workout
import dev.clemiz.workout.data.canDeleteWorkout
import dev.clemiz.workout.data.formatKg
import dev.clemiz.workout.data.isWorkoutNameTaken
import dev.clemiz.workout.data.isWorkoutNameValid
import dev.clemiz.workout.data.usesOfWorkout
import java.time.format.TextStyle
import java.util.Locale

private const val DEFAULT_INCREMENT = 2.5

/** Longer names don't fit the top bar next to the timer. */
private const val MAX_WORKOUT_NAME = 30

/** List of workouts to edit or add to, plus "Reset to bundled plan" once something was changed. */
@Composable
fun EditorScreen(vm: WorkoutViewModel, plan: Plan) {
    var confirmReset by remember { mutableStateOf(false) }
    var addWorkout by remember { mutableStateOf(false) }
    EditorScaffold(
        "Edit workouts",
        onBack = { vm.back() },
        floatingActionButton = {
            if (vm.active == null) {
                ExtendedFloatingActionButton(
                    onClick = { addWorkout = true },
                    // The button hides its text from screen readers, so the icon has to name it.
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = "Add workout") },
                    text = { Text("Add workout") },
                )
            }
        },
    ) { padding ->
        if (vm.active != null) {
            WorkoutInProgressNotice(padding)
            return@EditorScaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (vm.bundledPlanChanged) {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        "workout_plan.json was updated after you edited workouts here. The app still uses your edits; " +
                            "reset to use the new file instead.",
                        Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            plan.workouts.values.forEach { w ->
                Card(onClick = { vm.navigate(Screen.EditWorkout(w.id)) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(w.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text(
                            exerciseCount(w.exercises.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                if (vm.planEdited) "Your changes are saved on this phone and used instead of workout_plan.json."
                else "Changes are saved on this phone. They are used instead of workout_plan.json until you reset.",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (vm.planEdited) {
                OutlinedButton(onClick = { confirmReset = true }, Modifier.fillMaxWidth()) { Text("Reset to bundled plan") }
            }
            Spacer(Modifier.height(80.dp)) // so the last item isn't hidden behind the Add button
        }
    }

    if (addWorkout) {
        WorkoutNameDialog(plan, workout = null, onDismiss = { addWorkout = false }) { name ->
            addWorkout = false
            vm.createWorkout(name)
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset workouts and schedules?") },
            text = {
                Text(
                    "Every change made in the app is lost, including workouts and schedules you added. " +
                        "workout_plan.json is used again. Your history is kept.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; vm.resetPlan() }) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

/**
 * One workout's exercises: reorder with the arrows, tap to edit, add at the end. Rename or delete it in the top bar.
 * A new workout opens here without exercises; it is saved with the first one.
 */
@Composable
fun EditWorkoutScreen(vm: WorkoutViewModel, plan: Plan, workoutId: String) {
    val workout = plan.workouts[workoutId] ?: vm.draftWorkout(workoutId) ?: return
    val isDraft = workout.exercises.isEmpty()
    var confirmDelete by remember { mutableStateOf<Int?>(null) }
    var rename by remember { mutableStateOf(false) }
    var deleteWorkout by remember { mutableStateOf(false) }
    val locked = vm.active != null

    EditorScaffold(
        workout.name,
        onBack = { vm.back() },
        actions = {
            if (!locked) {
                IconButton(onClick = { rename = true }) {
                    Icon(painterResource(R.drawable.ic_edit), contentDescription = "Rename workout")
                }
                if (!isDraft) {
                    IconButton(onClick = { deleteWorkout = true }) {
                        Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete workout")
                    }
                }
            }
        },
        floatingActionButton = {
            if (!locked) {
                ExtendedFloatingActionButton(
                    onClick = { vm.navigate(Screen.EditExercise(workoutId, null)) },
                    // The button hides its text from screen readers, so the icon has to name it.
                    icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = "Add exercise") },
                    text = { Text("Add exercise") },
                )
            }
        },
    ) { padding ->
        if (locked) {
            WorkoutInProgressNotice(padding)
            return@EditorScaffold
        }
        if (isDraft) {
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text("No exercises yet", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Add the first exercise to save this workout. If you go back before that, it isn't kept.",
                    Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@EditorScaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            // Bottom space so the last row isn't hidden behind the Add button.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(workout.exercises) { i, ex ->
                Card(onClick = { vm.navigate(Screen.EditExercise(workoutId, i)) }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${i + 1}",
                            Modifier.width(28.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(ex.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOfNotNull(
                                    "${ex.sets} × ${ex.reps}",
                                    "no weight".takeIf { !ex.weighted },
                                    "optional".takeIf { ex.optional },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { vm.moveExercise(workoutId, i, i - 1) }, enabled = i > 0) {
                            Icon(painterResource(R.drawable.ic_arrow_up), contentDescription = "Move up")
                        }
                        IconButton(
                            onClick = { vm.moveExercise(workoutId, i, i + 1) },
                            enabled = i < workout.exercises.lastIndex,
                        ) {
                            Icon(painterResource(R.drawable.ic_arrow_down), contentDescription = "Move down")
                        }
                        // A workout needs at least one exercise.
                        IconButton(onClick = { confirmDelete = i }, enabled = workout.exercises.size > 1) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete")
                        }
                    }
                }
            }
        }
    }

    if (rename) {
        WorkoutNameDialog(plan, workout, onDismiss = { rename = false }) { name ->
            rename = false
            vm.renameWorkout(workoutId, name)
        }
    }

    if (deleteWorkout) {
        DeleteWorkoutDialog(plan, workout, onDismiss = { deleteWorkout = false }) {
            deleteWorkout = false
            vm.deleteWorkout(workoutId)
        }
    }

    confirmDelete?.let { i ->
        val ex = workout.exercises.getOrNull(i)
        if (ex == null) {
            confirmDelete = null
            return@let
        }
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${ex.name}?") },
            text = { Text("It is removed from ${workout.name}. Its history is kept.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; vm.deleteExercise(workoutId, i) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

/** Asks for the name of a new workout ([workout] null) or a new name for an existing one. */
@Composable
private fun WorkoutNameDialog(plan: Plan, workout: Workout?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val current = workout?.name.orEmpty()
    var name by remember { mutableStateOf(TextFieldValue(current, TextRange(current.length))) }
    val taken = isWorkoutNameTaken(plan, name.text, exceptId = workout?.id)
    val valid = isWorkoutNameValid(plan, name.text, exceptId = workout?.id)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (workout == null) "New workout" else "Rename workout") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { v -> if (v.text.length <= maxOf(MAX_WORKOUT_NAME, current.length)) name = v },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("Name") },
                singleLine = true,
                isError = taken,
                supportingText = when {
                    taken -> ({ Text("You already have a workout with this name") })
                    workout != null && workout.exercises.isNotEmpty() ->
                        ({ Text("Workouts already in your history keep the old name.") })
                    else -> null
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { if (valid) onConfirm(name.text) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.text) }, enabled = valid) { Text(if (workout == null) "Next" else "Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Confirms deleting [workout], or explains why it has to stay (see [canDeleteWorkout]). */
@Composable
private fun DeleteWorkoutDialog(plan: Plan, workout: Workout, onDismiss: () -> Unit, onDelete: () -> Unit) {
    if (canDeleteWorkout(plan, workout.id)) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Delete ${workout.name}?") },
            text = { Text("The workout and its exercises are removed. Its history is kept.") },
            confirmButton = {
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${workout.name} can't be deleted") },
        text = {
            if (plan.workouts.size <= 1) {
                Text("It is your only workout, and there has to be at least one.")
                return@AlertDialog
            }
            Column {
                Text("It is still in your weekly schedules:")
                usesOfWorkout(plan, workout.id).forEach { use ->
                    val days = use.days.joinToString { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH) }
                    Text("${use.schedule}: $days", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurface)
                }
                Text("Take it off those days first, with \"Edit schedules\" on the start page.", Modifier.padding(top = 16.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

/** Form for a new exercise ([index] null) or an existing one. Back discards the changes. */
@Composable
fun EditExerciseScreen(vm: WorkoutViewModel, plan: Plan, workoutId: String, index: Int?) {
    val workout = plan.workouts[workoutId] ?: vm.draftWorkout(workoutId) ?: return
    val original = index?.let { workout.exercises.getOrNull(it) }
    if (index != null && original == null) return

    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var sets by rememberSaveable { mutableStateOf((original?.sets ?: 3).toString()) }
    var reps by rememberSaveable { mutableStateOf(original?.reps ?: "8-12") }
    var rest by rememberSaveable { mutableStateOf(original?.rest ?: if (original == null) "60-90 s" else "") }
    var notes by rememberSaveable { mutableStateOf(original?.notes.orEmpty()) }
    var gif by rememberSaveable { mutableStateOf(original?.gif.orEmpty()) }
    var weighted by rememberSaveable { mutableStateOf(original?.weighted ?: true) }
    var optional by rememberSaveable { mutableStateOf(original?.optional ?: false) }
    var increment by rememberSaveable { mutableStateOf(formatKg(original?.increment ?: DEFAULT_INCREMENT)) }
    var pickGif by remember { mutableStateOf(false) }

    val trimmedName = name.trim()
    val duplicate = workout.exercises.withIndex().any { (i, e) -> i != index && e.name.equals(trimmedName, ignoreCase = true) }
    val setsValue = sets.toIntOrNull()?.takeIf { it in 1..20 }
    val incrementValue = increment.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val valid = trimmedName.isNotEmpty() && !duplicate && setsValue != null && (!weighted || incrementValue != null)
    val locked = vm.active != null

    fun save() {
        if (!valid || setsValue == null) return
        vm.saveExercise(
            workoutId,
            index,
            Exercise(
                name = trimmedName,
                sets = setsValue,
                reps = reps.trim(),
                rest = rest.trim().ifBlank { null },
                notes = notes.trim().ifBlank { null },
                gif = gif.trim().ifBlank { null },
                weighted = weighted,
                optional = optional,
                increment = incrementValue ?: original?.increment ?: DEFAULT_INCREMENT,
            ),
        )
        vm.navigate(Screen.EditWorkout(workoutId))
    }

    EditorScaffold(
        if (original == null) "Add exercise" else "Edit exercise",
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
                singleLine = true,
                isError = duplicate,
                supportingText = when {
                    duplicate -> ({ Text("${workout.name} already has an exercise with this name") })
                    original != null && trimmedName != original.name ->
                        ({ Text("History is matched by name, so a new name starts without history or a recommendation.") })
                    else -> null
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = sets,
                    onValueChange = { v -> if (v.length <= 2 && v.all(Char::isDigit)) sets = v },
                    modifier = Modifier.weight(1f),
                    label = { Text("Sets") },
                    singleLine = true,
                    isError = setsValue == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    value = reps,
                    onValueChange = { reps = it },
                    modifier = Modifier.weight(2f),
                    label = { Text("Reps") },
                    placeholder = { Text("8-12 or 30-45 sec") },
                    singleLine = true,
                )
            }
            OutlinedTextField(
                value = rest,
                onValueChange = { rest = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Rest") },
                placeholder = { Text("60-90 s") },
                singleLine = true,
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Notes") },
                minLines = 3,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = gif,
                    onValueChange = { gif = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("GIF") },
                    placeholder = { Text("gifs/name.gif or https://…") },
                    singleLine = true,
                )
                TextButton(onClick = { pickGif = true }, Modifier.padding(start = 4.dp)) { Text("Choose") }
            }
            if (gif.isNotBlank()) ExerciseGif(gif.trim(), trimmedName)

            SwitchRow(
                "Uses weights",
                "Turn off for bodyweight or timed exercises. Hides the weight fields and Reps reached.",
                weighted,
            ) { weighted = it }
            if (weighted) {
                OutlinedTextField(
                    value = increment,
                    onValueChange = { v -> if (v.length <= 5) increment = v },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Increment") },
                    suffix = { Text("kg") },
                    singleLine = true,
                    isError = incrementValue == null,
                    supportingText = { Text("Added to the recommended weight after Reps reached.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            SwitchRow("Optional", "Can be skipped when you're tired.", optional) { optional = it }

            Button(onClick = ::save, enabled = valid, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) {
                Text(if (original == null) "Add to ${workout.name}" else "Save")
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (pickGif) GifPicker(onDismiss = { pickGif = false }) { picked -> gif = picked; pickGif = false }
}

/** Lists the GIFs bundled in assets/gifs. Picks "" for none. */
@Composable
private fun GifPicker(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val files = remember { context.assets.list("gifs").orEmpty().filter { it.endsWith(".gif") }.sorted() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a GIF") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item {
                    Text(
                        "None",
                        Modifier.fillMaxWidth().clickable { onPick("") }.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider()
                }
                items(files) { file ->
                    Text(
                        file.removeSuffix(".gif").replace('_', ' ').replaceFirstChar(Char::uppercase),
                        Modifier.fillMaxWidth().clickable { onPick("gifs/$file") }.padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onChange, role = Role.Switch)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun WorkoutInProgressNotice(padding: PaddingValues) {
    Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
        Text("A workout is in progress", style = MaterialTheme.typography.titleLarge)
        Text(
            "Finish or discard it before editing workouts.",
            Modifier.padding(top = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                title = { Text(title) },
                actions = actions,
            )
        },
        floatingActionButton = floatingActionButton,
        content = content,
    )
}
