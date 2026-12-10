# Workout

> Working on the code? Start with `SPEC.md` for an overview of how the app is put together.

Simple Android app: shows today's day and planned workout, walks through the exercises
(sets, reps, GIF, weight per set), times each workout, and keeps a 30-day history.

## Your plan

Everything lives in `app/src/main/assets/workout_plan.json`:

- `schedules`: named weekly schedules (`MONDAY` … `SUNDAY` → workout id; days left out are rest days).
  The plan has "3 days" and "4 days"; switch between them on the home screen.
- `workouts[].exercises[]`: `name`, `sets`, `reps` (free text), optional `rest`, `notes`,
  `gif`, `weighted: false` for bodyweight/timed exercises (hides the weight fields) and
  `optional: true` for the rows you can drop when tired (shown with an "Optional" tag).
- `increment`: kg the recommended weight goes up after you tap "Reps reached" (default 2.5).
- `gif`: an `https://` URL, or drop a file into `app/src/main/assets/gifs/` and write `"gifs/squat.gif"`.

After editing, rebuild and reinstall. History is kept (it is matched to exercises by name).

You can also edit workouts on the phone: the pencil on the home screen lets you add, edit, reorder and delete
exercises. Those edits are saved on the phone and replace this file until you tap **Reset to bundled plan**
in the editor, so edits made here after that won't show up until you reset.

## Build & install

```sh
./gradlew installDebug      # phone connected with USB debugging on
```

The APK ends up in `app/build/outputs/apk/debug/app-debug.apk` if you'd rather copy it over.

### On Windows, step by step

One-time setup:

1. **Java and the Android SDK.** You need a JDK (17 or newer) and the Android SDK. Android Studio installs the SDK to
   `%LOCALAPPDATA%\Android\Sdk`. If the build says *SDK location not found*, create a file `local.properties` in this
   folder containing `sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk` (forward slashes; git ignores this file).
2. **Developer options on the phone** (Samsung): Settings → About phone → Software information → tap
   *Build number* 7 times. Other phones: Settings → About phone → *Build number*.
3. **USB debugging:** Settings → Developer options → turn on *USB debugging*.
4. **Connect the phone by USB.** Unlock it and accept *Allow USB debugging?* (tick *Always allow from this computer*).
   Check that it's seen; your phone should be listed as `device`:

   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices
   ```

   `unauthorized` means the prompt on the phone wasn't accepted yet; nothing listed means try another cable
   (some are charge-only) or set the USB mode to *File transfer*.

Each time you want to install, open PowerShell in this folder and run:

```powershell
.\gradlew.bat installDebug
```

It builds the app and installs it over the old one; *BUILD SUCCESSFUL* means it's on the phone. Your history is kept.

Good to know:

- Debug builds are signed with a key that is unique to each computer. Installing from a different PC fails with
  *INSTALL_FAILED_UPDATE_INCOMPATIBLE*; uninstalling to get around it **deletes your history**, so install from the same PC.
- If you edited workouts in the app, changes to `workout_plan.json` don't show until you tap
  **Reset to bundled plan** in the editor (see "Your plan" above).

## Behaviour notes

- The timer runs from the moment you tap Start and keeps going if the app is closed or killed;
  reopening the app jumps back into the workout.
- Weight fields are pre-filled with what you entered last time for that exercise.
- Tap "Reps reached" when you hit the top of the rep range on every set. Next time, the "Recommended weight"
  card (and the pre-filled fields) go up by that exercise's `increment`; otherwise it recommends last time's weight.
- "Use for all sets" turns into "Undo" so you can put back the weights you had before.
- Back from a workout returns home with a "Resume" card; the ✕ discards the workout.
- Data is stored on the phone only (`history.json` in the app's private storage).

## Exercise GIFs

The GIFs in `app/src/main/assets/gifs/` loop the start and end photos from
[free-exercise-db](https://github.com/yuhonas/free-exercise-db) (public domain). They're bundled, so they work offline.
