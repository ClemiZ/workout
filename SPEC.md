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
- Build: `./gradlew assembleDebug` / `./gradlew installDebug`. There are no tests yet.

## Code map

| File | Role |
|---|---|
| `app/src/main/assets/workout_plan.json` | The plan: schedules, workouts, exercises. Edited by hand. |
| `app/src/main/assets/gifs/` | Bundled exercise GIFs (public domain, free-exercise-db). |
| `data/Plan.kt` | `Exercise`, `Workout`, `Schedule`, `Plan` models and `PlanLoader` (JSON → models, with readable errors). |
| `data/Store.kt` | `ExerciseLog`, `SessionLog`, `ActiveSession` and `Store` (JSON persistence via `AtomicFile`). |
| `data/Progression.kt` | Weight recommendation logic: `recommend()`, `addKg()`, `formatKg()`. |
| `WorkoutViewModel.kt` | All app state and actions; `Screen` sealed interface for navigation. |
| `WorkoutApp.kt` | Application class; registers Coil's GIF decoder. |
| `MainActivity.kt` | Hosts `AppRoot` inside `WorkoutTheme`. |
| `ui/AppRoot.kt` | Switches on `vm.screen`; shows a plan error screen if the JSON fails to load. |
| `ui/HomeScreen.kt` | Today's workout card, Resume card, week overview, schedule switcher, start any workout. |
| `ui/WorkoutScreen.kt` | The active workout: one exercise per page, timer, recommendation, weights, Reps reached. |
| `ui/HistoryScreen.kt` | Last-30-days list and the session detail screen (also shown right after finishing). |
| `ui/Format.kt` | Clock, duration, date and weight formatting. |
| `ui/Theme.kt` | Material theme (dynamic colour on Android 12+), `FinishGreen`. |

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
- Keys starting with `_` (like `_help`) are ignored.

## Navigation

`Screen` in `WorkoutViewModel.kt`: `Home`, `Workout`, `History`, `Detail(startedAt, justFinished)`.
No navigation library; `AppRoot` renders by `vm.screen`, and system back calls `vm.back()`:
Workout → Home (session keeps running, Home shows Resume), History → Home,
Detail → History (or Home if `justFinished`), Home → closes the app.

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
     With no history it prompts the user to pick a starting weight.
   - Per-set weight fields (kg, decimal, comma accepted, max 6 characters).
   - **Reps reached** toggle: tap when the top of the rep range was hit on every set. Tap again to undo.
     It is saved with the exercise when the workout is finished.
4. **Finish** (`finishWorkout`): appends a `SessionLog` to history, clears the active session, opens Detail.
   **Discard** (✕ with a confirmation) clears the active session without saving.

## Persistence

All files are in the app's private `filesDir`, written atomically on a single IO thread (`limitedParallelism(1)`).

- `history.json`: array of `SessionLog { startedAt, durationMs, workoutId, workoutName, exercises[] }`, where each
  `ExerciseLog` is `{ name, reps, weights: [string per set, "" = blank], repsReached: bool }`. Non-weighted exercises
  store empty `weights` and `repsReached: false`. All sessions are kept; the History screen shows the last 30 days.
- `active_session.json`: `{ workoutId, startedAt, index, weights: [[string]], repsReached: [bool] }`, deleted when the
  workout ends.
- Older files without `repsReached` load as `false`. Keep new fields optional with defaults so existing data loads.

## Conventions

- Weights are kept as the strings the user typed; parse with `BigDecimal` (see `Progression.kt`) to avoid
  float artefacts (`40 + 2.5 = "42.5"`, not `42.50000001`).
- History is linked to plan exercises **by name**; renaming an exercise in the plan loses its history and recommendation.
- State lives in the ViewModel as Compose `mutableStateOf`; screens take the `WorkoutViewModel` directly.
- UI text is English; units are kg only.
