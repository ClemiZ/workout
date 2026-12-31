# Workout app: spec

An overview for anyone (human or agent) picking up this project. Keep it current when behaviour changes.
For user-facing setup and plan editing, see `README.md`.

## What it is

A single-user, offline Android app (Kotlin + Jetpack Compose, Material 3) for following a fixed weekly
workout plan. It shows today's workout, walks through the exercises one at a time with a GIF, sets/reps
and per-set weight fields, times the session, recommends weights based on last time, and keeps a 30-day history.
There is no backend, account, or network use except loading GIFs from `https://` URLs.

- Package / applicationId: `dev.clemiz.workout`
- minSdk 26, targetSdk 36, compileSdk 37, Java 17
- Libraries: Compose BOM, Material 3, lifecycle-viewmodel-compose, Coil 3 (+ gif, okhttp)
- Build: `./gradlew assembleDebug` / `./gradlew installDebug`. Unit tests for the plan logic: `./gradlew testDebugUnitTest`.

## Code map

| File | Role |
|---|---|
| `app/src/main/assets/workout_plan.json` | The plan: schedules, workouts, exercises. Edited by hand. |
| `app/src/main/assets/gifs/` | Bundled exercise GIFs (public domain, free-exercise-db). |
| `data/Plan.kt` | `Exercise`, `Workout`, `Schedule`, `Plan` models and `PlanLoader` (JSON ↔ models with readable errors; loads the in-app edited copy if there is one, `save`, `reset`). |
| `data/WorkoutEdits.kt` | Rules for workouts made in the app: `newWorkoutId`, `isWorkoutNameValid`, `canDeleteWorkout`, `usesOfWorkout`. Tested in `app/src/test`. |
| `data/Store.kt` | `ExerciseLog`, `SessionLog`, `ActiveSession` and `Store` (JSON persistence via `AtomicFile`). |
| `data/Progression.kt` | Weight recommendation logic: `recommend()`, `addKg()`, `formatKg()`. |
| `WorkoutViewModel.kt` | All app state and actions; `Screen` sealed interface for navigation. |
| `WorkoutApp.kt` | Application class; registers Coil's GIF decoder. |
| `MainActivity.kt` | Hosts `AppRoot` inside `WorkoutTheme`. |
| `ui/AppRoot.kt` | Switches on `vm.screen`; shows a plan error screen if the JSON fails to load. |
| `ui/HomeScreen.kt` | Banner (streak news, skipped-workout suggestion or a rotating phrase), streak card with an explanation popup, today's workout card with "Do a different workout" / "Work out anyway", Resume card, week overview, schedule switcher (chips, hidden with one schedule), start any workout. |
| `data/Schedules.kt` | `PastSchedule` (the days planned before the current ones; `plannedOn`, saving and loading) and `ScheduleState` (select, add, edit, delete, reset). Tested in `app/src/test`. |
| `data/Skipped.kt` | `findSkipped` (planned workouts from the last 7 days that weren't done) and `nextWorkout`. Tested in `app/src/test`. |
| `data/Streak.kt` | `findStreak` (count, renewed, frozen) and `milestone`. Tested in `app/src/test`. |
| `ui/WorkoutScreen.kt` | The active workout: one exercise per page, timer, recommendation, weights, Reps reached. |
| `ui/HistoryScreen.kt` | Last-30-days list and the session detail screen (also shown right after finishing). |
| `ui/EditorScreen.kt` | Workout editor: workout list (add), one workout's exercises (reorder/delete/add; rename or delete the workout), exercise form, GIF picker. |
| `ui/ScheduleScreen.kt` | Weekly schedules: the list (add, delete) and the form for one (name, a workout or rest per weekday). |
| `ui/Format.kt` | Clock, duration, date and weight formatting. |
| `ui/Theme.kt` | Material theme (dynamic colour on Android 12+), `FinishGreen`, `StreakBlue`, `StreakGray`. |

(Kotlin paths are relative to `app/src/main/java/dev/clemiz/workout/`.)

## Plan file (`workout_plan.json`)

- `schedules[]`: `{ name, days: { MONDAY…SUNDAY → workout id } }`. Missing days are rest days. The user
  picks the active schedule on the home screen (stored in SharedPreferences `settings` → `schedule`).
  A single legacy `schedule` object is also accepted.
- `workouts[]`: `{ id, name, exercises[] }`.
- Exercise fields: `name` (required, also the key that links history to the exercise), `sets` (default 3,
  clamped 1-20), `reps` (free text such as `"8-12"`, `"30-45 sec"`), `rest`, `notes`, `gif` (`https://` URL
  or `gifs/x.gif` asset path), `weighted` (default `true`; `false` hides weights, the recommendation and Reps reached),
  `optional` (default `false`; shows an "Optional" chip), `increment` (kg, default `2.5`; added to the
  recommended weight after Reps reached).
- Keys starting with `_` (like `_help`) are ignored. Every workout needs at least one exercise.

### In-app editing

The pencil on Home opens the workout editor (`Editor` → `EditWorkout(id)` → `EditExercise(id, index | null)`).
Exercises can be added, edited, moved up/down and deleted (the last one can't be). Whole workouts can be added
(**Add workout** in the list), renamed and deleted (top bar of the workout). The first edit copies the
whole plan (workouts and schedules) to `filesDir/workout_plan.json`, which `PlanLoader` then uses instead of the asset.
**Reset to bundled plan** deletes the copy. While the copy exists, hand edits to the asset
have no effect: the editor shows a note when the asset's hash differs from the one saved at the first edit
(SharedPreferences `settings` → `bundledPlanHash`). If the copy can't be parsed, the plan error screen offers the reset.
Editing is blocked while a workout is in progress, because `ActiveSession` stores weights by exercise position.
Renaming an exercise warns that history is matched by name.

**Edit schedules** next to "This week" opens the schedules (`Schedules` → `EditSchedule(index | null)`), saved in the same
copy and blocked during a workout too. The form offers every workout of the plan for each weekday; one workout can be on
several days. A schedule needs a name no other one has and at least one workout. The last schedule can't be deleted. A
new schedule isn't used until it is picked on Home. Deleting the one in use switches to the first one left; a reset goes
to the bundled schedule with the same name, else to the one at the same position (or the last).

- **New workout**: after its name is entered it is only a draft in memory (`newWorkout` in the ViewModel), because
  `PlanLoader` rejects a plan with an empty workout. Saving its first exercise puts it in the plan and on disk; going
  back before that, or the app being killed, drops it. After that it's a workout like any other.
- **Ids** of new workouts are `custom_<time created>` and never one that the plan or `history.json` already has, since
  the id links history to the workout: a new "Legs" doesn't take over the history of a deleted one.
- **Names** can't be blank or the same as another workout's (ignoring case and spaces around it), at most 30 characters.
  Renaming keeps the id, so the workout keeps its history; past sessions show the name they were saved with.
- **Deleting** is refused while any schedule uses the workout (the dialog lists where), because `PlanLoader` rejects a
  schedule that points to a missing workout, and for the last workout. Its sessions stay in the history.

## Navigation

`Screen` in `WorkoutViewModel.kt`: `Home`, `Workout`, `History`, `Detail(startedAt, justFinished)`, `Editor`,
`EditWorkout(workoutId)`, `EditExercise(workoutId, index)`, `Schedules`, `EditSchedule(index)`.
No navigation library; `AppRoot` renders by `vm.screen`, and system back calls `vm.back()`:
Workout → Home (session keeps running, Home shows Resume), History → Home,
Detail → History (or Home if `justFinished`), Editor → Home, EditWorkout → Editor (drops a new workout without exercises),
EditExercise → EditWorkout (unsaved form changes are dropped), Schedules → Home,
EditSchedule → Schedules (unsaved form changes are dropped), Home → closes the app.

## Home banner and substituting

- **Substitute**: "Do a different workout" on today's card ("Work out anyway" on a rest day) opens a picker of
  the plan's other workouts; skipped ones are marked. Tapping one starts it.
- **Skipped** (`findSkipped`): each planned day of the last 7 days (today not included, nothing before the first
  logged session) needs a session of its workout. A session counts for the latest open planned day of that workout
  on or before it (making up a skip, also today), else for the earliest later one (done early / swapped days).
  Which days were planned comes from the schedule of that time (`pastSchedules`, see "Streak").
- **Banner** (hidden while a workout is in progress): first the streak line, if there is one (`streakHeadline`, see
  below). Then, if no workout was logged today yet, suggests the most
  recent skipped workout ("Do it today") unless it's also today's or tomorrow's workout.
  With neither, it shows one phrase picked at random from
  `bannerPhrases` each time Home opens (some only on rest days, with no skips, or naming the next workout).

## Streak

Worked out from `history.json` each time (`findStreak`); no counter is stored. So only saved workouts count (Finish, or
Stop → keep), and deleting one from the history takes it out of the streak again.

- Every day with a workout adds 1 (at most once a day), planned or extra; the first one starts the streak. Which workout
  doesn't matter ("Do a different workout" counts). Doing a workout early on a rest day doesn't cover its planned day.
- A planned day without a workout **freezes** the streak from the next day on. A workout on the day after the miss, or
  on the next planned day, saves it; otherwise it is back to 0 the day after that planned day. An extra workout in
  between adds 1 but doesn't save it.
- **Card** under the banner ("Your streak"): the count, and a flame (`ic_flame`) that is blue if the streak needs nothing more
  today (workout done, or a rest day), gray if today's workout is still open, the streak is frozen, or there is none.
  Tapping the card explains the rules (`StreakInfo`); keep that text in step with `findStreak`.
- **Banner lines**: "Finish a workout to start a streak" at 0, "Your streak is frozen, work out today/tomorrow/on … to
  save your streak!" and milestones always show; "You currently have a streak of N" is one of the rotating phrases.
- **Milestones** go by how long the streak has lasted, not by its count: 7 days, 1-11 months, then every year. One shows
  from the day it is reached until the end of the next workout day.
- **Past days keep the schedule they had**: when the planned days change (switching, editing or deleting the schedule in
  use, resetting the plan), `ScheduleState` adds the old days with the date to `pastSchedules`. More changes on the same
  day add nothing, as the days before it are already covered. All schedule changes have to go through `ScheduleState`.
  Changing the days of the schedule in use by hand in `workout_plan.json` isn't noticed, so it does change how the days
  since the last change are judged.

## Workout flow

1. **Start** (`startWorkout`): creates an `ActiveSession` (start time, exercise index, weights, repsReached).
   Weighted sets are pre-filled from the last logged session of that exercise (matched by name). If Reps reached
   was set last time, each pre-filled weight is increased by the exercise's `increment`.
2. **During**: one exercise per page with Previous/Next; the last page has Finish. The screen stays on.
   The timer is wall-clock based (`startedAt`), so it is right after the app is killed and reopened.
   The pause button next to it (`togglePause`) stops the timer: `pausedAt` marks when the current pause began
   and `pausedMs` sums finished pauses; elapsed = (`pausedAt` or now) − `startedAt` − `pausedMs`. Paused time is
   left out of the saved duration. Home shows "Paused at" instead of "Running for".
   Every change is written to `active_session.json` immediately; on launch, a saved session reopens the
   Workout screen (dropped if its workout id no longer exists in the plan).
3. **Weighted exercises** show, top to bottom:
   - **Recommended weight** card: the heaviest weight from the last session that logged weights for this exercise;
     if Reps reached was tapped in that session, that weight + `increment`. It shows why ("Same as last time" or
     "Reps reached last time at X kg → +Y kg"), last time's per-set weights, and a **Use for all sets** button.
     After tapping it, the button becomes **Undo** (restores the weights from before) for as long as every set still
     holds the recommended weight. The pre-tap weights are kept in memory only (`weightsBeforeUseAll`).
     With no history it prompts the user to pick a starting weight.
   - Per-set weight fields (kg, decimal, comma accepted, max 6 characters).
   - **Reps reached** toggle: tap when the top of the rep range was hit on every set. Tap again to undo.
     It is saved with the exercise when the workout is finished.
4. **Finish** (`finishWorkout`): appends a `SessionLog` to history, clears the active session, opens Detail.
   **Discard** (✕ with a confirmation) clears the active session without saving.
   **Stop** (■ next to pause) ends the workout early. An exercise counts as done (`ActiveSession.isDone`) if it
   was touched (`touched[]`: weight edited, "Use for all sets" or "Reps reached" tapped) or moved past
   (index < `furthest`, the furthest page reached); pre-filled weights alone don't count. If more than half of
   the non-optional weighted exercises (all non-optional ones if none are weighted) aren't done
   (`looksAccidental`), it asks "Started by accident?" with Delete (discard) / Keep (save) / Back; otherwise it
   asks "End workout now?". Saving (`stopWorkout`) works like Finish, but exercises not done are logged
   without weights so the pre-fill doesn't count as lifted.

## Persistence

All files are in the app's private `filesDir`, written atomically on a single IO thread (`limitedParallelism(1)`).

- `history.json`: array of `SessionLog { startedAt, durationMs, workoutId, workoutName, exercises[] }`, where each
  `ExerciseLog` is `{ name, reps, weights: [string per set, "" = blank], repsReached: bool }`. Non-weighted exercises
  store empty `weights` and `repsReached: false`. All sessions are kept; the History screen shows the last 30 days.
- `active_session.json`: `{ workoutId, startedAt, index, weights: [[string]], repsReached: [bool] }`, deleted when the
  workout ends.
- `workout_plan.json`: the in-app edited plan, same format as the asset (see "In-app editing").
- SharedPreferences `settings`: `schedule` (index of the one in use), `pastSchedules` (`until:DAY=workoutId;DAY=…,…`,
  oldest first, ids URL-encoded) and `bundledPlanHash`. Older versions saved `pastSchedules` as `until:index,…`; that is
  converted at the first start, before the schedules can change. Unreadable parts count as nothing planned.
- Older files without `repsReached` load as `false`. Keep new fields optional with defaults so existing data loads.

## Conventions

- Weights are kept as the strings the user typed; parse with `BigDecimal` (see `Progression.kt`) to avoid
  float artefacts (`40 + 2.5 = "42.5"`, not `42.50000001`).
- History is linked to plan exercises **by name**; renaming an exercise in the plan loses its history and recommendation.
- State lives in the ViewModel as Compose `mutableStateOf`; screens take the `WorkoutViewModel` directly.
- UI text is English; units are kg only.
