# Workout

Simple Android app: shows today's day and planned workout, walks through the exercises
(sets, reps, GIF, weight per set), times each workout, and keeps a 30-day history.

## Your plan

Everything lives in `app/src/main/assets/workout_plan.json`:

- `schedules`: named weekly schedules (`MONDAY` … `SUNDAY` → workout id; days left out are rest days).
  The plan has "3 days" and "4 days"; switch between them on the home screen.
- `workouts[].exercises[]`: `name`, `sets`, `reps` (free text), optional `rest`, `notes`,
  `gif`, `weighted: false` for bodyweight/timed exercises (hides the weight fields) and
  `optional: true` for the rows you can drop when tired (shown with an "Optional" tag).
- `gif`: an `https://` URL, or drop a file into `app/src/main/assets/gifs/` and write `"gifs/squat.gif"`.

After editing, rebuild and reinstall. History is kept (it is matched to exercises by name).

## Build & install

```sh
./gradlew installDebug      # phone connected with USB debugging on
```

The APK ends up in `app/build/outputs/apk/debug/app-debug.apk` if you'd rather copy it over.

## Behaviour notes

- The timer runs from the moment you tap Start and keeps going if the app is closed or killed;
  reopening the app jumps back into the workout.
- Weight fields are pre-filled with what you entered last time for that exercise.
- Back from a workout returns home with a "Resume" card; the ✕ discards the workout.
- Data is stored on the phone only (`history.json` in the app's private storage).

## Exercise GIFs

The GIFs in `app/src/main/assets/gifs/` loop the start and end photos from
[free-exercise-db](https://github.com/yuhonas/free-exercise-db) (public domain). They're bundled, so they work offline.
