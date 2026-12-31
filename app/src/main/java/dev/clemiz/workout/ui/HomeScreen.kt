package dev.clemiz.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.clemiz.workout.R
import dev.clemiz.workout.Screen
import dev.clemiz.workout.WorkoutViewModel
import dev.clemiz.workout.data.Plan
import dev.clemiz.workout.data.PlannedDay
import dev.clemiz.workout.data.Streak
import dev.clemiz.workout.data.findSkipped
import dev.clemiz.workout.data.findStreak
import dev.clemiz.workout.data.milestone
import dev.clemiz.workout.data.nextWorkout
import dev.clemiz.workout.data.Workout
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: WorkoutViewModel, plan: Plan) {
    var today by remember { mutableStateOf(LocalDate.now()) }
    // The app often stays in memory overnight; coming back to it has to show the new day.
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    val todays = plan.workoutFor(today.dayOfWeek, vm.scheduleIndex)
    val active = vm.active
    var confirmStart by remember { mutableStateOf<Workout?>(null) }
    var pickWorkout by remember { mutableStateOf(false) }
    var showStreakInfo by remember { mutableStateOf(false) }

    val skipped = remember(vm.history, plan, vm.scheduleIndex, vm.pastSchedules, today) {
        findSkipped(plan, vm.scheduleIndex, vm.pastSchedules, vm.history, today)
    }
    val streak = remember(vm.history, plan, vm.scheduleIndex, vm.pastSchedules, today) {
        findStreak(plan, vm.scheduleIndex, vm.pastSchedules, vm.history, today)
    }
    val tomorrows = plan.workoutFor(today.plusDays(1).dayOfWeek, vm.scheduleIndex)
    val workedOutToday = vm.history.any {
        Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.systemDefault()).toLocalDate() == today
    }
    // Only suggest a skipped workout if there was no workout today yet and it isn't coming up today or tomorrow anyway.
    val suggestion = if (workedOutToday) null
    else skipped.firstOrNull { it.workout.id != tomorrows?.id && it.workout.id != todays?.id }
    val next = nextWorkout(plan, vm.scheduleIndex, today)
    val phrases = bannerPhrases(
        noSkips = skipped.isEmpty(),
        restDay = todays == null,
        workedOutToday = workedOutToday,
        streak = streak.count,
        next = next,
        today = today,
    )
    val phrase = remember(phrases) { phrases.random() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workout") },
                actions = {
                    IconButton(onClick = { vm.navigate(Screen.Editor) }) {
                        Icon(painterResource(R.drawable.ic_edit), contentDescription = "Edit workouts")
                    }
                    IconButton(onClick = { vm.navigate(Screen.History) }) {
                        Icon(painterResource(R.drawable.ic_history), contentDescription = "History")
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
            Text(
                today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                today.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))

            if (active == null) {
                Banner(streakHeadline(streak, today), suggestion, phrase, today) { confirmStart = it }
                Spacer(Modifier.height(16.dp))
            }

            if (active != null) {
                val w = vm.activeWorkout
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text("In progress", style = MaterialTheme.typography.labelLarge)
                        Text(w?.name.orEmpty(), style = MaterialTheme.typography.headlineSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (active.isPaused) "Paused at " else "Running for ")
                            ElapsedTimer(active, style = MaterialTheme.typography.bodyLarge)
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { vm.navigate(Screen.Workout) }, Modifier.fillMaxWidth()) {
                            Text("Resume workout")
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            StreakCard(streak, onClick = { showStreakInfo = true })
            Spacer(Modifier.height(16.dp))

            TodayCard(
                vm,
                todays,
                startEnabled = active == null,
                onStart = { todays?.let(vm::startWorkout) },
                onSubstitute = { pickWorkout = true },
            )

            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("This week", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(
                    onClick = { vm.navigate(Screen.Schedules) },
                    contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
                ) {
                    Icon(painterResource(R.drawable.ic_edit), contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Edit schedules")
                }
            }
            if (plan.schedules.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    plan.schedules.forEachIndexed { i, sch ->
                        FilterChip(
                            selected = vm.scheduleIndex == i,
                            onClick = { vm.selectSchedule(i) },
                            label = { Text(sch.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Card(Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEachIndexed { i, day ->
                    val w = plan.workoutFor(day, vm.scheduleIndex)
                    val isToday = day == today.dayOfWeek
                    if (i > 0) HorizontalDivider()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = w != null && !isToday && active == null) { confirmStart = w }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                            Modifier.width(56.dp),
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            w?.name ?: "Rest",
                            Modifier.weight(1f),
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (w == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        if (w != null) {
                            Text(
                                "${w.exercises.size} exercises",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Text(
                "Tap another day to do that workout instead.",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    confirmStart?.let { w ->
        AlertDialog(
            onDismissRequest = { confirmStart = null },
            title = { Text("Start ${w.name}?") },
            text = {
                Text(
                    if (todays == null) "This starts the timer for ${w.name}."
                    else "This starts the timer for ${w.name} instead of today's planned workout."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmStart = null; vm.startWorkout(w) }) { Text("Start") }
            },
            dismissButton = { TextButton(onClick = { confirmStart = null }) { Text("Cancel") } },
        )
    }

    if (showStreakInfo) StreakInfo(onDismiss = { showStreakInfo = false })

    if (pickWorkout) {
        AlertDialog(
            onDismissRequest = { pickWorkout = false },
            title = { Text(if (todays == null) "Work out anyway" else "Do a different workout") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        if (todays == null) "Pick a workout to do on this rest day."
                        else "Pick a workout to do instead of ${todays.name}.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    plan.workouts.values.filter { it.id != todays?.id }.forEach { w ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { pickWorkout = false; vm.startWorkout(w) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(w.name, style = MaterialTheme.typography.titleMedium)
                                skipped.firstOrNull { it.workout.id == w.id }?.let {
                                    Text(
                                        "Skipped ${dayLabel(it.day, today)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            Text(
                                "${w.exercises.size} exercises",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickWorkout = false }) { Text("Cancel") } },
        )
    }
}

/** "yesterday", "tomorrow", or the weekday ("Friday"). */
private fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today.minusDays(1) -> "yesterday"
    today.plusDays(1) -> "tomorrow"
    else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
}

/** The banner's lines when there's nothing to suggest; one is picked at random each time Home opens. */
private fun bannerPhrases(
    noSkips: Boolean,
    restDay: Boolean,
    workedOutToday: Boolean,
    streak: Int,
    next: PlannedDay?,
    today: LocalDate,
): List<String> = buildList {
    add("Looking good! Have a nice day")
    if (noSkips) add("No workouts skipped recently, well done!")
    if (streak > 0) add("You currently have a streak of $streak, keep it up")
    if (restDay) {
        add("Have a nice rest day")
        add("Muscles grow on rest days. Technically you're working out right now.")
    } else if (!workedOutToday) {
        add("The dumbbells won't lift themselves.")
    }
    next?.let {
        val day = if (it.day == today.plusDays(1)) "tomorrow" else it.day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        add("See you on ${it.workout.name} ($day)")
    }
}

/** What the banner has to say about the streak before anything else: none yet, frozen, or a milestone. */
private fun streakHeadline(streak: Streak, today: LocalDate): String? {
    if (streak.count == 0) return "Finish a workout to start a streak"
    streak.saveOn?.let {
        val day = when (it) {
            today -> "today"
            today.plusDays(1) -> "tomorrow"
            else -> "on ${dayLabel(it, today)}"
        }
        return "Your streak is frozen, work out $day to save your streak!"
    }
    return streak.milestone(today)?.let { "Your streak has reached $it, amazing!" }
}

/** Shows the streak [headline] and/or suggests a skipped workout; a rotating phrase when there's neither. */
@Composable
private fun Banner(
    headline: String?,
    suggestion: PlannedDay?,
    phrase: String,
    today: LocalDate,
    onStart: (Workout) -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            if (headline != null || suggestion == null) {
                Text(headline ?: phrase, style = MaterialTheme.typography.bodyLarge)
            }
            if (suggestion == null) return@Column
            if (headline != null) Spacer(Modifier.height(12.dp))
            Text("Catch up?", style = MaterialTheme.typography.labelLarge)
            Text(
                "You skipped ${suggestion.workout.name} ${dayLabel(suggestion.day, today).let { if (it == "yesterday") it else "on $it" }}.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(12.dp))
            // Filled (a tonal button disappears into this card) with a play icon, like "Start workout".
            Button(
                onClick = { onStart(suggestion.workout) },
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(painterResource(R.drawable.ic_play), contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Do it today")
            }
        }
    }
}

/** The streak's number and a flame: blue when it needs nothing more today, gray when it does (or there is none). */
@Composable
private fun StreakCard(streak: Streak, onClick: () -> Unit) {
    val state = when {
        streak.count == 0 -> "not started"
        streak.isFrozen -> "frozen"
        streak.renewed -> "renewed"
        else -> "not renewed yet"
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        // The whole card opens the explanation; the title alone would be a small target.
        Row(
            Modifier
                .clickable(onClickLabel = "Explain streaks", onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Your streak", style = MaterialTheme.typography.labelLarge)
                Text(
                    "${streak.count}",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            val color = if (streak.renewed) StreakBlue else StreakGray
            Box(
                Modifier.size(48.dp).background(color.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_flame), contentDescription = state, Modifier.size(28.dp), tint = color)
            }
        }
    }
}

/** The rules of [dev.clemiz.workout.data.findStreak] in plain words. */
@Composable
private fun StreakInfo(onDismiss: () -> Unit) {
    @Composable
    fun Section(title: String, text: String) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your streak") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Section(
                    "What is a streak?",
                    "It counts the days you work out while keeping up with your plan. Your first saved workout starts " +
                        "it, and every day with a workout adds 1, extra workouts on rest days too. The flame is blue " +
                        "when you're done for today, and gray when a workout is still open or the streak is frozen.",
                )
                Spacer(Modifier.height(16.dp))
                Section(
                    "When does it freeze?",
                    "When you miss a planned workout. To save your streak, work out the day after, or on your next " +
                        "planned day.",
                )
                Spacer(Modifier.height(16.dp))
                Section(
                    "When does it expire?",
                    "When it's frozen and you miss your next planned workout too. It goes back to 0, and your next " +
                        "workout starts a new one.",
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}

@Composable
private fun TodayCard(
    vm: WorkoutViewModel,
    workout: Workout?,
    startEnabled: Boolean,
    onStart: () -> Unit,
    onSubstitute: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("Today's workout", style = MaterialTheme.typography.labelLarge)
            if (workout == null) {
                Text("Rest day", style = MaterialTheme.typography.headlineMedium)
                Text("Nothing planned today. Recover well.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                // Filled with a play icon (a text button shows only an indented label on this card).
                Button(
                    onClick = onSubstitute,
                    enabled = startEnabled,
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Work out anyway")
                }
                return@Column
            }
            Text(workout.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            vm.lastSessionOf(workout.id)?.let { last ->
                Text(
                    "Last time: ${daysAgo(last.startedAt)}, ${formatDuration(last.durationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(12.dp))
            workout.exercises.forEach { ex ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text(
                        if (ex.optional) "${ex.name} (optional)" else ex.name,
                        Modifier.weight(1f).padding(end = 8.dp),
                        color = if (ex.optional) LocalContentColor.current.copy(alpha = 0.7f) else LocalContentColor.current,
                    )
                    Text("${ex.sets} × ${ex.reps}", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = onStart, enabled = startEnabled, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(painterResource(R.drawable.ic_play), contentDescription = null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Start workout", style = MaterialTheme.typography.titleMedium)
            }
            TextButton(onClick = onSubstitute, enabled = startEnabled, modifier = Modifier.fillMaxWidth()) {
                Text("Do a different workout")
            }
        }
    }
}
