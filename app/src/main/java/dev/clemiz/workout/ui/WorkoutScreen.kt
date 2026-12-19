package dev.clemiz.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import dev.clemiz.workout.R
import dev.clemiz.workout.WorkoutViewModel
import dev.clemiz.workout.data.ActiveSession
import dev.clemiz.workout.data.Exercise
import dev.clemiz.workout.data.formatKg
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(vm: WorkoutViewModel) {
    val session = vm.active
    val workout = vm.activeWorkout
    if (session == null || workout == null) return

    val index = session.index
    val exercise = workout.exercises[index]
    val isFirst = index == 0
    val isLast = index == workout.exercises.lastIndex
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    var askAccidental by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    // Keep the screen awake while working out.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // New exercise → start at the top.
    LaunchedEffect(index) { scroll.scrollTo(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { confirmDiscard = true }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Discard workout")
                    }
                },
                title = { Text(workout.name) },
                actions = {
                    ElapsedTimer(
                        session,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                    IconButton(onClick = vm::togglePause) {
                        Icon(
                            painterResource(if (session.isPaused) R.drawable.ic_play else R.drawable.ic_pause),
                            contentDescription = if (session.isPaused) "Resume timer" else "Pause timer",
                        )
                    }
                    IconButton(
                        onClick = { if (vm.looksAccidental()) askAccidental = true else confirmStop = true },
                        Modifier.padding(end = 4.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_stop), contentDescription = "Stop workout")
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { vm.goTo(index - 1) },
                        enabled = !isFirst,
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Previous")
                    }
                    if (isLast) {
                        Button(
                            onClick = vm::finishWorkout,
                            modifier = Modifier.weight(1f).height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FinishGreen, contentColor = Color.White),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Finish", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(onClick = { vm.goTo(index + 1) }, modifier = Modifier.weight(1f).height(56.dp)) {
                            Text("Next")
                            Spacer(Modifier.width(6.dp))
                            Icon(painterResource(R.drawable.ic_arrow_forward), contentDescription = null, Modifier.size(20.dp))
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp),
        ) {
            LinearProgressIndicator(
                progress = { (index + 1f) / workout.exercises.size },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                // No end-of-track dot: it showed as a sliver of "completed" color at the far right.
                drawStopIndicator = {},
            )
            Text(
                "Exercise ${index + 1} of ${workout.exercises.size}",
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(exercise.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))

            ExerciseGif(exercise.gif, exercise.name)

            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = {}, label = { Text("${exercise.sets} sets") })
                AssistChip(onClick = {}, label = { Text(exercise.repsLabel) })
                exercise.rest?.let { AssistChip(onClick = {}, label = { Text("Rest $it") }) }
                if (exercise.optional) {
                    AssistChip(
                        onClick = {},
                        label = { Text("Optional") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            labelColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    )
                }
            }
            exercise.notes?.let {
                Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
            }

            if (exercise.weighted) {
                Spacer(Modifier.height(16.dp))
                WeightRecommendation(vm, index, exercise)
                Spacer(Modifier.height(16.dp))
                WeightInputs(vm, index, exercise, session.weights.getOrElse(index) { emptyList() })
                Spacer(Modifier.height(12.dp))
                RepsReachedButton(
                    reached = session.repsReached.getOrElse(index) { false },
                    exercise = exercise,
                    onToggle = { vm.toggleRepsReached(index) },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard workout?") },
            text = { Text("The timer stops and nothing from this workout is saved.") },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; vm.discardWorkout() }) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep going") } },
        )
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("End workout now?") },
            text = { Text("It's saved to your history. Exercises you didn't get to are saved without weights.") },
            confirmButton = {
                TextButton(onClick = { confirmStop = false; vm.stopWorkout() }) { Text("End & save") }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep going") } },
        )
    }

    if (askAccidental) {
        AlertDialog(
            onDismissRequest = { askAccidental = false },
            title = { Text("Started by accident?") },
            text = {
                Text(
                    "Most of this workout isn't done yet. Delete it if you started it by mistake, " +
                        "or keep it to save what you did (e.g. if you're just done for today)."
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { askAccidental = false; vm.discardWorkout() }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { askAccidental = false; vm.stopWorkout() }) { Text("Keep") }
                }
            },
            dismissButton = { TextButton(onClick = { askAccidental = false }) { Text("Back") } },
        )
    }
}

/** Card above the weight fields: last weight used, or that plus the increment if the reps were reached last time. */
@Composable
private fun WeightRecommendation(vm: WorkoutViewModel, exerciseIndex: Int, exercise: Exercise) {
    val rec = vm.recommendation(exercise)
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Recommended weight", style = MaterialTheme.typography.labelLarge)
            if (rec == null) {
                Text(
                    "No weight logged yet. Pick one you can do for ${exercise.repsLabel} with good form.",
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${rec.weight} kg",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (vm.canUndoUseAll(exerciseIndex, rec.weight)) {
                    OutlinedButton(onClick = { vm.undoUseAll(exerciseIndex) }) { Text("Undo") }
                } else {
                    FilledTonalButton(onClick = { vm.setAllWeights(exerciseIndex, rec.weight) }) { Text("Use for all sets") }
                }
            }
            Text(
                if (rec.increased) "Reps reached last time at ${rec.lastTop} kg → +${formatKg(exercise.increment)} kg"
                else "Same as last time",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Last time: " + rec.lastWeights.mapNotNull(::weightLabel).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun WeightInputs(vm: WorkoutViewModel, exerciseIndex: Int, exercise: Exercise, weights: List<String>) {
    Text("Weight", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    repeat(exercise.sets) { set ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Set ${set + 1}", Modifier.width(64.dp), style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(
                value = weights.getOrElse(set) { "" },
                onValueChange = { raw -> sanitizeWeight(raw)?.let { vm.setWeight(exerciseIndex, set, it) } },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("0") },
                suffix = { Text("kg") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = if (set == exercise.sets - 1) ImeAction.Done else ImeAction.Next,
                ),
            )
        }
    }
}

/** Toggle: tap when the top of the rep range was hit on every set, so next time's recommendation goes up. */
@Composable
private fun RepsReachedButton(reached: Boolean, exercise: Exercise, onToggle: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().height(52.dp)
    if (reached) {
        Button(
            onClick = onToggle,
            modifier = modifier,
            colors = ButtonDefaults.buttonColors(containerColor = FinishGreen, contentColor = Color.White),
        ) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("Reps reached", fontWeight = FontWeight.Bold)
        }
    } else {
        OutlinedButton(onClick = onToggle, modifier = modifier) { Text("Reps reached") }
    }
    Text(
        if (reached) "Next time's recommendation goes up by ${formatKg(exercise.increment)} kg. Tap again to undo."
        else "Tap if you hit the top of the rep range on every set. Next time's recommendation goes up by ${formatKg(exercise.increment)} kg.",
        Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Accepts digits with at most one decimal separator; returns null to reject the keystroke. */
private fun sanitizeWeight(raw: String): String? {
    val s = raw.replace(',', '.').trim()
    if (s.length > 6) return null
    return if (s.isEmpty() || Regex("""\d*\.?\d*""").matches(s)) s else null
}

/** [gif]: https:// URL or assets path like "gifs/squat.gif". Also used as a preview in the exercise editor. */
@Composable
internal fun ExerciseGif(gif: String?, description: String) {
    val shape = RoundedCornerShape(16.dp)
    val box = Modifier
        .fillMaxWidth()
        .heightIn(max = 300.dp)
        .aspectRatio(4f / 3f)
        .clip(shape)
    if (gif == null) {
        GifPlaceholder(box, "No GIF for this exercise")
        return
    }
    val model = if (gif.startsWith("http://") || gif.startsWith("https://")) gif else "file:///android_asset/$gif"
    SubcomposeAsyncImage(
        model = model,
        contentDescription = description,
        modifier = box.background(Color.White),
        contentScale = ContentScale.Fit,
        loading = { Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() } },
        error = { GifPlaceholder(Modifier.fillMaxSize(), "Couldn't load GIF") },
    )
}

@Composable
private fun GifPlaceholder(modifier: Modifier, label: String) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painterResource(R.drawable.ic_fitness),
                contentDescription = null,
                Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Workout time so far, not counting pauses. Wall-clock based, so it stays right after the app is closed and
 * reopened. While paused it stops and dims.
 */
@Composable
fun ElapsedTimer(session: ActiveSession, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.startedAt, session.pausedMs, session.pausedAt) {
        now = System.currentTimeMillis()
        while (!session.isPaused) {
            delay(1000 - session.elapsedAt(now).mod(1000L))
            now = System.currentTimeMillis()
        }
    }
    Text(
        formatClock(session.elapsedAt(now)),
        modifier,
        style = style,
        color = if (session.isPaused) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else Color.Unspecified,
    )
}
