# Workout

> Working on the code? Start with `SPEC.md` for an overview of how the app is put together.

Simple Android app: shows today's day and planned workout, walks through the exercises
(sets, reps, GIF, weight per set), times each workout, and keeps a 30-day history.

## Your plan

Everything lives in `app/src/main/assets/workout_plan.json`:

- `schedules`: named weekly schedules (`MONDAY` … `SUNDAY` → workout id; days left out are rest days).
  The plan has "3 days" and "4 days"; switch between them on the home screen, or add your own there.
- `workouts[].exercises[]`: `name`, `sets`, `reps` (free text), optional `rest`, `notes`,
  `gif`, `weighted: false` for bodyweight/timed exercises (hides the weight fields) and
  `optional: true` for the rows you can drop when tired (shown with an "Optional" tag).
- `increment`: kg the recommended weight goes up after you tap "Reps reached" (default 2.5).
- `gif`: an `https://` URL, or drop a file into `app/src/main/assets/gifs/` and write `"gifs/squat.gif"`.

After editing, rebuild and reinstall. History is kept (it is matched to exercises by name).

You can also edit workouts on the phone: the pencil on the home screen lets you add, edit, reorder and delete
exercises. **Edit schedules** next to "This week" lets you pick the workout (or rest) for each weekday, and add, rename
and delete schedules. Those edits are saved on the phone and replace this file until you tap **Reset to bundled plan**
in the workout editor, so edits made here after that won't show up until you reset.

**Add workout** in the same editor makes a workout of your own: give it a name, then add its exercises (it is saved with
the first one). Start it from the home screen with "Do a different workout" or "Work out anyway". Open a workout in the
editor to rename or delete it; one that is still in the weekly plan can't be deleted. A reset removes your own workouts
too, but keeps your history.

## Build & install

```powershell
.\gradlew installDebug      # phone connected by USB with USB debugging on
```

The APK ends up in `app/build/outputs/apk/debug/app-debug.apk` if you'd rather copy it over.

If it fails:

- *SDK location not found*: create `local.properties` in this folder with
  `sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk` (git ignores it).
- *INSTALL_FAILED_UPDATE_INCOMPATIBLE*: the app on the phone was signed by another computer's debug key.
  Uninstalling fixes it but **deletes your history**; back up `files/history.json` first
  (`adb exec-out run-as dev.clemiz.workout cat files/history.json > history.json`).
- If you edited workouts or schedules in the app, changes to `workout_plan.json` only show after **Reset to bundled plan**.

## Behaviour notes

- The timer runs from the moment you tap Start and keeps going if the app is closed or killed;
  reopening the app jumps back into the workout. The pause button next to the timer stops it (e.g. for a
  break); paused time doesn't count towards the workout's duration.
- Weight fields are pre-filled with what you entered last time for that exercise.
- Tap "Reps reached" when you hit the top of the rep range on every set. Next time, the "Recommended weight"
  card (and the pre-filled fields) go up by that exercise's `increment`; otherwise it recommends last time's weight.
- "Use for all sets" turns into "Undo" so you can put back the weights you had before.
- Back from a workout returns home with a "Resume" card; the ✕ discards the workout.
- The stop button (■, next to pause) ends a workout early and saves what you did. If most of it isn't done
  yet (exercises you haven't edited or moved past), it asks whether you started it by accident: Delete or Keep.
- "Do a different workout" on today's card (or "Work out anyway" on a rest day) lets you swap in another workout.
- The banner at the top suggests a workout you skipped in the last week, unless you already worked out today
  or it's coming up today or tomorrow anyway. Otherwise it shows a rotating message.
- The card under it is your streak: it goes up by 1 every day you work out, also on rest days. A blue flame means
  you're done for today, a gray one that a workout is still open. Miss a planned one and the streak freezes; work out
  the next day or on the next planned day to save it, otherwise it goes back to 0. Only saved workouts count. Tap the
  card for the rules. Changing your weekly plan counts from that day on; the days before keep the plan they had.
- Data is stored on the phone only (`history.json` in the app's private storage).

## Exercise GIFs

The GIFs in `app/src/main/assets/gifs/` loop the start and end photos from
[free-exercise-db](https://github.com/yuhonas/free-exercise-db) (public domain). They're bundled, so they work offline.
