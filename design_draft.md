# MellowClock: Gentle-Fade Alarm Clock for iOS and Android

*   **Author:** Yogesh
*   **Status:** Draft
*   **Date:** 2026-11-28

--------------------------------------------------------------------------------

## Overview

MellowClock is a free alarm clock app with two separate native codebases: an iOS app (Swift, SwiftUI) and an Android app (Kotlin, Jetpack Compose). Version 1 does one thing: it wakes the user with a sound that starts quietly at the alarm time and rises to full volume over 24 seconds.

*   **iOS (26.1 and later).** Alarms are scheduled through Apple's AlarmKit, so they ring like the built-in Clock app, including in silent mode and Focus. AlarmKit gives apps no volume control, so the fade is built into each 30-second sound file: 24 seconds rising, then about 6 seconds at full volume. AlarmKit loops the file until the user dismisses it.
*   **Android (13 / API 33 and later).** Alarms are scheduled with `AlarmManager.setAlarmClock()`. A foreground service plays an un-faded, loopable version of the sound and raises the player's own volume over 24 seconds with `VolumeShaper`, then holds at full volume. The app never changes the user's alarm-volume setting.

The app ships four nature sounds (birds, ocean waves, flowing water, chimes). Users can import their own audio, which the app copies into its own storage and processes on the device into the same format. The alarm can only be dismissed (no snooze). It stops by itself after 3 minutes, and it does not vibrate.

If an alarm's sound file is missing or damaged, the app plays no alarm sound and shows an error on screen.

## The Problem

The iOS Clock app plays alarms at full ringer volume from the first second. For many people this abrupt start is jarring. iOS's own gentler option (the Sleep schedule's wake-up sounds) cannot use custom sounds and offers no control.

Third-party apps on iOS could not ring like a real alarm until iOS 26 added AlarmKit. AlarmKit plays at the ringer volume and does not let an app change the volume while it plays. So a fade has to be built into the sound itself.

**Proposed solution:** an alarm-only app that:
*   starts every alarm quietly at the set time and reaches full volume 24 seconds later, using a fade built into the file (iOS) or a live player-volume ramp (Android);
*   follows one shared Fade Spec, so the first 24 seconds sound the same on both platforms;
*   ships curated nature sounds and lets users bring their own, processed into the same fade.

## Goals

*   **G1. On-time alarms.** Each alarm starts within 2 seconds of the set time, through the platform alarm mechanism (AlarmKit on iOS; `setAlarmClock()` plus a full-screen alarm screen on Android).
*   **G2. The fade.** From the alarm time, the sound rises from 24 dB below peak to peak over 24 seconds, following the Fade Spec curve within ±1 dB per 1-second window. After that:
    *   iOS: about 6 seconds at peak, then the file loops (the fade restarts from quiet each loop).
    *   Android: holds at peak.
*   **G3. Dismiss and auto-stop.** The user can dismiss the alarm. No snooze. The alarm stops by itself after 3 minutes without dismissal. No vibration.
*   **G4. Bundled sounds.** Birds, ocean waves, flowing water and chimes, normalised to one loudness target.
*   **G5. Imported sounds.** Users can import audio through the Files app (iOS) or the system document picker (Android). The app copies the file in, processes it on the device, and either accepts it or rejects it with a reason and a next step.
*   **G6. Missing-file rule.** If an alarm's sound is absent or damaged, no alarm sound plays and the user sees an on-screen error naming the alarm and the sound. A file that simply cannot be read yet (before the first unlock after a reboot) is not treated as missing.
*   **G7. Safe deletion.** Deleting a sound that alarms use asks for confirmation, turns those alarms off (blocked state), and only then deletes the file.
*   **G8. Alarm rules.**
    *   Repeat: "once" or any set of weekdays. A one-time alarm turns itself off after it rings.
    *   Optional label, up to 40 characters.
    *   At most 50 alarms.
    *   No two enabled alarms at the same time on the same day.
    *   Alarms follow local wall-clock time across daylight saving changes and time-zone changes. A time inside the skipped spring hour rings at the first valid minute after it; a time inside the repeated autumn hour rings once, at the first occurrence.
*   **G9. Same behaviour where it matters.** Both apps meet a written parity contract (sound list, start time, fade curve over the first 24 s, loudness target, dismiss-only, auto-stop, no vibration, alarm rules, import rules, missing-file rule). Each item has a test.
*   **G10. Honest claims.** The app describes "gentle" as a less abrupt start. It makes no claims about alertness or health.

## Non-Goals

*   A loud backup alarm, failsafe, or any handling of oversleeping.
*   Snooze.
*   Vibration.
*   Fades longer than 24 seconds, or a user-adjustable fade length.
*   Playing a substitute sound when an alarm's sound file is missing.
*   Sleep sounds, sleep tracking, smart wake windows, breathing content.
*   iOS before 26.1, Android before 13, or any background-audio fallback.
*   Importing DRM-protected or streaming tracks (Apple Music, Spotify, YouTube Music).
*   Changing the user's system alarm or ringer volume.
*   Identical loudness on both platforms (the peak depends on each phone's volume setting).
*   Ads, analytics or any third-party SDK in v1.
*   Marketing positioning and success metrics (out of scope for this design, author decision).
*   A shared cross-platform codebase (author decision: two separate native codebases).

## Open Questions

*   **Q1 (Spike 0): Does AlarmKit loop a 30-second custom sound until dismissed on iOS 26.1+?** Forum reports say yes from 26.1. If not, the iOS concept needs revising before more work.
*   **Q2 (Spike 0): What does AlarmKit play if the named sound file is missing, empty or damaged when the alarm fires?** If it plays the system default sound, the missing-file rule (G6) cannot be met when the file is lost while the app is not running. This becomes a known iOS exception.
*   **Q3 (Spike 0): Can an AlarmKit alarm stop itself after 3 minutes, and can its vibration be turned off?** If not, each becomes a known iOS exception to G3.
*   **Q4 (Spike 0): Can AlarmKit read a sound file before the first unlock after a reboot, and under which iOS file protection setting?**
*   **Q5 (Spike 0): Does AlarmKit accept a file of exactly 30.0 s, and in which formats (LPCM `.wav`, `.caf`)?**
*   **Q6 (Spike 0): Do AlarmKit alarms survive an app update, a backup restore to a new iPhone, and "Offload Unused Apps"?**
*   **Q7 (Spike 0): When a weekly AlarmKit alarm falls in a skipped or repeated daylight-saving hour, when does it ring?** It should match the app's rule (first valid minute after a skipped hour; earlier instant in a repeated hour).
*   **Q8 (Spike 0): Is the `systemExempted` foreground service type allowed for an app holding `USE_EXACT_ALARM` on Android 14+?**

## Critical User Journeys (CUJs)

### CUJ 1: Wake up to a bundled sound

*   **Given**: The user has an enabled weekday alarm at 7:00 with "Birds". The phone is locked and in silent mode (iOS) or Doze (Android).
*   **When**: The clock reaches 7:00.
*   **Then**: The birds sound starts quietly at 7:00 and reaches full volume at about 7:00:24. On iOS the file loops; on Android it holds at full volume. There is no vibration. The user taps Dismiss and the sound stops. The alarm stays enabled for the next weekday.

### CUJ 2: Nobody dismisses the alarm

*   **Given**: An alarm is ringing.
*   **When**: 3 minutes pass with no dismissal.
*   **Then**: The alarm stops. A one-time alarm turns itself off. A repeating alarm stays scheduled for its next day.

### CUJ 3: Import a custom sound

*   **Given**: The user has an audio file in the Files app or on the phone.
*   **When**: The user picks it in MellowClock's import screen.
*   **Then**: The app copies and processes the file. On success, the sound appears in the sound list with a preview, and the user can pick it for an alarm. On failure (DRM, unreadable, silent, too short to use), the app shows the reason and suggests a next step. Nothing is saved.

### CUJ 4: Delete a sound that alarms use

*   **Given**: The imported sound "MyTrack" is used by two alarms.
*   **When**: The user deletes "MyTrack".
*   **Then**: The app says "This sound is used by 2 alarms. They will be turned off." On confirmation it turns both alarms off (blocked), cancels them with the system, then deletes the file. Each alarm shows a banner: "Morning alarm is off: its sound 'MyTrack' was deleted. Choose another sound."

### CUJ 5: Sound file goes missing without the user deleting it in the app

*   **Given**: An enabled alarm whose sound file has disappeared (for example after a restore to a new phone).
*   **When**: The user opens the app, or (Android) the alarm fires.
*   **Then**: The app marks the alarm blocked and shows the error banner. On Android at fire time, the alarm screen shows the error and plays no sound. On iOS, if the app was not opened before the alarm time, AlarmKit fires anyway (see Q2).

### CUJ 6: Phone restarts overnight

*   **Given**: An enabled alarm for 7:00. The phone installs an update and restarts at 3:00, and the user does not unlock it.
*   **When**: The clock reaches 7:00.
*   **Then**: The alarm rings normally with its sound and fade. The app does not treat the not-yet-readable storage as a missing file.

### CUJ 7: Daylight saving change

*   **Given**: A daily 2:30 alarm, and the clocks jump from 2:00 to 3:00 tonight.
*   **When**: The night passes.
*   **Then**: The alarm rings at 3:00, the first valid minute after the jump. The next day it rings at 2:30 again. A daily 7:00 alarm rings at 7:00 local time on both sides of the change.

### CUJ 8: Two alarms at the same time

*   **Given**: An enabled alarm exists for weekdays at 7:00.
*   **When**: The user tries to save another alarm for Monday at 7:00.
*   **Then**: The app does not save it. It says an alarm already rings at 7:00 on Monday and offers to open that alarm.

## Technical Plan (Architecture)

### Repository layout

Both apps live in this repository as two separate codebases with no shared code. What they share is data: the Fade Spec, the sound catalogue, the source sounds and the test vectors.

```text
mellowclock/
├── spec/                 Shared data and documents (no code)
│   ├── fade_spec_v1.json     The fade curve as a gain table, plus format rules
│   ├── sound_catalog.json    Bundled sound IDs, names, file names, licences
│   ├── stems/                Un-faded, loopable source sounds (one per bundled sound)
│   ├── golden/               Reference renders and expected gain values for tests
│   └── PARITY.md             The parity contract: one numbered test case per row
├── tools/renderer/       Swift command-line tool: renders iOS alarm files from stems at build time
├── ios/                  Xcode project (Swift, SwiftUI, AlarmKit)
└── android/              Gradle project (Kotlin, Jetpack Compose)
```

The iOS build-time renderer and the iOS on-device import code use the same Swift fade module, so bundled and imported iOS files are made by one implementation. Android does not render fades. It reads the same `fade_spec_v1.json` gain table to build its live volume ramp.

### The Fade Spec (shared)

`spec/fade_spec_v1.json` is the single definition of the fade. Both apps and the renderer read it; none hard-code the numbers.

| Field | v1 value |
| :-- | :-- |
| `version` | 1 |
| `rampSeconds` (T) | 24 |
| `floorDb` (F) | -24 |
| `curve` | Linear in dB: `gain_dB(t) = F × (1 − t/T)` for 0 ≤ t ≤ T, then 0 dB. Amplitude = 10^(gain_dB / 20). |
| `table` | `gain_dB` sampled every 0.5 s from 0 to 24 s (49 points) |
| `iosFileSeconds` | 29.5 (changed to 30.0 if Spike 0 shows AlarmKit accepts it) |
| `iosStartFadeMs` | 10 (avoids a click at the start of each loop) |
| `iosEndReleaseMs` | 1000 (dips toward the floor at the end so the loop sounds like a dip, not a cut) |
| `loudnessLufs` | -16 integrated, true peak ≤ -1 dBTP |
| `iosFormat` | Mono LPCM `.wav`, 24 kHz, 16-bit (about 1.4 MB per file) |
| `androidStemFormat` | Mono or stereo WAV, 44.1 or 48 kHz, 16-bit, with a 150 ms crossfaded loop point |

### Data model (both apps)

The model is the same on both platforms. It is stored as one JSON file per app, written atomically (write to a temporary file, then rename). Fifty alarms and a few dozen sounds fit in a few kilobytes, so a database adds nothing. A JSON file is also easy to place in storage that is readable before first unlock.

```text
AlarmStoreFile { schemaVersion: 1, alarms: [Alarm], sounds: [Sound] }

Alarm {
  id: UUID
  hour: 0–23, minute: 0–59                 // local wall-clock time
  repeatDays: Set<Weekday>                 // empty = one-time
  label: String? (≤ 40 chars)
  soundId: String                          // stable ID, never a file path
  state: armed | userOff | blocked
  blockedReason: absent | invalid | deleted | null
  blockedAt: Instant?
  fadeSpecVersion: Int
  createdAt, updatedAt: Instant
}

Sound {
  id: String                               // "birds" for bundled; UUID for imported
  kind: bundled | imported
  displayName: String
  fileName: String                         // current playable file (versioned, unique)
  masterFileName: String?                  // iOS imported only: master copy
  sha256: String                           // of the playable file
  fadeSpecVersion: Int
  durationMs: Int
  createdAt: Instant
}
```

### Alarm rules (both apps)

*   **Next occurrence.** Computed in the app from `hour`, `minute`, `repeatDays` and the current time zone. A one-time alarm whose time has already passed today is set for tomorrow.
*   **Daylight saving.**
    *   If the local time falls in a skipped hour (spring), the alarm rings at the transition instant, which is the first valid minute after the jump. This is not the default of most date libraries: Java's `ZonedDateTime.of` moves 2:30 to 3:30. The code must handle the gap explicitly.
    *   If the local time falls in a repeated hour (autumn), the alarm rings at the earlier of the two instants.
    *   On iOS, AlarmKit's own weekly schedule decides this, and Spike 0 checks that it matches (Q7).
*   **Time-zone change.** Alarms keep their local wall-clock time. Android reschedules on `TIMEZONE_CHANGED`; iOS AlarmKit schedules are wall-clock based.
*   **Same-minute rule.** On save, the editor rejects an alarm if another armed alarm rings at the same hour and minute on any shared day. A one-time alarm conflicts with a repeating alarm if its next occurrence falls on one of that alarm's days.
*   **Limit.** At most 50 alarms. The "+" button is disabled at 50 with a message.
*   **After ringing.** A one-time alarm becomes `userOff` after it is dismissed or auto-stops. A repeating alarm schedules its next occurrence.

### Sound availability check (both apps)

Each sound resolves to one of four states:

| State | Meaning | Effect on alarms |
| :-- | :-- | :-- |
| `available` | File exists, non-zero size, hash matches | None |
| `absent` | File does not exist | Alarms using it become `blocked(absent)` |
| `invalid` | Zero bytes, hash mismatch, or fails to decode | Alarms using it become `blocked(invalid)` |
| `unreadable` | Lock or permission error (for example before first unlock) | None. Logged and retried on the next pass. |

The check runs inside one reconciliation pass (below). Hashing reads the whole file, so it runs only when the file's size or modification time changed since the last good check.

### iOS app

```text
 ┌─────────────── MellowClock iOS app ───────────────┐
 │  SwiftUI screens: AlarmList, AlarmEditor,          │
 │  SoundPicker, ImportSound, Settings/Onboarding     │
 │                     │                              │
 │                     ▼                              │
 │  AlarmStore (JSON) ◄──► Reconciler ──► AlarmScheduler ──► AlarmKit (AlarmManager)
 │                     │        │                           │
 │                     ▼        ▼                           ▼  at alarm time (app not running)
 │              SoundLibrary  BlockedAlarmNotifier     System alarm UI plays
 │                 │   ▲       (local notification)     Library/Sounds/<file>.wav, loops,
 │                 ▼   │                                Stop button → StopAlarmIntent
 │           ImportPipeline ──► FadeRenderer (shared Swift module)
 └────────────────────────────────────────────────────┘
```

*   **Storage.**
    *   The alarm store lives at `Application Support/alarms.json`.
    *   Imported master copies live in `Application Support/Sounds/`.
    *   AlarmKit plays files from `Library/Sounds/`. Bundled sounds are played from the app bundle, so they never need copying.
    *   File protection is `completeUntilFirstUserAuthentication`, unless Spike 0 shows AlarmKit needs `none` to play before first unlock (Q4).
    *   All MellowClock files in `Library/Sounds/` are prefixed `mellow_` so they cannot clash with other sound files.
*   **AlarmScheduler** wraps `AlarmManager.shared`. It:
    *   asks for authorization on first alarm save;
    *   schedules each armed alarm with a fixed schedule (one-time) or a weekly recurring schedule (repeat days);
    *   sets the alert sound to the file name;
    *   sets a Stop button only (no secondary/snooze button);
    *   uses the `Alarm.ID` equal to the app's `Alarm.id`, so the store and AlarmKit can be matched one-to-one.
*   **StopAlarmIntent** is an App Intent attached to the Stop button. If AlarmKit runs it in the app's process, it marks a one-time alarm `userOff` immediately. Otherwise the Reconciler does this on the next launch by noticing the one-time alarm's time has passed.
*   **Auto-stop and vibration.** Set through AlarmKit if it offers these options (Q3). If not, recorded as known iOS exceptions in `PARITY.md`.
*   **Reconciler** runs on launch, on return to foreground, and after any alarm or sound change. One pass does the following:
    1.  Loads the store and lists `AlarmManager.shared.alarms`.
    2.  Checks each sound used by an armed alarm. If an imported sound's `Library/Sounds` copy is absent but its master exists, it re-copies the master and treats the sound as available.
    3.  Moves alarms whose sound is `absent` or `invalid` to `blocked`.
    4.  Cancels any AlarmKit alarm that is not `armed` in the store, or is not in the store at all.
    5.  Schedules any armed alarm that AlarmKit does not have.
    6.  Marks past one-time alarms `userOff`.
    7.  Retries failed cancels on the next pass.
*   **BlockedAlarmNotifier** posts a silent local notification when the Reconciler blocks an alarm while the app is in the background.

### Android app

```text
 ┌──────────────── MellowClock Android app ────────────────┐
 │  Compose screens: AlarmList, AlarmEditor, SoundPicker,   │
 │  ImportSound, Settings/HealthCheck                       │
 │                     │                                    │
 │  AlarmStore (JSON, device-protected) ◄──► Reconciler ──► AlarmScheduler ──► AlarmManager.setAlarmClock()
 │                     ▲                        ▲                                   │
 │  SystemEventReceiver (LOCKED_BOOT_COMPLETED, BOOT_COMPLETED,                     │ at alarm time
 │   TIME_SET, TIMEZONE_CHANGED, MY_PACKAGE_REPLACED) ──┘                           ▼
 │                                                 AlarmReceiver (directBootAware)
 │                                                          │
 │                                                          ▼
 │                       AlarmService (foreground) ── checks sound ──► absent/invalid → error UI, no sound
 │                          │  MediaPlayer, looping, USAGE_ALARM
 │                          │  VolumeShaper from fade_spec table, offset by lateness
 │                          │  auto-stop at 3 min, no vibration
 │                          ▼
 │                 Full-screen notification ──► AlarmActivity (show on lock screen, Dismiss)
 └──────────────────────────────────────────────────────────┘
```

*   **Storage.** Everything an alarm needs at fire time lives in device-protected storage (`createDeviceProtectedStorageContext()`), so it can be read before first unlock:
    *   the store (`alarms.json`);
    *   imported stems (`sounds/<uuid>.wav`).

    Bundled stems are in `res/raw`, which is always readable.
*   **Permissions.**
    *   `USE_EXACT_ALARM` (granted at install on Android 13+ for alarm clock apps).
    *   `POST_NOTIFICATIONS` (requested on first alarm save).
    *   `USE_FULL_SCREEN_INTENT` (checked with `canUseFullScreenIntent()` on Android 14+).
    *   `FOREGROUND_SERVICE` plus the type-specific permission.
    *   `RECEIVE_BOOT_COMPLETED`.

    The foreground service type is `systemExempted` if Spike 0 confirms it is allowed for `USE_EXACT_ALARM` holders, otherwise `mediaPlayback`.
*   **AlarmScheduler** keeps exactly one OS alarm per armed alarm: its next occurrence, set with `setAlarmClock()` and a `PendingIntent` whose request code is derived from the alarm ID. The show-intent opens the alarm list.
*   **AlarmReceiver** is `directBootAware`. It starts `AlarmService` as a foreground service and reschedules a repeating alarm's next occurrence.
*   **AlarmService.**
    1.  Resolves the sound. If it is `absent` or `invalid`, the service marks the alarm blocked, shows the error on the alarm screen with no sound, and auto-stops at 3 minutes. If it is `unreadable`, it retries for up to 5 seconds. If it is still unreadable, it shows the error without changing the alarm state.
    2.  Otherwise it starts a looping `MediaPlayer` with `AudioAttributes` usage `USAGE_ALARM`, content type `CONTENT_TYPE_SONIFICATION`.
    3.  It applies a `VolumeShaper` built from the Fade Spec table. If the service starts late, the shaper starts at the point on the curve matching the time since the scheduled alarm time. If the service restarts, the ramp resumes from that point; it never restarts from the floor.
    4.  It holds at peak until Dismiss or the 3-minute auto-stop. It never vibrates. It never calls `setStreamVolume`.
    5.  It requests audio focus `AUDIOFOCUS_GAIN_TRANSIENT`. During a phone call, the platform's own behaviour applies.
*   **AlarmActivity** shows the time, the label and a Dismiss button. It uses `setShowWhenLocked(true)` and `setTurnScreenOn(true)`. If full-screen intent is not allowed, the same Dismiss action is in the notification.
*   **Reconciler.** Same steps as iOS, using `AlarmManager` instead of AlarmKit. Android cannot list scheduled alarms, so the Reconciler re-sets every armed alarm's next occurrence (re-setting an identical `PendingIntent` replaces it). It runs on launch, on foreground, after changes, and from `SystemEventReceiver`.
*   **HealthCheck screen.** Shows a warning when any of these is true:
    *   notifications are denied;
    *   full-screen intent is denied;
    *   Do Not Disturb is set to block alarms;
    *   battery optimisation is on for a manufacturer known to kill background apps (Samsung, Xiaomi, OnePlus).

### Import pipeline (both apps)

```text
 picked file ──► copy into app storage ──► decode to PCM ──► checks ──► trim leading silence
     ──► normalise to -16 LUFS / -1 dBTP ──► make loopable (crossfade; repeat short clips)
     ──► [iOS only] cut to 29.5 s and apply Fade Spec ──► encode WAV under a new unique name
     ──► re-decode and verify (length, peak, not silent) ──► add Sound to store
```

*   **Decoders.** iOS uses `AVAudioFile` and `AVAudioConverter`. Android uses `MediaExtractor` and `MediaCodec`.
*   **Accepted inputs.** The formats both decoders read: MP3, AAC/M4A, WAV, AIFF, FLAC. DRM-protected files fail to open and are rejected with the message "This file is copy-protected and can't be used."
*   **Rejections.** Each rejection has one message, shared by both apps through `PARITY.md`:
    *   the file can't be read;
    *   the file is silent;
    *   the file is shorter than 3 seconds after trimming;
    *   the file is larger than 50 MB;
    *   the storage cap of 200 MB of imported sounds is reached.
*   **Android stem length.** Imported stems are capped at 10 minutes. Longer files are cut.
*   **Start point.** Both apps take the audio from the same point (the first non-silent sample), so the first 24 seconds match.

### Testing approach

*   **Fade.** Unit tests on both apps compare the gain they produce with `spec/golden/` values: within ±0.5 dB at each second for Android's `VolumeShaper` points, and within ±1 dB per 1-second RMS window for iOS rendered files.
*   **Rules.** Unit tests for next-occurrence calculation cover:
    *   all DST gap and overlap cases in three time zones;
    *   the same-minute rule;
    *   the 50-alarm limit;
    *   one-time alarm behaviour.
*   **Device.** Spike 0 first, then the `PARITY.md` matrix on real devices before release.
*   **Parity.** Each row of `PARITY.md` has a test ID that appears in both apps' test suites or the manual device checklist.

### Spike 0: go/no-go before app code

A small throwaway app on each platform answers Q1–Q7. What happens next depends on the answers:

| Finding | Action |
| :-- | :-- |
| AlarmKit does not loop a 30 s file on 26.1+ | Stop. Revisit the iOS fade approach before writing the iOS app. |
| Missing file plays the default sound | Record a known iOS exception for G6 in `PARITY.md`. Keep P3 prevention as the main defence. |
| No AlarmKit auto-stop or vibration control | Record known iOS exceptions for G3 in `PARITY.md`. |
| AlarmKit cannot read `completeUntilFirstUserAuthentication` files before first unlock | Use file protection `none` for alarm sound files only. |
| `systemExempted` not allowed | Use `mediaPlayback` foreground service type. |
| AlarmKit DST behaviour differs from the app's rule | Record the iOS behaviour as the rule for both apps, or as a known exception. |

## Alternatives Considered

### Alternative A: Support iOS before 26.1 with notification sounds or all-night background audio

*   **Pros**: Reaches older iPhones.
*   **Cons**: Notification sounds are limited to 30 seconds and are silent in silent mode. Background audio stops if the user force-quits the app or iOS ends it, so the alarm fails without warning.
*   **Reason for Rejection**: Rejected by author: iOS 26.1+ only. iOS 26.0 is also excluded, because AlarmKit there is reported to play a custom sound once and then stop instead of looping.

### Alternative B: Long (multi-minute) baked fade files on iOS

*   **Pros**: A slower, more gradual wake, closer to competitors' 1–60 minute fades.
*   **Cons**: Depends on unverified AlarmKit playback of long files (reports conflict: loop at ~30 s, play once, or play fully). Files are large: about 10.6 MB per minute for stereo 44.1 kHz PCM. Each extra fade length multiplies the files per sound.
*   **Reason for Rejection**: Rejected by author: 30-second files with a 24-second fade, accepting that the fade restarts on each loop.

### Alternative C: Full 30-second ramp inside the 30-second iOS file

*   **Pros**: The slowest rise possible within one file.
*   **Cons**: Each loop drops from peak straight to the floor, with no time at full volume.
*   **Reason for Rejection**: Rejected by author: 24-second ramp, then about 6 seconds at peak.

### Alternative D: Same pre-faded files on Android (strict parity)

*   **Pros**: One playback method on both platforms; identical audio output files.
*   **Cons**: Gives up Android's live volume control. On Android, a looping baked file would restart from quiet, like iOS, for no platform reason.
*   **Reason for Rejection**: Rejected by author: Android uses a live volume ramp and holds at peak.

### Alternative E: Android ramp by changing the system alarm volume (`setStreamVolume`)

*   **Pros**: Reaches the true maximum of the alarm stream; simple to write.
*   **Cons**: Only about 7–15 coarse volume steps, so it cannot follow the Fade Spec curve. It changes a setting the user owns, and a crash mid-ramp leaves later alarms quiet.
*   **Reason for Rejection**: Rejected during review: ramp the player's own gain with `VolumeShaper` instead.

### Alternative F: Longer Android-only ramp (for example 1 to 5 minutes)

*   **Pros**: No extra cost on Android. Closer to what Android's stock Clock and competitors offer.
*   **Cons**: Makes the two apps feel different and needs a second setting.
*   **Reason for Rejection**: Deferred. Revisit after v1 (see Future Improvements).

### Alternative G: Fall back to a bundled sound when an alarm's sound file is missing

*   **Pros**: The user is still woken up.
*   **Cons**: Plays a sound the user did not choose.
*   **Reason for Rejection**: Rejected by author: a missing file means no alarm sound plus an on-screen error. A bundled sound is offered only when an import fails, at import time.

### Alternative H: Prevent deletion of a sound that alarms use

*   **Pros**: Removes the deleted-sound case entirely.
*   **Cons**: The user must change every alarm before deleting a sound.
*   **Reason for Rejection**: Rejected by author: ask, then turn those alarms off.

### Alternative I: Keep a link to the user's original file on Android (SAF URI) instead of copying it in

*   **Pros**: No duplicate storage.
*   **Cons**: The user can delete or move the original, or the link permission can be revoked, so missing files become routine. The original cannot be read before first unlock after a reboot.
*   **Reason for Rejection**: Rejected during review: copy imports into the app's device-protected storage.

### Alternative J: Loud backup alarm, failsafe, or low-volume warning

*   **Pros**: Lower risk of oversleeping; every major competitor has one.
*   **Cons**: Works against the "gentle" premise and adds scope.
*   **Reason for Rejection**: Rejected by author: oversleeping is not a v1 concern.

### Alternative K: Snooze

*   **Pros**: A common alarm feature.
*   **Cons**: Adds a second action and the question of whether the fade restarts.
*   **Reason for Rejection**: Rejected by author: dismiss only.

### Alternative L: Cross-platform framework (Flutter, React Native, Kotlin Multiplatform)

*   **Pros**: Shared UI and model code.
*   **Cons**: The hard parts are native on both platforms anyway: AlarmKit, Android receivers, the full-screen alarm screen, direct boot, `VolumeShaper`, audio decoding. A framework would share only the easy parts and add a bridge layer to maintain.
*   **Reason for Rejection**: Rejected by author: two separate native codebases.

### Alternative M: A database (SwiftData / Core Data on iOS, Room on Android) for alarms

*   **Pros**: Queries, migrations framework.
*   **Cons**: At most 50 alarms and a few dozen sounds, a few kilobytes in total. A database adds a dependency and migration machinery for no query need. On Android, the database would also need to be placed in device-protected storage.
*   **Reason for Rejection**: A single atomically written JSON file with a `schemaVersion` is enough.

### Alternative N: Minimum Android 12 (API 31)

*   **Pros**: Reaches more devices. About 68% of active devices ran Android 13+ in October 2026.
*   **Cons**: On 12/12L the user must grant "Alarms & reminders" (`SCHEDULE_EXACT_ALARM`) and can revoke it. That means two permission paths and a recovery screen, and alarms fail silently if the permission is never granted.
*   **Reason for Rejection**: Rejected by author: Android 13 (API 33) minimum.

### Alternative O: Sleep sounds, sleep tracking, smart wake windows

*   **Pros**: Broader feature set, like the sleep apps the author referenced.
*   **Cons**: Large scope. Smart wake windows have weak independent evidence: consumer devices classify sleep stages unreliably.
*   **Reason for Rejection**: Rejected by author: alarm clock only in v1.

### Alternative P: FFmpeg-based decoding (FFmpegKit)

*   **Pros**: Reads almost any format.
*   **Cons**: FFmpegKit was retired and archived in 2025. It also adds a large native dependency.
*   **Reason for Rejection**: Use the platform decoders (AVFoundation on iOS, `MediaExtractor`/`MediaCodec` on Android).

### Alternative Q: Import from the iOS Music library (`MPMediaPickerController`)

*   **Pros**: Easy access to the user's music.
*   **Cons**: Apple Music subscription and cloud-only tracks return no file URL and are DRM-protected.
*   **Reason for Rejection**: Use the Files picker on iOS and the system document picker (`ACTION_OPEN_DOCUMENT`) on Android.

### Alternative R: Chain several short AlarmKit alarms at rising loudness

*   **Pros**: Could give a longer stepped rise on iOS.
*   **Cons**: Runs into reported AlarmKit bugs: silent alarms in the same minute, and late alarms when many are scheduled. It also requires several dismissals.
*   **Reason for Rejection**: Not adopted. The single looping file is used.

--------------------------------------------------------------------------------

## Non-Functional Requirements

*   **Privacy.** No accounts, no network access, no analytics or third-party SDKs in v1. Imported audio never leaves the device. The iOS privacy manifest declares the file timestamp API use for the sound check. The Play data safety form declares no data collected.
*   **Storage.**
    *   iOS app size: four bundled 29.5 s mono 24 kHz WAV files, about 1.4 MB each.
    *   Android: four stems, a few MB.
    *   Imported sounds are capped at 200 MB per app.
*   **Reliability.**
    *   Alarm data and sounds are readable before first unlock.
    *   Writes are atomic.
    *   Shipped sound file names are versioned (`birds_v1.wav`) and never renamed or removed. A CI check fails the build if a shipped name disappears.
*   **Rollout.** TestFlight and a Play closed test over real nights first, then App Store phased release and Play staged rollout. Submit the Play exact-alarm and full-screen-intent declarations during development, because review takes time.
*   **Data migration.** `schemaVersion` and `fadeSpecVersion` let a later version re-render sounds or change the store without losing alarms.

--------------------------------------------------------------------------------

### Additional Resources

*   [`research_notes.md`](./research_notes.md): competing apps, wake-up research, platform limits, with sources.
*   [`concepts_brief.md`](./concepts_brief.md): brainstorm brief with author decisions (rounds 1–3) and Goldfish review findings.
*   Apple: AlarmKit documentation and WWDC25 session "Wake up to the AlarmKit API".
*   Android: "Schedule exact alarms" (Android 14 changes), `VolumeShaper`, direct boot.

### Future Improvements

*   **Longer Android ramp** (Alternative F): an Android-only option for 1–5 minute fades.
*   **Timbral crescendo**: bundled sounds that add layers and brightness over the first 24 seconds, so they keep getting more noticeable after volume reaches the cap.
*   **Ads**: if added, only on management screens, never on the alarm path or alarm screen. Requires a privacy review first.
*   **Sleep features**: sleep sounds and related content (author's stated later direction).

--------------------------------------------------------------------------------

## Detailed Implementation Plan

### Prerequisites (author supplies before Stage 2)

*   Four source recordings (birds, ocean waves, flowing water, chimes), each at least 60 seconds, with a licence that allows bundling in a free app. The licence text goes in `spec/sound_catalog.json`.
*   An Apple Developer account and a Google Play developer account.
*   Bundle ID / application ID. This plan uses `app.mellowclock.ios` and `app.mellowclock.android` as placeholders. Replace them in one place each (`ios/Config/Base.xcconfig`, `android/app/build.gradle.kts`).

### Work order

1.  **Stage 0 — Spike 0** (`spike/`). Answer Q1–Q8. Update this document and `spec/PARITY.md` with the results. Nothing below starts until the go/no-go decision.
2.  **Stage 1 — Shared spec** (`spec/`, `tools/renderer/`).
3.  **Stage 2 — Core alarm, bundled sounds only**, on both platforms in parallel.
4.  **Stage 3 — Import pipeline**, on both platforms. This stage can be cut from the first release without blocking Stage 2.
5.  **Stage 4 — Parity pass and release.**

### Target Files to Create/Modify

#### Repository root

##### 1. `README.md` (Modify)
*   **Type / Scope**: Documentation.
*   **Proposed Changes**: Describe the project, the repository layout (`spec/`, `tools/`, `ios/`, `android/`, `spike/`), how to build each app, and how to run the renderer. Link to `docs/designs/mellowclock.md`.

##### 2. `.gitignore` (Create)
*   **Type / Scope**: Repository config.
*   **Proposed Changes**: Ignore Xcode user data and `DerivedData`, Gradle build outputs, `.idea/`, `local.properties`, `.DS_Store`, and renderer output folders. Rendered iOS sound files are **committed**, not ignored, so shipped files are traceable.

##### 3. `.github/workflows/ci.yml` (Create)
*   **Type / Scope**: CI.
*   **Proposed Changes**: Three jobs.
    *   `spec`: validates `spec/*.json` against `spec/schema/*.json`, and runs `tools/check_shipped_sounds.sh`.
    *   `ios` (macOS runner): runs `xcodebuild test` for the app and the `FadeKit` package.
    *   `android`: runs `./gradlew lint test`.

##### 4. `tools/check_shipped_sounds.sh` (Create)
*   **Type / Scope**: CI script.
*   **Proposed Changes**: Compares `spec/shipped_sounds.lock` (every sound file name ever released) with the current `ios/MellowClock/Resources/Sounds/` and `android/app/src/main/res/raw/`. Fails if any locked name is missing, which enforces "never rename or remove a shipped file".

#### Spike 0 (`spike/`, throwaway)

##### 5. `spike/ios/AlarmKitSpike/` (Create)
*   **Type / Scope**: Minimal Xcode project, not shipped.
*   **Proposed Changes**: One screen that schedules AlarmKit alarms 1 minute ahead with these test files:
    *   29 s, 29.5 s, 30.0 s and 31 s, as WAV and CAF;
    *   with a click marker at 0 s, so loops are audible.

    Buttons to:
    *   delete, empty, corrupt or replace the file before the alarm fires;
    *   set file protection (`none` vs `completeUntilFirstUserAuthentication`);
    *   schedule a weekly alarm inside a DST gap, using a time zone override on the test device.

    It also logs what AlarmKit offers for auto-stop and vibration (Q3). Answers Q1–Q7.

##### 6. `spike/android/AlarmSpike/` (Create)
*   **Type / Scope**: Minimal Android project, not shipped.
*   **Proposed Changes**: Exercises:
    *   `setAlarmClock()` → receiver → foreground service with `systemExempted` and with `mediaPlayback`;
    *   `VolumeShaper` on a looping `MediaPlayer` (`USAGE_ALARM`), recorded at alarm volume steps 1, 4 and max;
    *   loop seam gap for WAV vs Ogg;
    *   firing before first unlock with the sound in device-protected vs credential-protected storage;
    *   full-screen intent granted and revoked;
    *   an idle period of 8 hours or more (Doze) on a Pixel, a Samsung and one Xiaomi or OnePlus device.

    Answers Q8 and the Android device rows.

##### 7. `spike/RESULTS.md` (Create)
*   **Type / Scope**: Documentation.
*   **Proposed Changes**: One row per question: device, OS version, observed result, and the resulting decision from the Spike 0 table in the Technical Plan.

#### Shared spec (`spec/`) and renderer (`tools/renderer/`)

##### 8. `spec/fade_spec_v1.json` (Create)
*   **Type / Scope**: Shared data.
*   **Proposed Changes**: The fields listed in the Technical Plan (version, rampSeconds 24, floorDb -24, the 49-point `gain_dB` table, iOS file length, start fade, end release, loudness target, formats). This is the only place the fade numbers live.

##### 9. `spec/sound_catalog.json` (Create)
*   **Type / Scope**: Shared data.
*   **Proposed Changes**: For each bundled sound:
    *   `id` (`birds`, `ocean`, `water`, `chimes`) and `displayName`;
    *   `stemFile`, `iosFile` (for example `mellow_birds_v1.wav`) and `androidRaw` (for example `mellow_birds_v1`);
    *   `sha256` of each file;
    *   `licence` and `source`.

    Both apps load their bundled-sound list from a copy of this file.

##### 10. `spec/schema/fade_spec.schema.json`, `spec/schema/sound_catalog.schema.json`, `spec/schema/alarm_store.schema.json` (Create)
*   **Type / Scope**: JSON Schemas.
*   **Proposed Changes**: Validate the two spec files in CI. `alarm_store.schema.json` defines `AlarmStoreFile` (from the Technical Plan data model), so both apps' stores have the same shape. Unit tests on each platform validate a saved store against it.

##### 11. `spec/stems/*.wav` (Create)
*   **Type / Scope**: Audio assets.
*   **Proposed Changes**: One un-faded, loopable stem per bundled sound:
    *   normalised to -16 LUFS / -1 dBTP;
    *   a 150 ms crossfaded loop point;
    *   at least 30 s long.

    Prepared by hand in an audio editor from the author's recordings.

##### 12. `spec/golden/*` (Create)
*   **Type / Scope**: Test vectors.
*   **Proposed Changes**:
    *   `gain_table_v1.csv` holds the expected gain at each second.
    *   `envelope_<sound>_v1.csv` holds the expected 1-second RMS envelope of each rendered iOS file.
    *   `import_cases/` holds short test inputs: silent file, 2 s clip, MP3 with leading silence, mono and stereo, and an over-loud file.

    Each input has an expected outcome (accepted, or rejected with a reason code).

##### 13. `spec/PARITY.md` (Create)
*   **Type / Scope**: Documentation / test index.
*   **Proposed Changes**: The parity contract table (must match / may differ / known iOS exception), one row per property, each with a test ID (`PAR-01` …). It also holds:
    *   the exact text of every user-facing error and rejection message;
    *   the alarm rules (repeat, label length, 50-alarm limit, same-minute rule, DST rule).

##### 14. `spec/shipped_sounds.lock` (Create)
*   **Type / Scope**: Data.
*   **Proposed Changes**: Plain list of every sound file name that has shipped in a release. Appended at each release, never edited.

##### 15. `tools/renderer/Package.swift` (Create)
*   **Type / Scope**: Swift package.
*   **Proposed Changes**: Defines two products.
    *   `FadeKit`: a library with the fade, normalisation, loop-crossfade and WAV-encoding logic.
    *   `mellow-render`: a command-line tool.

    The iOS app depends on `FadeKit` as a local package, so the app and the build tool share one implementation.

##### 16. `tools/renderer/Sources/FadeKit/FadeSpec.swift` (Create)
*   **Type / Scope**: Swift library.
*   **Proposed Changes**: Decodes `fade_spec_v1.json`. Exposes `gainDb(at seconds)` (interpolated from the table) and `amplitude(at seconds)`.

##### 17. `tools/renderer/Sources/FadeKit/AudioProcessing.swift` (Create)
*   **Type / Scope**: Swift library.
*   **Proposed Changes**: Pure functions on mono float PCM buffers: `trimLeadingSilence`, `measureLoudnessLUFS`, `normalise(toLUFS:truePeak:)`, `makeLoopable(crossfadeMs:)`, `extendByLooping(toSeconds:)`, `applyFade(spec:)` (start fade, ramp, hold, end release), `downmixToMono` and `resample(to:)`. They take no file input or output, so they are unit-testable.

##### 18. `tools/renderer/Sources/FadeKit/WavIO.swift` (Create)
*   **Type / Scope**: Swift library.
*   **Proposed Changes**: Decode any supported file through `AVAudioFile` / `AVAudioConverter`. Encode 16-bit LPCM WAV. Verify a written file by decoding it again and checking length, peak and that it is not silent.

##### 19. `tools/renderer/Sources/mellow-render/main.swift` (Create)
*   **Type / Scope**: CLI.
*   **Proposed Changes**: `mellow-render --spec spec/fade_spec_v1.json --catalog spec/sound_catalog.json --out ios/MellowClock/Resources/Sounds/`. For each catalogue sound, it renders the stem into the iOS alarm file, writes it, and updates `sha256` in the catalogue. Renders are deterministic, so a re-run produces identical files.

##### 20. `tools/renderer/Tests/FadeKitTests/*` (Create)
*   **Type / Scope**: Unit tests.
*   **Proposed Changes**: Check that:
    *   the gain table interpolation matches `spec/golden/gain_table_v1.csv` within ±0.1 dB;
    *   rendered bundled files match `envelope_<sound>_v1.csv` within ±1 dB per 1 s window;
    *   each `import_cases/` input gives its expected outcome;
    *   the loop seam has no step larger than -40 dB relative to peak.

#### iOS app (`ios/`)

##### 21. `ios/MellowClock.xcodeproj` and `ios/Config/Base.xcconfig` (Create)
*   **Type / Scope**: Xcode project and build settings.
*   **Proposed Changes**:
    *   Deployment target iOS 26.1, Swift 6, SwiftUI app lifecycle.
    *   Local package dependency on `tools/renderer` (`FadeKit`).
    *   Bundle ID set in the xcconfig.
    *   Build phase that copies `spec/fade_spec_v1.json` and `spec/sound_catalog.json` into the bundle.

##### 22. `ios/MellowClock/Info.plist` (Create)
*   **Type / Scope**: App config.
*   **Proposed Changes**: `NSAlarmKitUsageDescription` ("MellowClock uses alarms to wake you at the time you set."). Document types for audio import (`public.audio`). No background modes.

##### 23. `ios/MellowClock/PrivacyInfo.xcprivacy` (Create)
*   **Type / Scope**: Privacy manifest.
*   **Proposed Changes**: Declares the file timestamp API (reason `C617.1`: files inside the app container) used by the sound check. Declares no tracking and no data collection.

##### 24. `ios/MellowClock/App/MellowClockApp.swift` (Create)
*   **Type / Scope**: App entry.
*   **Proposed Changes**: Creates the shared `AppModel` (store, sound library, scheduler, reconciler). Runs the Reconciler on launch and on `scenePhase == .active`.

##### 25. `ios/MellowClock/Model/Alarm.swift`, `Sound.swift`, `AlarmStoreFile.swift` (Create)
*   **Type / Scope**: Data model.
*   **Proposed Changes**: `Codable` structs matching `alarm_store.schema.json`. The `AlarmState` enum is `armed`, `userOff` and `blocked(reason)`, and `Weekday` is an enum. Includes validation helpers: `label` up to 40 characters, and `hour`/`minute` ranges.

##### 26. `ios/MellowClock/Model/AlarmRules.swift` (Create)
*   **Type / Scope**: Domain logic.
*   **Proposed Changes**:
    *   `nextOccurrence(of:after:in timeZone:)` applies the DST rule: a time in a skipped hour goes to the transition instant, a time in a repeated hour uses the earlier instant.
    *   `conflicts(_ alarm: Alarm, with others: [Alarm]) -> Alarm?` implements the same-minute rule.
    *   `canAdd(count:)` enforces the 50-alarm limit.
    *   `afterRing(_ alarm:) -> Alarm` turns a one-time alarm off.

##### 27. `ios/MellowClock/Storage/AlarmStore.swift` (Create)
*   **Type / Scope**: Persistence.
*   **Proposed Changes**:
    *   Loads and saves `Application Support/alarms.json` with atomic writes and file protection from Spike 0 (Q4).
    *   Exposes the store as an `@Observable` model for SwiftUI.
    *   A missing file means an empty store.
    *   An unreadable file (locked) means retry, never overwrite.

##### 28. `ios/MellowClock/Sounds/SoundLibrary.swift` (Create)
*   **Type / Scope**: Sound management.
*   **Proposed Changes**:
    *   Loads bundled sounds from the bundled `sound_catalog.json`, plus imported sounds from the store.
    *   `check(_ sound:) -> SoundAvailability` returns `available`, `absent`, `invalid` or `unreadable`, using a cached size, modification time and hash.
    *   `restoreMirror(_ sound:)` copies the master file into `Library/Sounds/`.
    *   `delete(_ sound:)` runs only after the alarms using the sound are cancelled.
    *   `alarmKitSoundName(_ sound:)` returns the file name passed to AlarmKit.

##### 29. `ios/MellowClock/Sounds/ImportPipeline.swift` (Create)
*   **Type / Scope**: Import.
*   **Proposed Changes**: Runs the import flow from the Technical Plan with `FadeKit`:
    1.  Copy into temporary storage.
    2.  Decode.
    3.  Check the 50 MB and 3 s limits and the 200 MB cap.
    4.  Trim, normalise, loop and cut to 29.5 s.
    5.  Apply the fade.
    6.  Write the master to `Application Support/Sounds/mellow_<uuid>_v1.wav` and the mirror to `Library/Sounds/`.
    7.  Verify both files.
    8.  Add the `Sound` to the store.

    It returns `ImportResult.accepted(Sound)` or `.rejected(ImportRejection)`. The reason codes match `PARITY.md`.

##### 30. `ios/MellowClock/Scheduling/AlarmScheduler.swift` (Create)
*   **Type / Scope**: AlarmKit adapter.
*   **Proposed Changes**:
    *   `requestAuthorization()`.
    *   `schedule(_ alarm: Alarm)` uses a fixed schedule for one-time alarms, or a relative schedule with weekly recurrence for repeat days. The alert has a Stop button only and the sound name from `SoundLibrary`. If Spike 0 finds auto-stop and vibration settings, it sets auto-stop to 3 minutes and vibration off.
    *   `cancel(id:)`.
    *   `scheduledIDs()` reads `AlarmManager.shared.alarms`.
    *   It uses the app's `Alarm.id` as the AlarmKit alarm ID.

##### 31. `ios/MellowClock/Scheduling/StopAlarmIntent.swift` (Create)
*   **Type / Scope**: App Intent.
*   **Proposed Changes**: The intent behind the Stop button. If it runs in the app's process, it marks a one-time alarm `userOff` and saves the store. It does nothing else, so a failure cannot affect the alarm sound.

##### 32. `ios/MellowClock/Scheduling/Reconciler.swift` (Create)
*   **Type / Scope**: Sync logic.
*   **Proposed Changes**: Runs the seven-step pass from the Technical Plan. It is serialised: only one pass runs at a time, and a request made during a pass triggers one more pass. It logs each action to `EventLog`.

##### 33. `ios/MellowClock/Scheduling/BlockedAlarmNotifier.swift` (Create)
*   **Type / Scope**: Notifications.
*   **Proposed Changes**: Requests provisional notification permission. Posts a silent local notification with the blocked-alarm message from `PARITY.md` when the Reconciler blocks an alarm while the app is in the background.

##### 34. `ios/MellowClock/Diagnostics/EventLog.swift` (Create)
*   **Type / Scope**: Diagnostics.
*   **Proposed Changes**: Ring buffer of the last 500 events, written to `Application Support/events.jsonl`. Records scheduled, cancelled, sound check result, blocked, imported, rejected and reconcile errors. The user can export it from Settings through the share sheet. Nothing is sent automatically.

##### 35. `ios/MellowClock/UI/AlarmListView.swift` (Create)
*   **Type / Scope**: SwiftUI screen.
*   **Proposed Changes**:
    *   Lists alarms with time, repeat days, label and an on/off toggle.
    *   Blocked alarms show the error banner. Their toggle opens the sound picker instead of turning on.
    *   The "+" button is disabled at 50 alarms.
    *   Shows "Sound available again. Turn alarm on?" when a blocked alarm's sound reappears.

##### 36. `ios/MellowClock/UI/AlarmEditorView.swift` (Create)
*   **Type / Scope**: SwiftUI screen.
*   **Proposed Changes**: Time picker, weekday chips, label field (40 characters max) and sound row. On save, it applies the same-minute rule. If there is a conflict, it shows the message and offers to open the conflicting alarm. Delete alarm.

##### 37. `ios/MellowClock/UI/SoundPickerView.swift` (Create)
*   **Type / Scope**: SwiftUI screen.
*   **Proposed Changes**:
    *   Bundled and imported sounds, each with a preview button that plays the rendered file through `AVAudioPlayer` at media volume.
    *   An "Import sound…" button opens the Files picker.
    *   Swipe to delete an imported sound. If alarms use it, a confirmation dialog appears with the count, then the delete flow from G7 runs.

##### 38. `ios/MellowClock/UI/ImportProgressView.swift` (Create)
*   **Type / Scope**: SwiftUI screen.
*   **Proposed Changes**: Shows progress during import. On rejection, it shows the reason and next step from `PARITY.md`.

##### 39. `ios/MellowClock/UI/OnboardingView.swift` and `SettingsView.swift` (Create)
*   **Type / Scope**: SwiftUI screens.
*   **Proposed Changes**:
    *   Onboarding explains that the alarm starts quietly and the ringer volume sets the loudest point. It then requests AlarmKit authorization and offers a "Test alarm in 1 minute" button.
    *   Settings shows AlarmKit authorization status with a link to system Settings if denied, the export diagnostics button and the licences screen.

##### 40. `ios/MellowClock/Resources/Sounds/mellow_<id>_v1.wav` (Create, generated)
*   **Type / Scope**: Audio assets.
*   **Proposed Changes**: Output of `mellow-render`, committed to the repository and included in the app bundle.

##### 41. `ios/MellowClock/Resources/Localizable.xcstrings` (Create)
*   **Type / Scope**: Strings.
*   **Proposed Changes**: All user-facing text, with error and rejection messages copied word for word from `PARITY.md`. English only in v1.

##### 42. `ios/MellowClockTests/*` (Create)
*   **Type / Scope**: Unit tests (Swift Testing).
*   **Proposed Changes**:
    *   `AlarmRulesTests`:
        *   DST gap and overlap in America/New_York, Europe/London and Australia/Sydney;
        *   same-minute conflicts, including one-time vs repeating;
        *   the 50 limit;
        *   one-time alarms turning off.
    *   `AlarmStoreTests`: round-trip, atomic write, validation against `alarm_store.schema.json`.
    *   `SoundLibraryTests`: the four availability states and mirror restore.
    *   `ReconcilerTests`: against a fake scheduler, covering block, cancel, reschedule and retry.
    *   `ImportPipelineTests`: runs `spec/golden/import_cases/`.

#### Android app (`android/`)

##### 43. `android/settings.gradle.kts`, `android/build.gradle.kts`, `android/gradle/libs.versions.toml` (Create)
*   **Type / Scope**: Build config.
*   **Proposed Changes**:
    *   One `:app` module.
    *   Kotlin, Jetpack Compose (Material 3) and kotlinx.serialization for JSON.
    *   Tests with JUnit and Robolectric.
    *   No other runtime dependencies.

##### 44. `android/app/build.gradle.kts` (Create)
*   **Type / Scope**: Module config.
*   **Proposed Changes**:
    *   `minSdk 33`, `targetSdk` at the current Play requirement, and the application ID.
    *   A Gradle task `copySpec` copies `spec/fade_spec_v1.json` and `spec/sound_catalog.json` into `src/main/assets/` before build.
    *   A second task copies `spec/stems/*.wav` into `res/raw/` under the `androidRaw` names.

##### 45. `android/app/src/main/AndroidManifest.xml` (Create)
*   **Type / Scope**: Manifest.
*   **Proposed Changes**:
    *   Permissions: `USE_EXACT_ALARM`, `POST_NOTIFICATIONS`, `USE_FULL_SCREEN_INTENT`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` (or `_MEDIA_PLAYBACK` per Spike 0), `RECEIVE_BOOT_COMPLETED` and `WAKE_LOCK`.
    *   `AlarmReceiver` and `SystemEventReceiver` are `directBootAware`, not exported, with intent filters for:
        *   `LOCKED_BOOT_COMPLETED` and `BOOT_COMPLETED`;
        *   `TIME_SET`, `TIMEZONE_CHANGED` and `MY_PACKAGE_REPLACED`.
    *   `AlarmService` is `directBootAware`, with `foregroundServiceType`.
    *   `AlarmActivity` has `showWhenLocked`, `turnScreenOn`, `excludeFromRecents` and `directBootAware`.
    *   `MainActivity` is the launcher.

##### 46. `android/app/src/main/java/app/mellowclock/model/Alarm.kt`, `Sound.kt`, `AlarmStoreFile.kt` (Create)
*   **Type / Scope**: Data model.
*   **Proposed Changes**: `@Serializable` data classes matching `alarm_store.schema.json`, with the same field names as iOS. `AlarmState` is a sealed class.

##### 47. `android/app/src/main/java/app/mellowclock/model/AlarmRules.kt` (Create)
*   **Type / Scope**: Domain logic.
*   **Proposed Changes**: Same functions as iOS `AlarmRules.swift`, using `java.time`. For the DST gap, `nextOccurrence` checks `ZoneRules.getTransition(localDateTime)`. If the time falls in a gap, it returns the transition instant, not the library's default shift. In an overlap, it uses the earlier offset.

##### 48. `android/app/src/main/java/app/mellowclock/storage/AlarmStore.kt` (Create)
*   **Type / Scope**: Persistence.
*   **Proposed Changes**:
    *   Reads and writes `alarms.json` in `createDeviceProtectedStorageContext().filesDir` using `AtomicFile`.
    *   Exposes the store as a `StateFlow` for Compose.
    *   On first launch, it moves any file from credential-protected storage (`moveSharedPreferencesFrom`-style file move), to cover future changes.

##### 49. `android/app/src/main/java/app/mellowclock/sounds/SoundLibrary.kt` (Create)
*   **Type / Scope**: Sound management.
*   **Proposed Changes**:
    *   Bundled sounds come from `assets/sound_catalog.json` and `res/raw`.
    *   Imported sounds live in device-protected `files/sounds/`.
    *   `check(sound)` returns the four states; `IOException` or `SecurityException` maps to `unreadable`.
    *   `openForPlayback(sound)` returns a file descriptor or a raw resource.
    *   `delete(sound)` runs after the alarms using it are cancelled.

##### 50. `android/app/src/main/java/app/mellowclock/sounds/ImportPipeline.kt` (Create)
*   **Type / Scope**: Import.
*   **Proposed Changes**: Copies the input from the content URI into a temporary file, then:
    1.  Decodes with `MediaExtractor` and `MediaCodec` to PCM.
    2.  Applies the same checks and processing order as iOS: trim, normalise, make loopable, cap at 10 minutes. It does not apply a fade.
    3.  Writes a WAV under `files/sounds/mellow_<uuid>_v1.wav`.
    4.  Verifies the file and adds the `Sound`.

    It returns the same result and reason codes as iOS. It runs in a coroutine on `Dispatchers.Default` with progress reporting.

##### 51. `android/app/src/main/java/app/mellowclock/sounds/AudioProcessing.kt` (Create)
*   **Type / Scope**: DSP.
*   **Proposed Changes**: Kotlin versions of `trimLeadingSilence`, `measureLoudnessLUFS` (ITU-R BS.1770), `normalise`, `makeLoopable`, `extendByLooping`, `downmixToMono` and WAV encoding. They have the same behaviour as `FadeKit` and are checked against the same `spec/golden/import_cases/`.

##### 52. `android/app/src/main/java/app/mellowclock/scheduling/AlarmScheduler.kt` (Create)
*   **Type / Scope**: AlarmManager adapter.
*   **Proposed Changes**:
    *   `schedule(alarm)` computes the next occurrence with `AlarmRules`, then calls `setAlarmClock(AlarmClockInfo(triggerAt, showIntent), operation)`. The operation is a broadcast to `AlarmReceiver` carrying the alarm ID and the scheduled time, with request code = stable hash of the alarm ID.
    *   `cancel(id)`.

##### 53. `android/app/src/main/java/app/mellowclock/scheduling/AlarmReceiver.kt` (Create)
*   **Type / Scope**: Broadcast receiver.
*   **Proposed Changes**: Starts `AlarmService` with `startForegroundService`, passing the alarm ID and scheduled time. Reschedules the next occurrence of repeating alarms.

##### 54. `android/app/src/main/java/app/mellowclock/scheduling/SystemEventReceiver.kt` (Create)
*   **Type / Scope**: Broadcast receiver.
*   **Proposed Changes**: Runs the Reconciler on boot, time change, time-zone change and package update. Uses `goAsync()` and finishes within the broadcast time limit.

##### 55. `android/app/src/main/java/app/mellowclock/scheduling/Reconciler.kt` (Create)
*   **Type / Scope**: Sync logic.
*   **Proposed Changes**: Same steps as iOS, except that Android cannot list OS alarms, so it re-sets every armed alarm and cancels the request codes of non-armed ones. Serialised with a `Mutex`. Logs to `EventLog`.

##### 56. `android/app/src/main/java/app/mellowclock/ringing/AlarmService.kt` (Create)
*   **Type / Scope**: Foreground service.
*   **Proposed Changes**:
    1.  Calls `startForeground` within 5 seconds, with a full-screen-intent notification (channel `alarm`, importance high, sound off, vibration off).
    2.  Resolves the sound.
        *   If it is absent or invalid: blocks the alarm, shows the error, plays no sound.
        *   If it is unreadable: retries for 5 s, then shows the error without blocking.
        *   Otherwise: starts a looping `MediaPlayer` with `USAGE_ALARM` and applies a `VolumeShaper`. The shaper's curve comes from the Fade Spec table, its duration is 24 s, and it starts at `min(elapsedSinceScheduled, 24 s)`.
    3.  Holds a partial wake lock while ringing.
    4.  Stops on Dismiss or after 3 minutes from the scheduled time. On stop it marks one-time alarms `userOff` and runs the Reconciler.
    5.  Logs scheduled vs actual start time.

##### 57. `android/app/src/main/java/app/mellowclock/ringing/AlarmActivity.kt` (Create)
*   **Type / Scope**: Activity (Compose).
*   **Proposed Changes**: Full-screen alarm screen with time, label and a large Dismiss button, or the error message when the sound is missing. Dismiss sends a stop command to `AlarmService`. The Back button does not dismiss.

##### 58. `android/app/src/main/java/app/mellowclock/ringing/AlarmNotifications.kt` (Create)
*   **Type / Scope**: Notifications.
*   **Proposed Changes**: Creates channels:
    *   `alarm`: high importance, no sound, no vibration (the service plays the audio);
    *   `blocked`: low importance, silent.

    Builds the ringing notification with a Dismiss action, used when full-screen intent is denied, and the blocked-alarm notification.

##### 59. `android/app/src/main/java/app/mellowclock/diagnostics/EventLog.kt` and `HealthCheck.kt` (Create)
*   **Type / Scope**: Diagnostics.
*   **Proposed Changes**:
    *   `EventLog` is the same 500-event ring buffer as iOS, in device-protected storage, with export through the share sheet.
    *   `HealthCheck` reports:
        *   whether notifications are enabled;
        *   `canUseFullScreenIntent()` on API 34+;
        *   Do Not Disturb blocking alarms (`NotificationManager.getCurrentInterruptionFilter` and `NotificationManager.Policy`);
        *   battery optimisation (`isIgnoringBatteryOptimizations`) on Samsung, Xiaomi or OnePlus.

##### 60. `android/app/src/main/java/app/mellowclock/ui/*` (Create)
*   **Type / Scope**: Compose screens.
*   **Proposed Changes**: `MainActivity`, `AlarmListScreen`, `AlarmEditorScreen`, `SoundPickerScreen` (the import button uses `ACTION_OPEN_DOCUMENT` with `audio/*`), `ImportProgressScreen`, `OnboardingScreen`, `SettingsScreen` (health check warnings with buttons to the relevant system settings) and `LicencesScreen`. Behaviour matches the iOS screens (files 35–39).

##### 61. `android/app/src/main/res/values/strings.xml` (Create)
*   **Type / Scope**: Strings.
*   **Proposed Changes**: All user-facing text. Error and rejection messages are copied word for word from `PARITY.md`.

##### 62. `android/app/src/test/java/app/mellowclock/*` (Create)
*   **Type / Scope**: Unit tests (JUnit, Robolectric).
*   **Proposed Changes**:
    *   `AlarmRulesTest`: same cases as iOS.
    *   `AlarmStoreTest`: includes schema validation.
    *   `SoundLibraryTest`: the four states.
    *   `ReconcilerTest`: with a fake `AlarmManager`.
    *   `FadeShaperTest`: `VolumeShaper` points within ±0.5 dB of `spec/golden/gain_table_v1.csv`, and the late-start offset.
    *   `ImportPipelineTest` / `AudioProcessingTest`: runs `spec/golden/import_cases/`.

##### 63. `android/app/src/androidTest/java/app/mellowclock/AlarmFlowTest.kt` (Create)
*   **Type / Scope**: Instrumented test.
*   **Proposed Changes**: On an emulator:
    1.  Schedules an alarm 1 minute ahead.
    2.  Waits for `AlarmService` to start.
    3.  Checks the notification and activity appear.
    4.  Dismisses the alarm.
    5.  Checks that the one-time alarm turned off.

    A second test deletes the sound file before firing and checks that the error appears with no `MediaPlayer` started.

#### Design documentation

##### 64. `docs/designs/mellowclock.md` (Create)
*   **Type / Scope**: Documentation.
*   **Proposed Changes**: The final version of this design document.

### Verification Plan

*   **Compilation/Build**:
    *   `swift build` in `tools/renderer/`.
    *   `xcodebuild -project ios/MellowClock.xcodeproj -scheme MellowClock build`.
    *   `./gradlew assembleDebug` in `android/`.
*   **Unit Tests**:
    *   `swift test` in `tools/renderer/`.
    *   `xcodebuild test -scheme MellowClock -destination 'platform=iOS Simulator,name=iPhone 17'`.
    *   `./gradlew test`.
*   **Static Analysis & Linting**: `./gradlew lint` (warnings as errors for `MissingPermission` and `ExactAlarm` checks), SwiftLint is not adopted (no third-party tools), Xcode's static analyzer runs in CI (`xcodebuild analyze`).
*   **Test Coverage Requirement**: 90%+ line coverage for `AlarmRules`, `Reconciler`, `SoundLibrary` and `AudioProcessing`/`FadeKit` on both platforms. UI code is not measured.
*   **Spec checks**: CI validates the `spec/` JSON files against their schemas and runs `tools/check_shipped_sounds.sh`.
*   **E2E/Integration**:
    *   Android instrumented `AlarmFlowTest`.
    *   Every row of `spec/PARITY.md` passes on the device matrix:
        *   iPhone on iOS 26.1 and current;
        *   Pixel and Samsung on Android 14 and current;
        *   one Xiaomi or OnePlus device.
    *   Each manual row records the date and device in `spec/PARITY.md`.
*   **Real-night beta**: at least 10 testers on TestFlight and Play closed testing for 2 weeks. Every report of a missed or wrong alarm is traced with the exported event log before release.
