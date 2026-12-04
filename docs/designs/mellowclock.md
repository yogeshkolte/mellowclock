# MellowClock: Gentle-Fade Alarm Clock for iOS and Android

*   **Author:** Yogesh
*   **Status:** Proposed (revised after Goldfish review)
*   **Date:** 2026-11-29

--------------------------------------------------------------------------------

## Overview

MellowClock is a free alarm clock app with two separate native codebases: an iOS app (Swift, SwiftUI) and an Android app (Kotlin, Jetpack Compose). Version 1 does one thing: it wakes the user with a sound that starts quietly at the alarm time and rises to full volume over 24 seconds.

*   **iOS (26.1 and later).** Alarms are scheduled through Apple's AlarmKit, so they ring like the built-in Clock app, including in silent mode and Focus. Developer reports say AlarmKit gives apps no volume control, so the fade is built into each 30-second sound file: 24 seconds rising, then about 4.5 seconds at full volume and a 1-second dip before the loop (author decision D1). AlarmKit loops the file until the user dismisses it (Q1).
*   **Android (13 / API 33 and later).** Alarms are scheduled with `AlarmManager.setAlarmClock()`. A foreground service plays an un-faded, loopable version of the sound and raises the player's own volume over 24 seconds, then holds at full volume. Playback uses Media3 `ExoPlayer`, which loops without the gap `MediaPlayer` leaves (Spike 0, Galaxy F17). The app never changes the user's alarm-volume setting.

The app ships four nature sounds (birds, ocean waves, flowing water, chimes). Importing your own audio is deferred to a later release (author decision D3); version 1.0 ships with the four bundled sounds only. The alarm can only be dismissed (no snooze). It stops by itself 3 minutes after the scheduled alarm time, and it does not vibrate (iOS: Q3).

If an alarm's sound file is missing or damaged, the app plays no alarm sound and shows an error on screen (iOS: Q2).

iOS behaviours tagged with a question number (Q#) depend on Apple's AlarmKit and are pending Spike 0, the device test that runs before any app code. The Risks & Mitigations section lists what happens if a test fails.

## The Problem

The iOS Clock app's alarms play at full ringer volume from the first second, which wakes the user abruptly. iOS's own gentler option (the Sleep schedule's wake-up sounds) cannot use custom sounds and gives no control over how the sound rises.

Third-party apps on iOS could not ring like a real alarm until iOS 26 added AlarmKit. Developer reports say AlarmKit plays at the ringer volume and does not let an app change the volume while it plays. The fade must therefore be built into the sound itself.

On Android, the stock Clock app has a separate "gradually increase volume" setting, but it ships no nature sounds and does not fade a user's own sound the same way the iOS app would. A user who moves between platforms, or a household with both, gets different alarms.

**Proposed solution:** an alarm-only app that:
*   starts every alarm quietly at the set time and reaches full volume 24 seconds later, using a fade built into the file (iOS) or a live player-volume ramp (Android);
*   follows one shared Fade Spec, so the first 24 seconds sound the same on both platforms;
*   ships nature sounds and lets users bring their own, processed into the same fade.

## Goals

*   **G1. On-time alarms.** Each alarm starts within 2 seconds of the set time, through the platform alarm mechanism (AlarmKit on iOS; `setAlarmClock()` plus a full-screen alarm screen on Android).
*   **G2. The fade.** From the alarm time, the sound rises from 24 dB below peak to peak over 24 seconds, following the Fade Spec curve within ±1 dB per 1-second window. After that:
    *   iOS: about 4.5 seconds at peak and a 1-second dip (author decision D1), then the file loops and the fade restarts from quiet each loop (Q1).
    *   Android: holds at peak.
*   **G3. Dismiss and auto-stop.** The user can dismiss the alarm. No snooze. The alarm stops by itself 3 minutes after the scheduled alarm time if not dismissed. No vibration. (iOS: Q3.)
*   **G4. Bundled sounds.** Birds, ocean waves, flowing water and chimes, normalised to one loudness target.
*   **G5. Imported sounds. Deferred to v1.1 (author decision D3, 2026-11-30): v1.0 ships with the bundled sounds only, to release sooner.** Users can import audio through the Files app (iOS) or the system document picker (Android). The app copies the file in, processes it on the device, and either accepts it or rejects it with a reason and a next step.
*   **G6. Missing-file rule.** If an alarm's sound is absent or damaged, no alarm sound plays and the user sees an on-screen error naming the alarm and the sound. A file that cannot be read yet (before the first unlock after a reboot) is not treated as missing: the alarm keeps retrying the file until it can play it or auto-stops. (iOS: Q2, Q4.)
*   **G7. Safe deletion.** Deleting a sound that alarms use asks for confirmation, turns those alarms off (blocked state), and only then deletes the file.
*   **G8. Alarm rules.**
    *   Repeat: "once" or any set of weekdays. A one-time alarm turns itself off after it rings.
    *   Optional label, up to 40 characters.
    *   At most 50 alarms.
    *   No two `armed` alarms ring at the same minute on the same day.
    *   Alarms follow local wall-clock time across daylight saving changes and time-zone changes. A time inside the skipped spring hour rings at the first valid minute after it; a time inside the repeated autumn hour rings once, at the earlier of the two instants.
*   **G9. Cross-platform parity.** Both apps meet a written parity contract (`spec/PARITY.md`): sound list, start time, fade curve over the first 24 s, loudness target, dismiss-only, auto-stop, no vibration, alarm rules, import rules, missing-file rule. Each item has a test.
*   **G10. Claim limits.** In-app text (onboarding, store listing copy written in this project) describes "gentle" as a less abrupt start. It makes no claims about alertness or health.

## Non-Goals

*   A loud backup alarm, failsafe, or any handling of oversleeping.
*   Snooze.
*   Vibration.
*   Fades longer than 24 seconds, or a user-adjustable fade length.
*   Playing a substitute sound when an alarm's sound file is missing.
*   Sleep sounds, sleep tracking, smart wake windows, breathing content.
*   iOS before 26.1, Android before 13, or any background-audio fallback.
*   In v1.0: importing any sound (G5, deferred to v1.1 by decision D3). The data model, the shared spec and `FadeKit` keep the import parts so v1.1 adds only UI and wiring.
*   Importing DRM-protected or streaming tracks (Apple Music, Spotify, YouTube Music).
*   Changing the user's system alarm or ringer volume.
*   Identical loudness on both platforms (the peak depends on each phone's volume setting).
*   Ads, analytics, network access or any third-party SDK in v1.
*   Marketing positioning and product success metrics (author decision). An engineering release gate is defined under Non-Functional Requirements.
*   A shared cross-platform codebase (author decision: two separate native codebases).

## Open Questions

Q1–Q8 are answered by Spike 0 (Q1–Q7 on iOS, Q8 on Android). Q9 and Q10 were author decisions and are now settled.

*   **Q1 (Spike 0): Does AlarmKit loop a 30-second custom sound until dismissed on iOS 26.1+?** Forum reports say yes from 26.1. If not, the iOS concept is revised before more work (Spike 0 table). **Answered 2026-11-30 (iPhone 16 Pro, iOS 27.2.1): yes.** The alarm rang within 0.13 s of the set time, the fade rose over about 24 s, and the file looped with the fade restarting until Stop.
*   **Q2 (Spike 0, deferred to v1.1 by D3): What does AlarmKit play if the named sound file is missing, empty or damaged when the alarm fires?** Only imported files can go missing, so this waits for the import release. If it plays the system default sound, G6 cannot be met when the file is lost while the app is not running (Risks row 1).
*   **Q3 (Spike 0): Can an AlarmKit alarm stop itself 3 minutes after its scheduled time, and can its vibration be turned off?** If not, each becomes a known iOS exception to G3 (Risks row 4). **Answered 2026-11-30: no to both.** The SDK has no option for either, and on the iPhone the alarm kept ringing (no auto-stop seen in 2 minutes) and vibrated. Both are known iOS exceptions (PAR-07, PAR-08, Risks row 4).
*   **Q4 (Spike 0): Can AlarmKit read a sound file before the first unlock after a reboot, and under which iOS file protection setting?** For v1.0 (D3) only the bundled-sound case matters: does an alarm with a bundled sound ring before the first unlock? The file-protection part waits for v1.1. If only under `none`, alarm sound files use `none` (Risks row 10).
*   **Q5 (Spike 0): Does AlarmKit accept a file of 29.5 s and of 30.0 s, and in which formats (LPCM `.wav`, `.caf`)?** If a length or format is rejected, the renderer uses the longest accepted length and an accepted format.
*   **Q6 (Spike 0): Do AlarmKit alarms survive an app update, a backup restore to a new iPhone, and "Offload Unused Apps"?** If not, the Reconciler reschedules on the next launch (Risks row 2).
*   **Q7 (Spike 0): When AlarmKit's relative schedule falls in a skipped or repeated daylight-saving hour, or the time zone changes, when does it ring?** It should match the app's rule (first valid minute after a skipped hour; earlier instant in a repeated hour; same clock time after a time-zone change).
*   **Q8 (Spike 0): Is the `systemExempted` foreground service type allowed for an app holding `USE_EXACT_ALARM` on Android 14+, and does Play accept it for an alarm clock?** If not, `mediaPlayback` is used.
*   **Q9 (settled, author decision D1, 2026-11-29): How long does the iOS file hold at peak?** Keep the 29.5 s file with the 24 s ramp and 1 s end release, so the hold is about 4.5 s. This replaces the "about 6 s" in decision R3-1. Rejected: a 31 s file (it works only if Q5 shows AlarmKit plays a file longer than 30 s in full) and removing the end release (each loop would cut hard from peak to the floor).
*   **Q10 (settled, author decision D2, 2026-11-29): Does the iOS app do any background work?** No. The iOS app declares no background modes and runs the Reconciler only when it is open. A sound that goes missing while the app is closed is found the next time the user opens the app. `BlockedAlarmNotifier` is removed, and the iOS app never asks for notification permission (Risks row 7).

## Critical User Journeys (CUJs)

### CUJ 1: Wake up to a bundled sound

*   **Given**: The user has an `armed` weekday alarm at 7:00 with "Birds". The phone is locked and in silent mode (iOS) or Doze (Android).
*   **When**: The clock reaches 7:00.
*   **Then**: The birds sound starts quietly at 7:00 and reaches full volume at about 7:00:24. On iOS the file loops; on Android it holds at full volume. There is no vibration. The user taps Dismiss and the sound stops. The alarm stays `armed` for the next weekday.

### CUJ 2: Nobody dismisses the alarm

*   **Given**: An alarm scheduled for 7:00 is ringing.
*   **When**: The clock reaches 7:03 with no dismissal.
*   **Then**: The alarm stops. A one-time alarm turns itself off. A repeating alarm stays scheduled for its next day.

### CUJ 3: Import a custom sound (v1.1, deferred by D3)

*   **Given**: The user has an audio file in the Files app or on the phone.
*   **When**: The user picks it from the Sound sheet's "Import sound" button.
*   **Then**: The app copies and processes the file. On success, the sound appears under "Your sounds" with a preview, and the user can pick it for an alarm. On failure, the Sound sheet shows the rejection message from the Rejections list (Import pipeline) for that case. Nothing is saved.

### CUJ 4: Delete a sound that alarms use (v1.1, deferred by D3)

*   **Given**: The imported sound "MyTrack" is used by two alarms.
*   **When**: The user deletes "MyTrack".
*   **Then**: The app says "This sound is used by 2 alarms. They will be turned off." On confirmation it turns both alarms off (`blocked`, reason `deleted`), cancels them with the system, then deletes the file. Each alarm shows: "Morning alarm is off: its sound 'MyTrack' was deleted. Choose another sound."

### CUJ 5: Sound file goes missing without the user deleting it in the app (v1.1, deferred by D3: in v1.0 every sound is in the app bundle, which cannot lose a file)

*   **Given**: An `armed` alarm whose sound file has disappeared (for example after a restore to a new phone).
*   **When**: The user opens the app, or (Android) the alarm fires.
*   **Then**: The app marks the alarm `blocked` (reason `absent`) and shows: "Morning alarm is off: its sound 'MyTrack' can't be found. Choose another sound." On Android at fire time, the alarm screen shows the same message and plays no sound. On iOS, if the app was not opened before the alarm time, AlarmKit fires anyway (Q2, Risks row 1).

### CUJ 6: Phone restarts overnight

*   **Given**: An `armed` alarm for 7:00. The phone installs an update and restarts at 3:00, and the user does not unlock it.
*   **When**: The clock reaches 7:00.
*   **Then**: The alarm rings normally with its sound and fade (iOS: Q4). The app does not treat the not-yet-readable storage as a missing file.

### CUJ 7: Daylight saving change

*   **Given**: A daily 2:30 alarm and a daily 7:00 alarm, and tonight the clocks jump from 2:00 to 3:00.
*   **When**: The night passes.
*   **Then**: The 2:30 alarm rings at 3:00, the first valid minute after the jump, and rings at 2:30 again the next day. The 7:00 alarm rings at 7:00 local time.

### CUJ 8: Two alarms at the same time

*   **Given**: An `armed` alarm exists for weekdays at 7:00.
*   **When**: The user tries to save another alarm for Monday at 7:00, or turns on an off alarm set for Monday at 7:00.
*   **Then**: The app does not arm it. It says an alarm already rings at 7:00 on Monday and offers to open that alarm.

## Technical Plan (Architecture)

### Repository layout

Both apps live in this repository as two separate codebases with no shared code. What they share is data: the Fade Spec, the sound catalogue, the source sounds and the test vectors.

```text
mellowclock/
├── spec/                 Shared data and documents (no code)
│   ├── fade_spec_v1.json     The fade curve as a gain table, plus every import and format threshold
│   ├── sound_catalog.json    Bundled sound IDs, names, file names, hashes, licences
│   ├── stems/                Un-faded, loopable 29.5 s source sounds (one per bundled sound)
│   ├── golden/               Expected values for tests, computed independently from the formula
│   └── PARITY.md             The parity contract: one numbered test case per row
├── tools/
│   ├── renderer/         Swift package: FadeKit library + mellow-render CLI (renders iOS alarm files)
│   └── golden/           make_golden.py: computes spec/golden/ values from the formula
├── spike/                Spike 0 test apps and RESULTS.md
├── ios/                  Xcode project (Swift, SwiftUI, AlarmKit)
└── android/              Gradle project (Kotlin, Jetpack Compose)
```

The iOS build-time renderer and the iOS on-device import code use the same Swift `FadeKit` library, so bundled and imported iOS files are made by one implementation. Android does not render fades. It reads the same `fade_spec_v1.json` gain table to build its live volume ramp.

### The Fade Spec (shared)

`spec/fade_spec_v1.json` is the single definition of the fade and of every import threshold. Both apps and the renderer read it; none hard-code the numbers.

| JSON key | v1 value |
| :-- | :-- |
| `version` | 1 |
| `rampSeconds` (T) | 24 |
| `floorDb` (F) | -24 |
| `curve` | `"linear-db"`: `gain_dB(t) = F × (1 − t/T)` for 0 ≤ t ≤ T, then 0 dB. Amplitude = 10^(gain_dB / 20). |
| `table` | `gain_dB` sampled every 0.5 s from 0 to 24 s (49 points). Used by the renderer and the golden tests. Android's `FadeShaper` uses the formula directly (every 50 ms). `android_shaper_v1.csv` records the 16-point `VolumeShaper` alternative tried in Spike 0, kept for reference. |
| `clipSeconds` | 29.5 (the iOS alarm file length and the Android stem length; see Q5 and decision D1) |
| `iosStartFadeMs` | 10 (avoids a click at the start of each loop) |
| `iosEndReleaseMs` | 1000 (dips toward the floor at the end so the loop sounds like a dip, not a cut; decision D1) |
| `sampleRateHz`, `channels`, `bitDepth` | 24000, 1, 16 (WAV, about 1.4 MB per 29.5 s clip) |
| `loudnessLufs`, `truePeakDbtp` | -16 integrated (ITU-R BS.1770, whole clip), -1 |
| `normaliseRule` | Apply gain to reach -16 LUFS, then a true-peak limiter at -1 dBTP |
| `silenceThresholdDbfs` | -50 (leading samples below this are trimmed; a clip whose loudest sample is below it is "silent") |
| `minSecondsAfterTrim` | 3 |
| `loopCrossfadeMs` | 150 |
| `maxImportBytes`, `importCapBytes` | 52428800 (50 MB), 209715200 (200 MB) |

### Data model (both apps)

Each app stores one JSON file, `alarms.json`, written atomically (write to a temporary file, then rename). Fifty alarms and a few dozen imported sounds take a few kilobytes, so a database is not needed (Alternative M). The exact encoding below is the contract: both apps hand-write their encoders and are tested against the same fixture, `spec/golden/alarm_store_v1.json`.

```json
{
  "schemaVersion": 1,
  "alarms": [
    {
      "id": "3f2c1e4a-8b7d-4c1e-9f00-2a6b5c4d3e21",
      "hour": 7,
      "minute": 0,
      "repeatDays": ["mon", "tue", "wed", "thu", "fri"],
      "label": "Work",
      "soundId": "birds",
      "state": "blocked",
      "blockedReason": "deleted",
      "blockedSoundName": "MyTrack",
      "nextFireAt": null,
      "createdAt": "2026-11-29T21:04:11Z",
      "updatedAt": "2026-11-30T06:58:02Z"
    }
  ],
  "sounds": [
    {
      "id": "b1d0e9a2-5c3f-4a7e-8d61-0f9e8c7b6a54",
      "displayName": "Rain on tent",
      "fileName": "mellow_b1d0e9a2-5c3f-4a7e-8d61-0f9e8c7b6a54_v1.wav",
      "durationMs": 29500,
      "createdAt": "2026-11-29T21:00:00Z"
    }
  ]
}
```

| Field | Format | Notes |
| :-- | :-- | :-- |
| `id` | Lower-case UUID string | Also the AlarmKit alarm ID on iOS. |
| `hour`, `minute` | Integers 0–23, 0–59 | Local wall-clock time. |
| `repeatDays` | Array of `"mon"`…`"sun"` | Empty array = one-time. Each app maps its own weekday numbering to these strings. |
| `label` | String ≤ 40 characters, or `null` | |
| `soundId` | String | A bundled ID from `spec/sound_catalog.json` (`"melody"`, `"strings"`, `"ambient"`, `"kalimba"`, `"keys"`, `"marimba"`, `"guitar"`) or an imported sound's UUID. Never a file path. New alarms default to `"guitar"`. |
| `state` | `"armed"`, `"userOff"` or `"blocked"` | One notation everywhere in this document. |
| `blockedReason` | `"absent"`, `"invalid"`, `"deleted"` or `null` | Non-null only when `state` is `"blocked"`. |
| `blockedSoundName` | String or `null` | The sound's display name when it was blocked, so the banner can name a deleted sound. |
| `nextFireAt` | ISO-8601 UTC string or `null` | When the OS alarm is set to ring. Set on every schedule; `null` when not scheduled. |
| `createdAt`, `updatedAt` | ISO-8601 UTC strings | |
| `sounds[]` | Imported sounds only | Bundled sounds come from `sound_catalog.json`. The version suffix `_v1` in `fileName` is the Fade Spec version the file was made with. |

### Alarm states and transitions (both apps)

| From | To | Trigger | Checks |
| :-- | :-- | :-- | :-- |
| `armed` | `userOff` | User turns the switch off; a one-time alarm's `nextFireAt` has passed | None |
| `armed` | `blocked` | The Reconciler finds the sound `absent` or `invalid`; the user deletes the sound (reason `deleted`) | None |
| `blocked` | `armed` | User picks another sound (the blocked card or switch opens the Sound sheet) | Same-minute rule |
| `blocked` | `armed` | The sound is found again (`absent`/`invalid` only) and the user taps "Sound available again. Turn alarm on?" | Same-minute rule |
| `userOff` | `armed` | User turns the switch on, or saves the alarm in the editor | Same-minute rule |

Only the Reconciler and the user's own actions in the app change `state`. Every transition saves the store, then runs a Reconciler pass.

### Alarm rules (both apps)

*   **Next occurrence.** Computed in the app from `hour`, `minute`, `repeatDays` and the current time zone, and saved in `nextFireAt` when scheduled. A one-time alarm saved after its time today is set for tomorrow.
*   **Daylight saving.**
    *   If the local time falls in a skipped hour (spring), the alarm rings at the transition instant, which is the first valid minute after the jump. Common date libraries do not do this by default; for example, Java's `ZonedDateTime.of` moves 2:30 to 3:30. The code handles the gap explicitly.
    *   If the local time falls in a repeated hour (autumn), the alarm rings at the earlier of the two instants.
    *   On iOS, AlarmKit's relative schedule decides this; Spike 0 checks that it matches (Q7). The custom gap rule is written for Android, and for iOS only if Q7 shows AlarmKit differs.
*   **Time-zone change.** Alarms keep their local wall-clock time. Android reschedules on `TIMEZONE_CHANGED`. iOS uses AlarmKit's relative schedule for both one-time and repeating alarms, because a fixed schedule is an absolute moment and would ring at the old moment after a time-zone change (Q7).
*   **Same-minute rule.** Before any alarm becomes `armed` (state table above), the app rejects it if another `armed` alarm rings at the same hour and minute on any shared day. A one-time alarm conflicts with a repeating alarm if its next occurrence falls on one of that alarm's days.
*   **Limit.** At most 50 alarms. The "+" button is disabled at 50 with the message "You can have up to 50 alarms."
*   **After ringing.** A one-time alarm becomes `userOff` once its `nextFireAt` has passed (applied by the Reconciler). A repeating alarm is scheduled for its next occurrence.

### Sound check (both apps)

Each sound resolves to one of four states, checked in this order:

| State | Meaning | Effect on alarms |
| :-- | :-- | :-- |
| `absent` | The file does not exist (checked first, with an existence check, not by catching a read error) | Alarms using it become `blocked`, reason `absent` |
| `invalid` | The file has zero bytes, or its WAV header does not decode | Alarms using it become `blocked`, reason `invalid` |
| `unreadable` | Any other I/O or security error (for example before first unlock) | None. Logged; retried on the next pass, or every second at fire time (Android) |
| `available` | Otherwise | None |

The check reads only the file's existence, size and header, so it takes milliseconds and is safe at fire time. There is no hashing at runtime. Bundled files are verified by hash at build time only (CI).

### Event log (both apps)

Each app keeps the last 500 events in `events.jsonl`, one JSON object per line: `{"ts": "<ISO-8601 UTC>", "type": "<type>", "alarmId": "<uuid>|null", "soundId": "<id>|null", "detail": "<text>"}`. Types: `scheduled`, `cancelled`, `scheduleFailed`, `fired` (Android only, with scheduled and actual times in `detail`), `soundCheck`, `blocked`, `dismissed` (Android only), `autoStopped` (Android only), `imported`, `importRejected`, `reconcileAborted`. The user can export it from Settings through the share sheet. Nothing is sent automatically. The iOS app does not run when AlarmKit fires, so iOS fire times are not logged (Risks row 8).

### iOS app

```text
 SwiftUI screens: AlarmList, AlarmEditor, SoundPicker, ImportSound, Settings, Onboarding
        │
        ▼
 AlarmStore (alarms.json) ◄──► Reconciler ──► AlarmScheduler ──► AlarmKit (AlarmManager)
        │                          │                                     │
        ▼                          ▼                                     ▼  at alarm time (app not running)
 SoundLibrary ◄── ImportPipeline   EventLog                     System alarm UI plays the sound:
        │              │                                        bundled → app bundle file
        │              ▼                                        imported → Library/Sounds/mellow_<uuid>_v1.wav
        │         FadeKit (shared with tools/renderer)          loops; Stop button
        ▼
 Library/Sounds/ (imported alarm files)
```

*   **Storage.**
    *   The alarm store lives at `Application Support/alarms.json`, file protection `completeUntilFirstUserAuthentication`.
    *   Each imported sound is one file, `Library/Sounds/mellow_<uuid>_v1.wav`, which AlarmKit plays directly. There is no second copy.
    *   Bundled sounds are played from the app bundle, at the bundle root (Spike 0 checks that AlarmKit finds them there).
    *   Alarm sound files use `completeUntilFirstUserAuthentication`, unless Spike 0 shows AlarmKit needs `none` to play before first unlock (Q4).
    *   All MellowClock files in `Library/Sounds/` are prefixed `mellow_` so they cannot clash with other sound files.
*   **AlarmScheduler** wraps `AlarmManager.shared`. It:
    *   requests AlarmKit authorization once, during onboarding;
    *   schedules each `armed` alarm with a relative schedule: no recurrence for one-time alarms, weekly recurrence on its days for repeating alarms;
    *   sets the alert sound to the file name and uses the iOS 26.1 `Alert(title:)` initializer with no secondary button; the system draws the Stop button itself (the `stopButton` initializer is deprecated in 26.1);
    *   does not set an auto-stop time or vibration: the AlarmKit SDK has no option for either (Spike 0 SDK check, Q3; device confirmation pending), so both are expected iOS exceptions to G3;
    *   uses the app's alarm `id` as the AlarmKit alarm ID, so the store and AlarmKit match one-to-one.

    If `schedule()` throws, the alarm stays `armed`, a `scheduleFailed` event is logged, the alarm list shows "Morning alarm could not be set. MellowClock will try again.", and the next Reconciler pass retries.
*   **The Stop button** only stops the alarm. The app does not write the store when it is tapped; the Reconciler turns past one-time alarms off on the next pass, using `nextFireAt`. If AlarmKit requires an intent for the button, it is a `LiveActivityIntent` that never writes the store.
*   **Reconciler** runs on launch, on return to the foreground, and after any alarm or sound change. Passes never overlap: a request during a pass triggers one more pass after it. One pass:
    1.  Loads the store. If the file does not exist, the store is empty (first launch). If it cannot be read, fails to decode, or has a newer `schemaVersion`, the pass stops without scheduling or cancelling anything and logs `reconcileAborted`.
    2.  Checks AlarmKit authorization. If it is missing, the alarm list shows "Alarms can't ring: allow alarms for MellowClock in Settings" and the pass stops before step 6.
    3.  Turns off one-time alarms whose `nextFireAt` has passed (`userOff`).
    4.  Checks the sound of every `armed` and `blocked` alarm. A `blocked` alarm whose sound is now `available` (reasons `absent` and `invalid` only) shows the "Sound available again" prompt.
    5.  Moves `armed` alarms whose sound is `absent` or `invalid` to `blocked`, recording `blockedSoundName`.
    6.  Lists `AlarmManager.shared.alarms`, cancels every AlarmKit alarm that is not `armed` in the store, then schedules every `armed` alarm AlarmKit does not have, and saves `nextFireAt`.
    7.  Leaves failed cancels for the next pass.
*   **No background work** (author decision D2). The iOS app has no background modes and no notifications of its own. A blocked alarm is shown on the alarm list the next time the app is opened.

### Android app

```text
 Compose screens: AlarmList, AlarmEditor, SoundPicker, ImportSound, Settings, Onboarding
        │
        ▼
 AlarmStore (alarms.json, device-protected) ◄──► Reconciler ──► AlarmScheduler ──► AlarmManager.setAlarmClock()
        ▲                                           ▲                                      │
 SystemEventReceiver ──────────────────────────────┘                                      │ at alarm time
 (LOCKED_BOOT_COMPLETED, BOOT_COMPLETED, TIME_SET,                                         ▼
  TIMEZONE_CHANGED, MY_PACKAGE_REPLACED)                                        AlarmReceiver
                                                                                         │
                                                                                         ▼
                                       AlarmService (foreground) ── sound check ──► absent/invalid → error, no sound
                                         │ ExoPlayer looping (REPEAT_MODE_ONE), USAGE_ALARM   unreadable → retry every 1 s
                                         │ FadeShaper (player volume from the Fade Spec formula every 50 ms, late start aware)
                                         │ auto-stop at scheduled time + 3 min, no vibration
                                         ▼
                              Alarm notification (CATEGORY_ALARM, full-screen) ──► AlarmActivity (Dismiss)
```

*   **Direct boot.** `AlarmReceiver`, `SystemEventReceiver`, `AlarmService` and `AlarmActivity` are all `directBootAware`. Everything they read lives in device-protected storage (`createDeviceProtectedStorageContext()`): the store, imported stems (`files/sounds/mellow_<uuid>_v1.wav`) and the event log. Bundled stems are in `res/raw`, which is always readable.
*   **Permissions.**
    *   `USE_EXACT_ALARM` (granted at install on Android 13+ for alarm clock apps).
    *   `POST_NOTIFICATIONS`. Saving an alarm requires it: if it is denied, the editor says "MellowClock needs notifications to show the alarm and its Dismiss button" and links to the app's notification settings. Without it a ringing alarm could not be dismissed.
    *   `USE_FULL_SCREEN_INTENT` (checked with `canUseFullScreenIntent()` on Android 14+; if denied, Dismiss is in the notification).
    *   `FOREGROUND_SERVICE` plus `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` (or `FOREGROUND_SERVICE_MEDIA_PLAYBACK` if Q8 fails), declared in the Play Console.
    *   `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`.
*   **AlarmScheduler** keeps exactly one OS alarm per `armed` alarm: its next occurrence, set with `setAlarmClock()`. The `PendingIntent` uses `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`, carries the alarm ID in its data URI (`mellowclock://alarm/<uuid>`) and the scheduled time as an extra, so re-setting it always replaces the old extra. Deleting or turning off an alarm cancels its `PendingIntent` before the store is saved.
*   **AlarmReceiver** checks that the alarm ID is `armed` in the store; if not, it logs and does nothing. Otherwise it starts `AlarmService` as a foreground service and schedules a repeating alarm's next occurrence.
*   **AlarmService.**
    1.  Calls `startForeground` with the foreground service type and an alarm notification (`CATEGORY_ALARM`, full-screen intent, ongoing, channel with no sound and no vibration).
    2.  Runs the sound check. If the sound is `absent` or `invalid`, it marks the alarm `blocked`, shows the error on the alarm screen and plays no sound. If it is `unreadable`, it retries once a second; when it becomes readable, playback starts at the right point on the curve.
    3.  Plays the stem with Media3 `ExoPlayer` (`REPEAT_MODE_ONE`, audio attributes `USAGE_ALARM`, `CONTENT_TYPE_SONIFICATION`, no audio focus handling). Spike 0 on a Galaxy F17 (Android 17) found `MediaPlayer` looping leaves an audible gap at the loop point and `ExoPlayer` does not.
    4.  `FadeShaper` sets the player's volume from the Fade Spec formula: every 50 ms it computes `gain_dB` for the time since the scheduled alarm time and sets `player.volume` to its amplitude, on the playback thread. Steps are at most 0.05 dB apart, which is inaudible. `ExoPlayer` has no `VolumeShaper` (that API is for `MediaPlayer` and `AudioTrack`), so the app steps the volume itself. A late start begins at the right point on the curve. Once 24 s have passed, the volume is 1.0 and the stepping stops.
    5.  Holds at peak until Dismiss or until 3 minutes after the scheduled alarm time, also on the error screen. It never vibrates. It never calls `setStreamVolume`.
    6.  Requests audio focus `AUDIOFOCUS_GAIN_TRANSIENT`. During a phone call, the platform's own behaviour applies.
    7.  `onStartCommand` returns `START_REDELIVER_INTENT`, so a restarted service gets the alarm ID and scheduled time back and resumes the curve; it never restarts from the floor.
    8.  If a second alarm fires while one is ringing, the first stops (logged as `autoStopped`) and the second starts its own ring.
*   **AlarmActivity** shows the time, the label and a Dismiss button, or the error message when the sound is missing. It uses `setShowWhenLocked(true)` and `setTurnScreenOn(true)`. Back does not dismiss.
*   **Reconciler.** Same order as iOS. Android cannot list scheduled alarms, so step 6 re-sets every `armed` alarm's `PendingIntent` (which replaces it) and cancels the `PendingIntent` of every alarm that is not `armed`. It runs on launch, on foreground, after changes, and from `SystemEventReceiver`.
*   **Settings screen (health check).** Shows a warning when any of these is true:
    *   notifications are denied;
    *   full-screen intent is denied;
    *   Do Not Disturb blocks alarms (`getConsolidatedNotificationPolicy()`, `PRIORITY_CATEGORY_ALARMS`);
    *   battery optimisation is on for a manufacturer known to kill background apps (Samsung, Xiaomi, OnePlus).

    Each warning links to the matching system screen (`ACTION_APP_NOTIFICATION_SETTINGS`, `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`, `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`).

### Import pipeline (both apps)

Both apps run the same steps in the same order. Every number comes from `fade_spec_v1.json`.

1.  **Size and cap.** Reject if the file is larger than `maxImportBytes`, or if imported sounds would exceed `importCapBytes` (counting the 1.4 MB output file).
2.  **Copy in** to a temporary file. iOS uses `.fileImporter` with security-scoped access to the picked URL; Android reads the `ACTION_OPEN_DOCUMENT` content URI.
3.  **Decode** to PCM, streaming, keeping at most the first 5 minutes of audio. iOS uses `AVAudioFile` and `AVAudioConverter`; Android uses `MediaExtractor` and `MediaCodec`. Reject as `drm` if the file is copy-protected, `unreadable` if it fails to open.
4.  **Downmix** to mono and **resample** to `sampleRateHz`.
5.  **Trim** leading samples below `silenceThresholdDbfs`.
6.  **Check** the result: `silent` if no sample reaches the threshold; `tooShort` if less than `minSecondsAfterTrim` remains.
7.  **Excerpt** the first `clipSeconds` from the trim point; a shorter clip is extended by looping with a `loopCrossfadeMs` crossfade.
8.  **Normalise** with `normaliseRule`.
9.  **Make loopable**: crossfade the end into the start over `loopCrossfadeMs`.
10. **[iOS only] Apply the fade** (start fade, 24 s ramp, hold, end release).
11. **Encode** 16-bit WAV under a new unique name.
12. **Verify** by decoding again: length within 10 ms of `clipSeconds`, peak below 0 dBFS, not silent. Reject as `verifyFailed` otherwise. Then add the sound to the store.

**Rejections** (one enum, `ImportRejection`, and one message each, shared through `PARITY.md`):

| Code | Message |
| :-- | :-- |
| `tooLarge` | "This file is larger than 50 MB. Choose a shorter file." |
| `capReached` | "Your sounds use 200 MB. Delete a sound to import another." |
| `unreadable` | "This file can't be read. Try an MP3, M4A, WAV, AIFF or FLAC file." |
| `drm` | "This file is copy-protected and can't be used." |
| `silent` | "This file is silent." |
| `tooShort` | "This file has less than 3 seconds of sound." |
| `verifyFailed` | "This file couldn't be converted. Try another file." |

**Accepted inputs** are the formats both decoders read: MP3, AAC/M4A, WAV, AIFF, FLAC.

### Testing approach

*   **Fade.** Expected values in `spec/golden/` are computed by `tools/golden/make_golden.py` from the formula, not by the code under test. Android's `FadeShaper` volumes must be within ±0.5 dB of them at each second; iOS rendered files within ±1 dB per 1-second RMS window.
*   **Import.** Each golden import case gives the expected outcome and, for accepted files, the expected trim offset (±10 ms), loudness (±0.5 LU) and first-24 s envelope (±1 dB per second). Both apps run the same cases.
*   **Store.** Both apps decode and re-encode `spec/golden/alarm_store_v1.json` and must produce identical JSON.
*   **Rules.** Unit tests cover next-occurrence for all DST gap and overlap cases in three time zones, the same-minute rule on every transition into `armed`, the 50-alarm limit, and one-time alarms turning off.
*   **Device.** Spike 0 first, then the `PARITY.md` matrix on real devices before release, including one manual row comparing a recording of Android's output with the iOS golden envelope.
*   **Parity.** Each row of `PARITY.md` has a test ID that appears in both apps' test suites or the manual device checklist.

### Spike 0: go/no-go before app code

A small test app on each platform answers Q1–Q8 (Q1–Q7 iOS, Q8 Android) plus the Android rows below. The author makes the go/no-go decision from `spike/RESULTS.md`. What happens next depends on the answers:

| Finding | Action |
| :-- | :-- |
| AlarmKit does not loop a 29.5 s file on 26.1+ (Q1) | Stop. Revisit the iOS fade approach before writing the iOS app. |
| Missing file plays the default sound (Q2) | Record a known iOS exception for G6 (Risks row 1). The storage rules (one file per import, versioned names never renamed) remain the main defence. |
| No AlarmKit auto-stop or vibration control (Q3) | Record known iOS exceptions for G3 (Risks row 4). |
| AlarmKit cannot read `completeUntilFirstUserAuthentication` files before first unlock (Q4) | Use file protection `none` for alarm sound files only (Risks row 10). |
| 29.5 s or 30.0 s rejected, or WAV rejected (Q5) | Render at the longest accepted length, in an accepted format. |
| Alarms lost after update, restore or offload (Q6) | The Reconciler reschedules on the next launch (Risks row 2). |
| Relative schedule DST or time-zone behaviour differs from the app's rule (Q7) | Adopt AlarmKit's behaviour as the rule for both apps, or record a known exception. |
| `systemExempted` not allowed (Q8) | Use the `mediaPlayback` foreground service type. |
| Android loop gap over 20 ms with `MediaPlayer` | Switch playback to Media3 `ExoPlayer` with gapless looping. |
| Android alarm more than 1 s late after 8 hours idle on Xiaomi or OnePlus | Risks row 6; add the manufacturer to the Settings battery warning. |
| Optional: a 180 s iOS file plays fully without looping early | Adopt it only if total bundle growth stays under 40 MB, which removes the drop to quiet each loop. |

## Alternatives Considered

### Alternative A: Support iOS before 26.1 with notification sounds or all-night background audio

*   **Pros**: Reaches older iPhones.
*   **Cons**: Notification sounds are limited to 30 seconds and are silent in silent mode. Background audio stops if the user force-quits the app or iOS ends it, so the alarm fails without warning.
*   **Reason for Rejection**: Rejected by author (R3-2): an alarm that can fail without warning is worse than not supporting older iPhones, and iOS 26.0 is reported to play a custom AlarmKit sound once and stop.

### Alternative B: Long (multi-minute) baked fade files on iOS

*   **Pros**: A slower, more gradual wake, closer to competitors' 1–60 minute fades.
*   **Cons**: Depends on unverified AlarmKit playback of long files (reports conflict: loop at about 30 s, play once, or play fully). Files are large: about 10.6 MB per minute for stereo 44.1 kHz PCM.
*   **Reason for Rejection**: Rejected by author (R2-1): a 30-second file works under every reported AlarmKit behaviour, at the cost of a fade that restarts each loop. Spike 0 tests a 180 s file as an optional upgrade.

### Alternative C: Full 30-second ramp inside the 30-second iOS file

*   **Pros**: The slowest rise possible within one file.
*   **Cons**: Each loop drops from peak straight to the floor, with no time at full volume.
*   **Reason for Rejection**: Rejected by author (R3-1): some time at full volume each loop matters more than 6 more seconds of ramp.

### Alternative D: Same pre-faded files on Android (strict parity)

*   **Pros**: One playback method on both platforms; identical audio output files.
*   **Cons**: Gives up Android's live volume control. On Android, a looping baked file would restart from quiet, like iOS, for no platform reason.
*   **Reason for Rejection**: Rejected by author (R2-6): holding at peak on Android is better than copying an iOS limit, and the first 24 s still match.

### Alternative E: Android ramp by changing the system alarm volume (`setStreamVolume`)

*   **Pros**: Reaches the true maximum of the alarm stream with little code.
*   **Cons**: Only about 7–15 coarse volume steps, so it cannot follow the Fade Spec curve. It changes a setting the user owns, and a crash mid-ramp leaves later alarms quiet.
*   **Reason for Rejection**: Rejected in review: a smooth curve and leaving the user's setting alone outweigh reaching a louder peak; the player's own gain is ramped with `VolumeShaper`.

### Alternative F: Longer Android-only ramp (for example 1 to 5 minutes)

*   **Pros**: Little extra code on Android. Closer to what Android's stock Clock and competitors offer.
*   **Cons**: Makes the two apps feel different and needs a second setting.
*   **Reason for Rejection**: Deferred: parity in v1 outweighs a longer Android ramp. Revisit after v1 (Future Improvements).

### Alternative G: Fall back to a bundled sound when an alarm's sound file is missing

*   **Pros**: The user is still woken up.
*   **Cons**: Plays a sound the user did not choose.
*   **Reason for Rejection**: Rejected by author (R2-5, R2-7): a missing file means no alarm sound plus an on-screen error, so the app never plays a sound the user did not choose.

### Alternative H: Prevent deletion of a sound that alarms use

*   **Pros**: Removes the deleted-sound case entirely.
*   **Cons**: The user must change every alarm before deleting a sound.
*   **Reason for Rejection**: Rejected by author (R3-5): one confirmation is less work for the user than editing every alarm first.

### Alternative I: Keep a link to the user's original file on Android (SAF URI) instead of copying it in

*   **Pros**: No duplicate storage.
*   **Cons**: The user can delete or move the original, or the link permission can be revoked, so missing files become routine. The original cannot be read before first unlock after a reboot.
*   **Reason for Rejection**: Rejected in review: alarms that survive the original being moved and ring before first unlock outweigh 1.4 MB per import.

### Alternative J: Loud backup alarm, failsafe, or low-volume warning

*   **Pros**: Lower risk of oversleeping. Wonderwake and Peter's Gentle Alarm both offer a louder backup (`research_notes.md` §1).
*   **Cons**: Works against the "gentle" premise and adds scope.
*   **Reason for Rejection**: Rejected by author (R2-4): oversleeping is not a v1 concern, and a loud backup contradicts the product's premise.

### Alternative K: Snooze

*   **Pros**: A common alarm feature.
*   **Cons**: Adds a second action and the question of whether the fade restarts.
*   **Reason for Rejection**: Rejected by author (R2-2): one action keeps the alarm screen and the fade rules simple.

### Alternative L: Cross-platform framework (Flutter, React Native, Kotlin Multiplatform)

*   **Pros**: Shared UI and model code.
*   **Cons**: The hard parts are native on both platforms anyway: AlarmKit, Android receivers, the full-screen alarm screen, direct boot, `VolumeShaper`, audio decoding. A framework would share only the UI and model code and add a bridge layer to maintain.
*   **Reason for Rejection**: Rejected by author (drafting decision): sharing the UI does not pay for a bridge layer when every alarm-critical part is native.

### Alternative M: A database (SwiftData / Core Data on iOS, Room on Android) for alarms

*   **Pros**: Queries and a migrations framework.
*   **Cons**: At most 50 alarms and a few dozen sounds, a few kilobytes in total. A database adds a dependency and migration code with no query need. On Android, it would also need to be placed in device-protected storage.
*   **Reason for Rejection**: Rejected in drafting: one atomically written JSON file covers a few kilobytes with no dependency.

### Alternative N: Minimum Android 12 (API 31)

*   **Pros**: Reaches more devices. About 68% of active devices ran Android 13 or later in October 2026 ([Android Authority, October 2026 distribution](https://androidauthority.com/android-distribution-numbers-october-2026-3729798)).
*   **Cons**: On 12/12L the user must grant "Alarms & reminders" (`SCHEDULE_EXACT_ALARM`) and can revoke it. That means two permission paths and a recovery screen, and alarms fail silently if the permission is never granted.
*   **Reason for Rejection**: Rejected by author (drafting decision): one permission path that cannot fail silently outweighs reaching the remaining devices.

### Alternative O: Sleep sounds, sleep tracking, smart wake windows

*   **Pros**: A broader feature set, like sleep apps with ambience libraries and breathing programmes.
*   **Cons**: Large scope. Smart wake windows have weak independent evidence: consumer devices classify sleep stages unreliably (`research_notes.md` §2.3).
*   **Reason for Rejection**: Rejected by author (brainstorm): alarm clock only in v1 keeps the scope to what the product is for.

### Alternative P: FFmpeg-based decoding (FFmpegKit)

*   **Pros**: Reads almost any format.
*   **Cons**: FFmpegKit was archived by its maintainers in 2025, per developer reports. It also adds a large native dependency.
*   **Reason for Rejection**: Rejected in drafting: the platform decoders cover the five accepted formats with no dependency.

### Alternative Q: Import from the iOS Music library (`MPMediaPickerController`)

*   **Pros**: Easy access to the user's music.
*   **Cons**: Apple Music subscription and cloud-only tracks return no file URL and are DRM-protected.
*   **Reason for Rejection**: Rejected in drafting: most library tracks could not be used, so the Files picker (iOS) and the system document picker (Android) are used instead.

### Alternative R: Chain several short AlarmKit alarms at rising loudness

*   **Pros**: Could give a longer stepped rise on iOS.
*   **Cons**: Runs into reported AlarmKit bugs: silent alarms in the same minute ([Apple forums](https://developer.apple.com/forums/thread/855535)), and late alarms when many are scheduled ([Apple forums](https://developer.apple.com/forums/thread/825427)). It also requires several dismissals.
*   **Reason for Rejection**: Rejected in brainstorm: those bugs would make alarms unreliable, which outweighs a longer rise.

### Alternative S: Background checks before each alarm (iOS `BGAppRefreshTask`, Android pre-check alarm)

*   **Pros**: Could find a missing sound before the alarm time.
*   **Cons**: iOS background refresh is not guaranteed to run, needs a background mode, and does not help after a restore (the app has not run on the new phone). On Android, imports live in private storage, so there is little to catch, and it adds wake-ups at night.
*   **Reason for Rejection**: Rejected in review and by author decision D2 for iOS: the checks would not cover the cases that matter.

### Alternative T: Android ringing watchdog alarm

*   **Pros**: Could restart a killed alarm service.
*   **Cons**: A force-stop, the usual way manufacturers kill apps, cancels the watchdog too.
*   **Reason for Rejection**: Rejected in review: `START_REDELIVER_INTENT` covers system restarts, and force-stop is an accepted risk (Risks row 5).

## Risks & Mitigations

Each row is either accepted or handled by a part of this design. No row adds a new mechanism.

| # | Risk | Trigger | Effect | Handling |
| :-- | :-- | :-- | :-- | :-- |
| 1 | AlarmKit plays its default sound for a missing file (Q2) | Sound file lost while the iOS app is not running | A loud default alarm instead of no sound; G6 not met | Storage rules (one file per import, shipped names never renamed); the Reconciler blocks the alarm on the next launch. Otherwise accepted. |
| 2 | Alarms lost after restore, offload or update (Q6) | Restore to a new iPhone; Offload Unused Apps | The list shows alarms as on, but none are scheduled until the app is opened | The Reconciler reschedules on the next launch. Accepted until then. |
| 3 | AlarmKit same-minute and late-firing bugs | Two alarms in the same minute; many alarms scheduled | Silent or late alarm | Same-minute rule; 50-alarm limit. |
| 4 | No AlarmKit auto-stop or vibration control (Q3) | Spike 0 result | iOS rings longer than 3 minutes, or vibrates | Known iOS exception in `PARITY.md`. Accepted. |
| 5 | Android force-stop | User or manufacturer force-stops the app | All alarms cancelled until the app is opened | Accepted; cannot be recovered by the app. |
| 6 | Manufacturer background killing | Samsung, Xiaomi, OnePlus battery policies | Late or missed alarms | Settings battery warning; Spike 0 Doze row. Otherwise accepted. |
| 7 | A sleeping user never sees an error; on iOS a missing sound is found only when the app is opened (D2) | Sound missing at alarm time | No alarm sound, error unseen until later | Accepted (author decisions R2-7 and D2). |
| 8 | iOS fire time cannot be observed | AlarmKit fires while the app is not running | Late iOS alarms cannot be traced from the event log | Manual device rows in `PARITY.md` and beta tester reports. |
| 9 | A daylight-saving shift creates a same-minute clash | A 2:30 alarm moves to 3:00 next to a 3:00 alarm | Two alarms in the same minute once a year (row 3) | Accepted; rare. |
| 10 | Weaker file protection for alarm audio (Q4) | Alarm sound files use `none` or device-protected storage | Imported audio readable on a seized, locked device | Accepted: the files are the user's own audio, and the alarm must ring before first unlock. The store keeps `completeUntilFirstUserAuthentication` on iOS. |
| 11 | Decoding user-supplied files | A malformed or hostile audio file | Decoder crash or exploit in the app's process | Only the platform decoders are used; decoding stops at 5 minutes of audio; the file is never executed. |
| 12 | Oversleeping | Quiet start, peak capped by the phone's volume, no backup | User wakes late | Accepted by the author (R2-4). Onboarding says the phone's volume sets the loudest point. |

--------------------------------------------------------------------------------

## Non-Functional Requirements

*   **Privacy.** No accounts, no network access, no analytics or third-party SDKs in v1. Imported audio never leaves the device. The iOS privacy manifest declares no tracking and no data collection. The Play data safety form declares no data collected.
*   **Storage.**
    *   iOS app size: four bundled 29.5 s mono 24 kHz WAV files, about 1.4 MB each (about 5.6 MB).
    *   Android: four 29.5 s stems, about 5.6 MB.
    *   Imported sounds are about 1.4 MB each, capped at 200 MB per app.
*   **Reliability.**
    *   Alarm data and sounds are readable before first unlock (iOS: Q4).
    *   Writes are atomic. A store that fails to load is never overwritten.
    *   Shipped sound file names are versioned (`mellow_birds_v1.wav`) and never renamed or removed. A CI check fails the build if a shipped name disappears.
    *   The event log records scheduling, sound checks and (Android) fire times for diagnosis.
*   **Rollout.** TestFlight and a Play closed test over real nights first, then App Store phased release and Play staged rollout. Submit the Play exact-alarm, full-screen-intent and foreground-service-type declarations during Stage 2, because Play review can take several days.
*   **Release gate.** At least 10 testers per platform for 14 nights. The author traces every reported missed or wrong alarm, using the exported event log on Android and the tester's report on iOS. An unexplained miss blocks release. Every `PARITY.md` row passes on the device matrix.
*   **Data migration.** `schemaVersion` lets a later version change the store without losing alarms. The `_v<N>` suffix on sound file names lets a later Fade Spec version re-render sounds under new names.

--------------------------------------------------------------------------------

## Additional Resources

*   [`research_notes.md`](../../research_notes.md): competing apps, wake-up research, platform limits, with sources.
*   [`concepts_brief.md`](../../concepts_brief.md): brainstorm brief with author decisions (rounds 1–3) and review findings.
*   Review reports from the EGM (Elephant-Goldfish Model) review, in which reviewers with no prior context check the document: [`consolidated_review_report.md`](../../consolidated_review_report.md), [`goldfish_review_report.md`](../../goldfish_review_report.md).
*   [MellowClock Design System](https://claude.ai/artifact/QhwUkMM7uNUSpH8KmRCyEq): Material 3 tokens, Roboto type scale, components (private to the author unless shared).
*   [MellowClock Screens](https://claude.ai/artifact/2fECznuPKN1byF9qFC1F4T): wireframes for the minimum screen set (private to the author unless shared).
*   Apple: [AlarmKit documentation](https://developer.apple.com/documentation/alarmkit), [WWDC25 "Wake up to the AlarmKit API"](https://developer.apple.com/videos/play/wwdc2025/230/).
*   Android: [Schedule exact alarms](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms), [`VolumeShaper`](https://developer.android.com/reference/android/media/VolumeShaper), [Direct boot](https://developer.android.com/privacy-and-security/direct-boot).

## Future Improvements

*   **Longer Android ramp** (Alternative F): an Android-only option for 1–5 minute fades.
*   **Timbral crescendo**: bundled sounds that add layers and brightness over the first 24 seconds, so they keep getting more noticeable after volume reaches the cap.
*   **Ads**: if added, only on management screens, never on the alarm path or alarm screen. Requires a privacy review first.
*   **Sleep features**: sleep sounds and related content (author's stated later direction).

--------------------------------------------------------------------------------

## Detailed Implementation Plan

### Prerequisites (author supplies before Stage 1)

*   Four source recordings (birds, ocean waves, flowing water, chimes), each at least 60 seconds, with a licence that allows bundling in a free app. The licence text goes in `spec/sound_catalog.json`. Requirements, licence options and steps: `spec/SOUND_SOURCES.md`.
*   An Apple Developer account and a Google Play developer account.
*   Bundle ID / application ID. This plan uses `app.mellowclock.ios` and `app.mellowclock.android` as placeholders. Replace them in one place each (`ios/Config/Base.xcconfig`, `android/app/build.gradle.kts`).

### Work order

The author makes each go/no-go decision. Every file below names its stage.

| Stage | Scope | Done when |
| :-- | :-- | :-- |
| 0. Spike 0 | Files 5–7 | Every Q1–Q8 row and Android row in the Spike 0 table has a result in `spike/RESULTS.md`; this document and `PARITY.md` are updated; the author records go or no-go. |
| 1. Shared spec | Files 1–4, 8–20, 39 | `make_golden.py` output committed; `mellow-render` renders all four bundled sounds; `swift test` passes in `tools/renderer/`; CI `spec` job green. |
| 2. Core alarm, bundled sounds only | Files 21–28, 30–31, 33–37, 40–41 (iOS); 42–49, 51–64 (Android) | CUJ 1, 2, 6, 7, 8 pass on the device matrix; unit tests pass with the coverage gate; internal use over at least 5 real nights per platform. |
| 3. Import pipeline (**v1.1**, deferred by D3) | Files 29, 38 (iOS); 50 (Android); the import parts of files 36 and 60 | CUJ 3, 4, 5 pass; all golden import cases pass on both platforms. v1.0 skips this stage: Stage 4 follows Stage 2. |
| 4. Parity pass and release | File 65; `PARITY.md` | Every `PARITY.md` row passes; the release gate (Non-Functional Requirements) is met. |

#### Stage 2 build notes

Where the Stage 2 apps differ from the file list below, and why:

*   **Placeholder sounds.** The four source recordings are not in yet, so `spec/stems/` holds synthetic, loopable placeholders made by `tools/placeholder/make_placeholder_stems.py`. Their `licence` and `source` in `sound_catalog.json` say `PLACEHOLDER`. They must be replaced with licensed recordings before release; then run `make_golden.py` and `mellow-render` again.
*   **iOS font.** The iOS app uses the system font at the design-system sizes and weights instead of bundling Roboto. Android uses Roboto, its default.
*   **iOS and FadeKit.** The v1.0 iOS app does not link FadeKit: it has no import (D3), and the WAV header check is a few lines in `SoundLibrary.swift`. FadeKit is added in Stage 3 with import.
*   **`ImportedSound` (iOS)** lives in `Model/MellowAlarm.swift` with the other store types, not in its own file. v1.0 only round-trips it.
*   **Android SDK levels.** `compileSdk` is 37 because Compose 1.12 requires it; `targetSdk` stays 36. On Android 13 the ringing service starts without a service type (types exist from Android 14).
*   **Onboarding test alarm.** Both apps schedule it under an ID that is not in the store. iOS keeps a registry so the Reconciler does not cancel it; Android uses one fixed ID (`AlarmRepository.TEST_ALARM_ID`) that `AlarmReceiver` lets ring with the default sound.
*   **Blocked-alarm notification (Android).** The Reconciler calls back for each alarm it blocks, and the app posts the notification whether or not it is on screen.
*   **Colour palette ("Still water").** The author replaced the design system's dusk palette, whose terracotta accent read as brown, with a calm teal primary (`#2F6F72` light, `#8FD0CF` dark) and a soft sky-blue accent in the tertiary role (`#4A6592` light, `#AEC6F5` dark), on blue-green neutrals (surface `#F5F9F9` light; a deep-lake teal `#14272A` dark, lighter than near-black so the teal shows at night). Still water is the default theme (see Colour themes below); every text pairing meets WCAG AA (4.5:1) in both modes. The app icon, Android launcher icon and window background use the same colours. The Design System artifact linked above still shows the old colours.
*   **Release sounds (private).** The app ships 7 bundled music sounds: Music box, Cello and harp, Ambient calm, Kalimba, Soft keys, Strings and marimba, and Guitar and ocarina. The real audio was generated by the author with ElevenLabs on 2026-12-04, on a paid plan (commercial use, no credit), with the fade-in built into each file: the apps play the file as it is and add no fade of their own. The audio is kept out of this public repository: the source MP3s live in the author's Google Drive (`My Drive/AlarmSounds`). The repo and CI carry synthetic placeholders only, and a CI step fails if a non-placeholder sound is committed. `spec/release_sounds.json` names each source file and pins its SHA-256 (metadata only, no audio). `tools/release/release_build.py sounds|ios|android` runs only on the author's Mac and refuses to run in CI: it exports the current commit into a throwaway folder with no `.git`, checks each Drive file against its hash, makes the stems (`mellow-render stem --built-in-fade`, which keeps the file's quiet start, sets the loudness and fades the last second to silence so each loop starts quietly again), renders the iOS files, writes the licences into that copy's catalog, and builds an App Store archive or a Play bundle into `~/MellowClockReleases/<commit>/`. Release builds from the normal project fail while placeholders are present (an Xcode build phase and an Android packaging check). CI has no credentials for or reference to the Drive folder. Keep the Drive files unchanged and backed up: a changed file stops the release build until the manifest is updated on purpose.
*   **Colour themes.** Settings > Theme offers eight nature themes: Still water (the default), Forest morning, Open sea and Dusk chimes (each paired with a bundled sound: Ambient calm, Guitar and ocarina, Cello and harp, Kalimba), plus Cherry blossom, Northern lights, Mountain mist and Moonlit night. Each theme follows the phone's light or dark mode. The other palettes were made from Still water by keeping each token's OKLCH lightness and changing its hue and chroma, so all themes keep the same contrast; every pairing passes WCAG AA in both modes. `tools/themes/themes.json` holds every token, and `tools/themes/make_themes.py` checks the contrast and writes `UI/Themes.swift` and `ui/Themes.kt`, so both platforms match. The choice is saved on the phone (`theme` in UserDefaults or the `ui` shared preferences) and recolours the app straight away. The app icon, the Android window background shown at launch and the iOS AlarmKit alarm tint stay Still water.
*   **Alarm time entry.** The editor always picks the time with AM/PM, even when the phone uses 24-hour time: a wheel on both platforms (the system wheel on iOS, `WheelTimePicker` in Compose on Android). Every time the app itself shows (list, next-alarm line, alarm screen, notifications) is 12-hour with AM/PM too. The iOS system alarm screen is drawn by AlarmKit and follows the phone's setting.
*   **Tests.** Robolectric tests run on API 35, because API 36 needs Java 21 and the build uses Java 17. `AlarmServiceTest` does not cover the once-a-second retry for an `unreadable` sound: bundled sounds are raw resources that cannot be unreadable, so this path matters only for imported sounds (v1.1). The iOS coverage gate measures the alarm logic files (`AlarmRules`, `Reconciler`, `SoundLibrary`, `AlarmStore`, `AlarmStoreFile`); `AppModel` is at 79% and is not gated.

### Target Files to Create/Modify

#### Repository root (Stage 1)

##### 1. `README.md` (Modify)
*   **Type / Scope**: Documentation.
*   **Proposed Changes**: Describe the project, the repository layout (`spec/`, `tools/`, `spike/`, `ios/`, `android/`), how to build each app, and how to run the renderer and `make_golden.py`. Link to `docs/designs/mellowclock.md`.

##### 2. `.gitignore` (Create)
*   **Type / Scope**: Repository config.
*   **Proposed Changes**: Ignore Xcode user data and `DerivedData`, Gradle `build/` folders (which hold the generated Android `res/raw` copies), `.idea/`, `local.properties`, `.DS_Store`. Committed, not ignored: `ios/MellowClock/Resources/Sounds/*.wav` (rendered iOS files) and everything under `spec/`.

##### 3. `.github/workflows/ci.yml` (Create)
*   **Type / Scope**: CI.
*   **Proposed Changes**: Three jobs; every command the Verification Plan says runs in CI is here.
    *   `spec` (Ubuntu): `python3 tools/golden/make_golden.py --check` (golden files match the formula); `python3 -m json.tool` on each `spec/*.json`; `tools/check_shipped_sounds.sh`.
    *   `renderer` (macOS, separate workflow `renderer.yml`, runs only when `tools/renderer/`, `spec/` or the bundled iOS sounds change): `swift test -c release` in `tools/renderer/`; `mellow-render --check` (re-render and compare byte for byte with the committed files and `iosSha256`).
    *   `ios` (macOS): `xcodebuild test` on an available iPhone simulator; `xcrun xccov` report checked against the 90% gate for the named files. `xcodebuild analyze` was dropped from CI in Stage 2: it slowed every run and the Swift 6 compiler's strict checks cover most of what it finds.
    *   `android` (Ubuntu): in `android/`, `./gradlew lint testDebugUnitTest koverVerify`, then `connectedDebugAndroidTest` on an API 33 emulator.

##### 4. `tools/check_shipped_sounds.sh` (Create)
*   **Type / Scope**: CI script.
*   **Proposed Changes**: Reads `spec/shipped_sounds.lock`. For each `ios:<name>` line, checks the file exists in `ios/MellowClock/Resources/Sounds/`. For each `android:<name>` line, checks that `spec/sound_catalog.json` still has an entry with that `androidRaw` name and that its stem exists in `spec/stems/`. Fails if any is missing.

#### Spike 0 (Stage 0; `spike/` stays in the repository as a record)

##### 5. `spike/ios/AlarmKitSpike/` (Create)
*   **Type / Scope**: Minimal Xcode project, not shipped.
*   **Proposed Changes**: One screen that schedules AlarmKit alarms 1 minute ahead with test files of 29 s, 29.5 s, 30.0 s, 31 s and (optional) 180 s, as WAV and CAF, each with a click marker at 0 s so loops are audible. The files sit at the bundle root and in `Library/Sounds`. Buttons:
    *   delete, empty, corrupt or replace the file before the alarm fires (Q2);
    *   set file protection `none` or `completeUntilFirstUserAuthentication`, then reboot without unlocking (Q4);
    *   schedule a relative one-time alarm, change the time zone, and check it rings at the same clock time (Q7);
    *   schedule relative alarms inside a spring gap and an autumn overlap, using a test time zone (Q7);
    *   install an update over the app, restore from backup to a second iPhone, and offload then reinstall the app, then check `AlarmManager.shared.alarms` (Q6).

    It also logs which AlarmKit initializers and options exist for the Stop button, auto-stop and vibration (Q3).

##### 6. `spike/android/AlarmSpike/` (Create)
*   **Type / Scope**: Minimal Android project, not shipped.
*   **Proposed Changes**:
    *   `setAlarmClock()` → receiver → foreground service, typed `systemExempted`, then `mediaPlayback` (Q8).
    *   `VolumeShaper` on a looping `MediaPlayer` (`USAGE_ALARM`), recorded at alarm volume steps 1, 4 and max, for the parity capture.
    *   Loop seam gap for `MediaPlayer` against Media3 `ExoPlayer`.
    *   Firing before first unlock with the sound in device-protected storage.
    *   Full-screen intent granted and revoked; notifications denied.
    *   Fire accuracy after 8 hours idle (Doze) on a Pixel, a Samsung and a Xiaomi or OnePlus.

##### 7. `spike/RESULTS.md` (Create)
*   **Type / Scope**: Documentation.
*   **Proposed Changes**: One row per Spike 0 table row: device, OS version, observed result, the action taken, and the author's go or no-go.

#### Shared spec and tools (Stage 1)

##### 8. `spec/fade_spec_v1.json` (Create)
*   **Type / Scope**: Shared data.
*   **Proposed Changes**: Every key in the Fade Spec table (Technical Plan), with the 49-point `table` array. This is the only place these numbers live. Stage 1 added two keys so no number lives in code: `androidShaperPoints` (16, the `VolumeShaper` limit) and `maxDecodeSeconds` (300, import step 3).

##### 9. `spec/sound_catalog.json` (Create)
*   **Type / Scope**: Shared data.
*   **Proposed Changes**: An array of entries `{ "id", "displayName", "stemFile", "stemSha256", "iosFile", "iosSha256", "androidRaw", "licence", "source" }`, all strings and all required. Example: `id` `"birds"`, `stemFile` `"stems/birds_v1.wav"`, `iosFile` `"mellow_birds_v1.wav"`, `androidRaw` `"mellow_birds_v1"`. The author writes everything except `iosSha256`, which `mellow-render` writes. Both apps load their bundled-sound list from a copy of this file.

##### 10. `spec/golden/alarm_store_v1.json` (Create)
*   **Type / Scope**: Test fixture.
*   **Proposed Changes**: A store with one alarm in each state, every `blockedReason`, one-time and repeating alarms, a `null` label and two imported sounds, in the exact encoding from the Data model section.

##### 11. `spec/stems/*.wav` (Create)
*   **Type / Scope**: Audio assets.
*   **Proposed Changes**: One un-faded, loopable 29.5 s stem per bundled sound: mono, 24 kHz, 16-bit, normalised to -16 LUFS / -1 dBTP, with a 150 ms crossfaded loop point. Prepared by hand in an audio editor from the author's recordings. Named `<id>_v1.wav`.

##### 12. `spec/golden/*` (Create)
*   **Type / Scope**: Test vectors, generated by file 13.
*   **Proposed Changes**:
    *   `envelope_<sound>_v1.csv`: expected 1-second RMS envelope (dB) of each rendered iOS file, computed by applying the formula to the stem.
    *   `import_cases/<case>/input.<ext>` and `expected.json` `{ "outcome": "accepted" | "<rejection code>", "trimOffsetMs"?, "loudnessLufs"?, "envelopeDb"?: [25 numbers], "envelopeDbAndroid"?: [25 numbers] }`. Envelopes are 1 s RMS in dB relative to the hold level (25 s to the end release), so they do not depend on the input's loudness; Android output has no fade, so its envelope is flat. Also `fade_gain_v1.csv` (the table) and `android_shaper_v1.csv` (the 16 `FadeShaper` points). Cases: silent, 2 s clip, MP3 with 1 s leading silence, mono, stereo, over-loud, corrupt header, over-50 MB (generated at test time), DRM-protected sample (iOS only, marked `skipOnAndroid`).

##### 13. `tools/golden/make_golden.py` (Create)
*   **Type / Scope**: Python 3 script, standard library only (`wave`, `math`, `json`).
*   **Proposed Changes**: Reads `fade_spec_v1.json` and the stems, computes the gain table and the envelopes from the formula, and writes `spec/golden/`. `--check` recomputes and fails if any committed value differs. Independent of `FadeKit`, so tests do not check the renderer against its own output.

##### 14. `spec/PARITY.md` (Create)
*   **Type / Scope**: Documentation / test index.
*   **Proposed Changes**: The parity contract table (must match / may differ / known iOS exception, pending Q#), one row per property, each with a test ID (`PAR-01` …) and, for manual rows, columns for date, device and result. Rows include G1 timing (measure: alarm screen or sound start against a reference clock, tolerance 2 s) and G2 envelope (measure: Android recording compared with `envelope_<sound>_v1.csv`, ±1 dB per second over 0–24 s). It holds the exact text of every user-facing error and rejection message, and the alarm rules.

##### 15. `spec/shipped_sounds.lock` (Create)
*   **Type / Scope**: Data.
*   **Proposed Changes**: One line per sound file that has shipped in a release, as `ios:mellow_birds_v1.wav` or `android:mellow_birds_v1`. Append-only: the release owner (the author) adds lines at each release.

##### 16. `tools/renderer/Package.swift` (Create)
*   **Type / Scope**: Swift package.
*   **Proposed Changes**: Two products: `FadeKit` (library: fade, import DSP and WAV I/O) and `mellow-render` (command-line tool). The iOS app depends on `FadeKit` as a local package.

##### 17. `tools/renderer/Sources/FadeKit/FadeSpec.swift` (Create)
*   **Type / Scope**: Swift library.
*   **Proposed Changes**: Decodes `fade_spec_v1.json` into a `FadeSpec` struct. Exposes `gainDb(at:)` (linear interpolation of the table) and `amplitude(at:)`.

##### 18. `tools/renderer/Sources/FadeKit/AudioProcessing.swift` (Create)
*   **Type / Scope**: Swift library.
*   **Proposed Changes**: Stage 1 also added `ImportPipeline.swift` (steps 4–10 in order, and `ImportRejection`), `Importer` (steps 1–12, file to file) and `Renderer.swift` (stem to iOS file). Pure functions on mono `Float` buffers, one per import step 4–10: `downmixToMono(_:)`, `resample(_:from:to:)`, `trimLeadingSilence(_:thresholdDbfs:) -> (buffer, offsetSamples)`, `isSilent(_:thresholdDbfs:)`, `excerpt(_:seconds:crossfadeMs:)`, `measureLoudnessLUFS(_:)` (ITU-R BS.1770 integrated), `normalise(_:spec:)`, `makeLoopable(_:crossfadeMs:)`, `applyFade(_:spec:)`. No file I/O, so they are unit-testable.

##### 19. `tools/renderer/Sources/FadeKit/WavIO.swift` (Create)
*   **Type / Scope**: Swift library.
*   **Proposed Changes**: `decode(url:maxSeconds:)` streams any supported file through `AVAudioFile` / `AVAudioConverter`, throwing `.drm` or `.unreadable`. `encodeWav(_:sampleRate:to:)` writes 16-bit LPCM. `verify(url:spec:)` decodes again and checks length (±10 ms), peak and non-silence.

##### 20. `tools/renderer/Sources/mellow-render/main.swift` and `Tests/FadeKitTests/*` (Create)
*   **Type / Scope**: CLI and unit tests.
*   **Proposed Changes**:
    *   `mellow-render --spec spec/fade_spec_v1.json --catalog spec/sound_catalog.json --out ios/MellowClock/Resources/Sounds/` renders each stem into its iOS file (steps 8–12, with the fade) and writes `iosSha256`. `--check` renders into a temporary folder and compares byte for byte. Renders are deterministic.
    *   Tests: `gainDb(at:)` matches the formula within ±0.1 dB; each rendered file matches `envelope_<sound>_v1.csv` within ±1 dB per window; each import case matches `expected.json`; the loop seam passes: the largest difference between adjacent samples across the seam is at most peak × 10^(−40/20).

#### iOS app (`ios/`)

##### 21. `ios/MellowClock.xcodeproj` and `ios/Config/Base.xcconfig` (Create) — Stage 2
*   **Type / Scope**: Xcode project and build settings.
*   **Proposed Changes**: Deployment target iOS 26.1, Swift 6, SwiftUI app lifecycle, shared scheme `MellowClock`. Local package dependency on `tools/renderer` (`FadeKit`). Bundle ID set in the xcconfig. A build phase copies `spec/fade_spec_v1.json` and `spec/sound_catalog.json` into the bundle, and the sound files are added at the bundle root (not a folder reference). App icon set in `Assets.xcassets`.

##### 22. `ios/MellowClock/Info.plist` (Create) — Stage 2
*   **Type / Scope**: App config.
*   **Proposed Changes**: `NSAlarmKitUsageDescription` ("MellowClock uses alarms to wake you at the time you set."). No document types and no background modes (author decision D2).

##### 23. `ios/MellowClock/PrivacyInfo.xcprivacy` (Create) — Stage 2
*   **Type / Scope**: Privacy manifest.
*   **Proposed Changes**: Declares no tracking, no tracking domains and no data collection. No required-reason APIs are used.

##### 24. `ios/MellowClock/App/MellowClockApp.swift` and `AppModel.swift` (Create) — Stage 2
*   **Type / Scope**: App entry and app model.
*   **Proposed Changes**: `MellowClockApp` creates the shared `AppModel` and runs the Reconciler on launch and on `scenePhase == .active`. `AppModel` owns the store, sound library, scheduler, Reconciler and event log, and runs user actions:
    *   `setArmed(_:on:)` and `save(_:)` apply the state table and the same-minute rule;
    *   `deleteAlarm(_:)`;
    *   `deleteSound(_:)` in this order: confirm (done by the UI), block the alarms using it with reason `deleted`, save, cancel their AlarmKit alarms, then delete the file. If any cancel fails, the file is kept and the next pass retries.

##### 25. `ios/MellowClock/Model/MellowAlarm.swift`, `ImportedSound.swift`, `AlarmStoreFile.swift` (Create) — Stage 2
*   **Type / Scope**: Data model.
*   **Proposed Changes**: `MellowAlarm` (named to avoid `AlarmKit.Alarm`), `ImportedSound` and `AlarmStoreFile` with hand-written `Codable` implementations producing the exact encoding in the Data model section. `AlarmState` is `armed`, `userOff` or `blocked(BlockedReason)`, encoded as the flat `state` + `blockedReason` fields. Weekdays map from `Calendar` numbering (Sunday = 1) to `"sun"`…`"sat"`. Validation: label ≤ 40 characters, hour and minute ranges.

##### 26. `ios/MellowClock/Model/AlarmRules.swift` (Create) — Stage 2
*   **Type / Scope**: Domain logic.
*   **Proposed Changes**: `nextOccurrence(of:after:in:)` (gap: transition instant; overlap: earlier instant; used for `nextFireAt`, and for the schedule only if Q7 shows AlarmKit differs). `conflicts(_:with:) -> MellowAlarm?` implements the same-minute rule. `canAdd(count:)` enforces the 50-alarm limit. `isPast(_:now:)` checks a one-time alarm's `nextFireAt`.

##### 27. `ios/MellowClock/Storage/AlarmStore.swift` (Create) — Stage 2
*   **Type / Scope**: Persistence.
*   **Proposed Changes**: Loads and saves `Application Support/alarms.json` with atomic writes and file protection `completeUntilFirstUserAuthentication`. Exposes the store as an `@Observable` model. `load()` returns `.empty` if the file does not exist, and throws on a read error, a decode error or a newer `schemaVersion`; the caller (Reconciler) stops its pass and never saves over the file.

##### 28. `ios/MellowClock/Sounds/SoundLibrary.swift` (Create) — Stage 2
*   **Type / Scope**: Sound management.
*   **Proposed Changes**: Bundled sounds from the bundled `sound_catalog.json`; imported sounds from the store. `check(_:) -> SoundAvailability` (`absent` via `FileManager.fileExists`, then `invalid` for zero bytes or a header that fails to decode, then `unreadable` for other errors). `alarmKitSoundName(_:)` returns the file name passed to AlarmKit. `deleteFile(_:)` is only called by `AppModel.deleteSound`.

##### 29. `ios/MellowClock/Sounds/ImportPipeline.swift` (Create) — Stage 3
*   **Type / Scope**: Import.
*   **Proposed Changes**: Runs the 12 import steps with `FadeKit`. Step 2 calls `startAccessingSecurityScopedResource()` on the picked URL and `stopAccessingSecurityScopedResource()` when the copy finishes. The output is written to `Library/Sounds/mellow_<uuid>_v1.wav`, verified, then added to the store. Returns `ImportResult.accepted(ImportedSound)` or `.rejected(ImportRejection)`, using the codes in the Rejections table.

##### 30. `ios/MellowClock/Scheduling/AlarmScheduler.swift` (Create) — Stage 2
*   **Type / Scope**: AlarmKit adapter, behind an `AlarmScheduling` protocol so tests can use a fake.
*   **Proposed Changes**:
    *   `requestAuthorization()` and `authorizationState`.
    *   `schedule(_:)` builds a relative schedule (`repeats: .never` for one-time alarms, `.weekly(days)` for repeating ones) at the alarm's hour and minute; an alert presentation `Alert(title:)` (iOS 26.1) with the label (or "Alarm") as title and no secondary button, so only the system Stop button shows; `MellowAlarmMetadata` (an empty `AlarmMetadata` type); the sound name from `SoundLibrary`. No auto-stop or vibration setting: the SDK has none (Q3). It returns the `nextFireAt` the app computed.
    *   `cancel(id:)`.
    *   `scheduledIDs()` reads `AlarmManager.shared.alarms`.

##### 31. `ios/MellowClock/Scheduling/Reconciler.swift` (Create) — Stage 2
*   **Type / Scope**: Sync logic.
*   **Proposed Changes**: Runs the seven-step pass from the Technical Plan. Passes never overlap: a request during a pass sets a flag that triggers one more pass. Each action is logged to `EventLog`.

##### 32. ~~`ios/MellowClock/Scheduling/BlockedAlarmNotifier.swift`~~ (Not created)
*   **Type / Scope**: Removed by author decision D2.
*   **Proposed Changes**: None. The iOS app does no background work, so it has no blocked-alarm notification and never requests notification permission. The number is kept so later file numbers do not change.

##### 33. `ios/MellowClock/Diagnostics/EventLog.swift` (Create) — Stage 2
*   **Type / Scope**: Diagnostics.
*   **Proposed Changes**: Ring buffer of the last 500 events in `Application Support/events.jsonl`, using the record format and types in the Event log section. Export from Settings through the share sheet.

##### 34. `ios/MellowClock/UI/AlarmListView.swift` (Create) — Stage 2
*   **Type / Scope**: SwiftUI screen.
*   **Proposed Changes**: Alarm cards with time, repeat days, label and switch. Switching on runs `AppModel.setArmed`, which can show the same-minute message. Blocked alarms show the error strip ("Off: sound 'MyTrack' can't be found." / "…was deleted."); tapping the strip or switch opens the Sound sheet. Banners for missing authorization and failed scheduling. The "Sound available again. Turn alarm on?" prompt. The "+" button is disabled at 50 alarms.

##### 35. `ios/MellowClock/UI/AlarmEditorView.swift` (Create) — Stage 2
*   **Type / Scope**: SwiftUI screen.
*   **Proposed Changes**: Time input, repeat presets and weekday toggles, label field (40 characters max), sound row, and a Delete alarm button. Save runs `AppModel.save`, which applies the same-minute rule; on a conflict it shows the message and offers to open the conflicting alarm.

##### 36. `ios/MellowClock/UI/SoundPickerView.swift` (Create) — Stage 2 (import parts Stage 3)
*   **Type / Scope**: SwiftUI sheet.
*   **Proposed Changes**: Bundled and imported sounds, each with a preview button that plays the rendered file through `AVAudioPlayer` at media volume. "Import sound" opens `.fileImporter` with `[.audio]`. Swipe to delete an imported sound; if alarms use it, a confirmation dialog with the count, then `AppModel.deleteSound`. Import progress and rejection messages appear as a row in the sheet.

##### 37. `ios/MellowClock/UI/OnboardingView.swift`, `SettingsView.swift` (Create) — Stage 2
*   **Type / Scope**: SwiftUI screens.
*   **Proposed Changes**: Onboarding explains that the alarm starts quietly and that the ringer volume sets the loudest point, requests AlarmKit authorization, and offers "Test in 1 minute": a temporary AlarmKit alarm that is never stored and does not count toward the limit or the same-minute rule. Settings shows the authorization state with a link to system Settings, the colour theme and the diagnostics export. There is no licences screen: the bundled sounds need no credit, so their licences stay in the catalogue only (removed 2026-12-01).

##### 38. `ios/MellowClock/UI/ImportProgressRow.swift` (Create) — Stage 3
*   **Type / Scope**: SwiftUI component.
*   **Proposed Changes**: The progress row shown in the Sound sheet during import; on rejection it shows the message for the code.

##### 39. `ios/MellowClock/Resources/Sounds/mellow_<id>_v1.wav` (Create, generated) — Stage 1
*   **Type / Scope**: Audio assets.
*   **Proposed Changes**: Output of `mellow-render`, committed and copied to the bundle root.

##### 40. `ios/MellowClock/Resources/Localizable.xcstrings` (Create) — Stage 2
*   **Type / Scope**: Strings.
*   **Proposed Changes**: All user-facing text, with error and rejection messages copied word for word from `PARITY.md`. English only in v1.

##### 41. `ios/MellowClockTests/*` (Create) — Stage 2
*   **Type / Scope**: Unit tests (Swift Testing).
*   **Proposed Changes**:
    *   `AlarmRulesTests`: DST gap and overlap in America/New_York, Europe/London and Australia/Sydney; same-minute conflicts including one-time against repeating; the 50-alarm limit; `isPast`.
    *   `AlarmStoreTests`: decode and re-encode `spec/golden/alarm_store_v1.json` to identical JSON; atomic write; load failures leave the file untouched.
    *   `SoundLibraryTests`: the four availability states.
    *   `ReconcilerTests` with a fake `AlarmScheduling`: step order (a fired one-time alarm is turned off, not rescheduled); abort on load failure; missing authorization; block; cancel; schedule failure and retry; the "sound available again" prompt.
    *   `AppModelTests`: state transitions with the same-minute rule; `deleteSound` order and the failed-cancel rule.
    *   `ImportPipelineTests`: every `spec/golden/import_cases/` case.

#### Android app (`android/`)

##### 42. `android/settings.gradle.kts`, `android/build.gradle.kts`, `android/gradle.properties`, `android/gradle/libs.versions.toml`, Gradle wrapper (Create) — Stage 2
*   **Type / Scope**: Build config.
*   **Proposed Changes**: One `:app` module. Dependencies, each pinned in `libs.versions.toml`: Kotlin, Compose BOM (Material 3), `androidx.activity:activity-compose`, `androidx.core:core-ktx`, `androidx.lifecycle:lifecycle-viewmodel-compose`, `kotlinx-coroutines-android`, `kotlinx-serialization-json` (used only through hand-written serializers), and `androidx.media3:media3-exoplayer` (Spike 0: `MediaPlayer` loops with a gap). Test-only: JUnit, Robolectric, Kover, `androidx.test` runner. Gradle wrapper files committed.

##### 43. `android/app/build.gradle.kts` (Create) — Stage 2
*   **Type / Scope**: Module config.
*   **Proposed Changes**:
    *   `namespace` and `applicationId`, `minSdk 33`, `targetSdk 36` (confirm against Play's target-API policy at Stage 2).
    *   Task `copySpecAssets` copies `spec/fade_spec_v1.json` and `spec/sound_catalog.json` into `build/generated/assets/`; task `copyStems` copies `spec/stems/<id>_v1.wav` into `build/generated/res/raw/` under the `androidRaw` names. Both are registered as generated source folders.
    *   `lint { warningsAsErrors = true; error += listOf("MissingPermission", "ExactAlarm", "FullScreenIntentPolicy") }`.
    *   Kover with a 90% line-coverage rule on the `model`, `scheduling`, `sounds` and `ringing` packages.

##### 44. `android/app/src/main/AndroidManifest.xml` (Create) — Stage 2
*   **Type / Scope**: Manifest.
*   **Proposed Changes**:
    *   Permissions: `USE_EXACT_ALARM`, `POST_NOTIFICATIONS`, `USE_FULL_SCREEN_INTENT`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` (or `_MEDIA_PLAYBACK` per Q8), `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`.
    *   `AlarmReceiver`: `directBootAware`, not exported, no system intent filters (only its own `PendingIntent` reaches it).
    *   `SystemEventReceiver`: `directBootAware`, with filters for `LOCKED_BOOT_COMPLETED`, `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED` and `MY_PACKAGE_REPLACED`.
    *   `AlarmService`: `directBootAware`, `foregroundServiceType="systemExempted"` (or `mediaPlayback`).
    *   `AlarmActivity`: `showWhenLocked`, `turnScreenOn`, `excludeFromRecents`, `directBootAware`.
    *   `MainActivity` is the launcher. App icon resources.

##### 45. `android/app/src/main/java/app/mellowclock/model/MellowAlarm.kt`, `ImportedSound.kt`, `AlarmStoreFile.kt` (Create) — Stage 2
*   **Type / Scope**: Data model.
*   **Proposed Changes**: Data classes with hand-written kotlinx-serialization serializers producing the exact encoding in the Data model section. `AlarmState` is a sealed class encoded as the flat `state` + `blockedReason` fields. Weekdays map from `DayOfWeek` (Monday = 1) to `"mon"`…`"sun"`.

##### 46. `android/app/src/main/java/app/mellowclock/model/AlarmRules.kt` (Create) — Stage 2
*   **Type / Scope**: Domain logic.
*   **Proposed Changes**: Same functions as iOS `AlarmRules.swift`, using `java.time`. For the DST gap, `nextOccurrence` checks `ZoneRules.getTransition(localDateTime)`; if the time falls in a gap, it returns the transition instant, not the library's default shift. In an overlap, it uses the earlier instant.

##### 47. `android/app/src/main/java/app/mellowclock/storage/AlarmStore.kt` (Create) — Stage 2
*   **Type / Scope**: Persistence.
*   **Proposed Changes**: Reads and writes `alarms.json` in `createDeviceProtectedStorageContext().filesDir` using `AtomicFile`. Exposes the store as a `StateFlow`. Same load rules as iOS file 27: a missing file is empty; a read error, a decode error or a newer `schemaVersion` throws, and the file is never overwritten.

##### 48. `android/app/src/main/java/app/mellowclock/AlarmRepository.kt` (Create) — Stage 2
*   **Type / Scope**: App model (Android equivalent of `AppModel`).
*   **Proposed Changes**: `setArmed`, `save`, `deleteAlarm` (cancel the `PendingIntent`, then remove and save) and `deleteSound` with the same order and failed-cancel rule as iOS file 24.

##### 49. `android/app/src/main/java/app/mellowclock/sounds/SoundLibrary.kt` and `FadeSpec.kt` (Create) — Stage 2
*   **Type / Scope**: Sound management and spec loader.
*   **Proposed Changes**:
    *   `FadeSpec.kt` parses `assets/fade_spec_v1.json` into a `FadeSpec` data class with `gainDb(at)` and `amplitude(at)`.
    *   `SoundLibrary`: bundled sounds from `assets/sound_catalog.json` and `res/raw`; imported sounds in device-protected `files/sounds/`. `check(sound)`: `File.exists()` false is `absent`; zero length or a header that fails to parse is `invalid`; any other `IOException` or `SecurityException` is `unreadable`. `openForPlayback(sound)` returns a file descriptor or a raw resource.

##### 50. `android/app/src/main/java/app/mellowclock/sounds/ImportPipeline.kt` and `AudioProcessing.kt` (Create) — Stage 3
*   **Type / Scope**: Import and DSP.
*   **Proposed Changes**: `ImportPipeline` runs the 12 import steps (no fade at step 10), streaming the decode with `MediaExtractor` and `MediaCodec` and stopping at 5 minutes of audio. Output: `files/sounds/mellow_<uuid>_v1.wav`, mono 24 kHz 16-bit, 29.5 s. Returns the same result and rejection codes as iOS. Runs on `Dispatchers.Default` with progress. `AudioProcessing.kt` has Kotlin versions of the `FadeKit` functions for steps 4–9, checked against the same golden import cases (trim offset, loudness and envelope, not only the outcome).

##### 51. `android/app/src/main/java/app/mellowclock/scheduling/AlarmScheduler.kt` (Create) — Stage 2
*   **Type / Scope**: AlarmManager adapter, behind an `AlarmScheduling` interface so tests can use a fake.
*   **Proposed Changes**: `schedule(alarm)` computes the next occurrence with `AlarmRules`, then calls `setAlarmClock(AlarmClockInfo(triggerAt, showIntent), operation)`. The operation is a broadcast to `AlarmReceiver` with data URI `mellowclock://alarm/<uuid>`, the scheduled time as an extra, and `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`. `cancel(id)` cancels the matching `PendingIntent`. Returns `nextFireAt`.

##### 52. `android/app/src/main/java/app/mellowclock/scheduling/AlarmReceiver.kt` (Create) — Stage 2
*   **Type / Scope**: Broadcast receiver.
*   **Proposed Changes**: Reads the alarm ID from the data URI. If the alarm is not `armed` in the store, logs and returns. Otherwise starts `AlarmService` with `startForegroundService`, passing the ID and scheduled time, and schedules a repeating alarm's next occurrence.

##### 53. `android/app/src/main/java/app/mellowclock/scheduling/SystemEventReceiver.kt` (Create) — Stage 2
*   **Type / Scope**: Broadcast receiver.
*   **Proposed Changes**: Runs the Reconciler on boot, time change, time-zone change and package update. Uses `goAsync()` and finishes within the broadcast time limit.

##### 54. `android/app/src/main/java/app/mellowclock/scheduling/Reconciler.kt` (Create) — Stage 2
*   **Type / Scope**: Sync logic.
*   **Proposed Changes**: Same seven steps as iOS. In step 6 it re-sets every `armed` alarm and cancels the `PendingIntent` of every alarm that is not `armed`. Serialised with a `Mutex`; a request during a pass triggers one more pass. Logs to `EventLog`.

##### 55. `android/app/src/main/java/app/mellowclock/ringing/AlarmService.kt` (Create) — Stage 2
*   **Type / Scope**: Foreground service.
*   **Proposed Changes**: The eight AlarmService steps in the Technical Plan: `startForeground(id, notification, FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)` (or media playback) within 5 seconds; the sound check with the once-a-second retry for `unreadable`; looping playback; `FadeShaper`; auto-stop at scheduled time + 3 minutes (also on the error screen); a partial wake lock while ringing; `START_REDELIVER_INTENT`; a second alarm replacing the first. On stop it runs the Reconciler (which turns a past one-time alarm off) and logs `fired` (scheduled and actual time), `dismissed` or `autoStopped`.

##### 56. `android/app/src/main/java/app/mellowclock/ringing/FadeShaper.kt` (Create) — Stage 2
*   **Type / Scope**: Fade ramp.
*   **Proposed Changes**: `volumeAt(spec: FadeSpec, elapsedMs: Long): Float` returns the amplitude of `gain_dB` at `elapsedMs` (1.0 at or after 24 000 ms). `start(player, scheduledAt, clock)` posts a 50 ms repeating task on the player's looper that sets `player.volume = volumeAt(...)` and stops after 24 s; `stop()` cancels it. The clock is injected for tests.

##### 57. `android/app/src/main/java/app/mellowclock/ringing/AlarmActivity.kt` (Create) — Stage 2
*   **Type / Scope**: Activity (Compose).
*   **Proposed Changes**: Full-screen alarm screen with time, label, the fade progress, "Stops by itself at <time>" and a large Dismiss button, or the error message when the sound is missing. Dismiss sends a stop command to `AlarmService`. Back does not dismiss.

##### 58. `android/app/src/main/java/app/mellowclock/ringing/AlarmNotifications.kt` (Create) — Stage 2
*   **Type / Scope**: Notifications.
*   **Proposed Changes**: Creates the `alarm` channel (high importance, no sound, no vibration; the service plays the audio) and the `blocked` channel (low importance, silent). The ringing notification sets `CATEGORY_ALARM`, `setFullScreenIntent(pi, true)`, `setOngoing(true)` and a Dismiss action, which is the only way to dismiss when full-screen intent is denied. The blocked-alarm notification is posted when `AlarmService` or the Reconciler blocks an alarm while the app is not on screen.

##### 59. `android/app/src/main/java/app/mellowclock/diagnostics/EventLog.kt` and `HealthCheck.kt` (Create) — Stage 2
*   **Type / Scope**: Diagnostics.
*   **Proposed Changes**: `EventLog` is the same 500-event ring buffer and record format as iOS, in device-protected storage, with export through the share sheet. `HealthCheck` reports notifications enabled, `canUseFullScreenIntent()` on API 34+, DND blocking alarms (`getConsolidatedNotificationPolicy()` and `PRIORITY_CATEGORY_ALARMS`), and `isIgnoringBatteryOptimizations` on Samsung, Xiaomi or OnePlus.

##### 60. `android/app/src/main/java/app/mellowclock/ui/*` (Create) — Stage 2 (import parts Stage 3)
*   **Type / Scope**: Compose screens.
*   **Proposed Changes**: `MainActivity`, `AlarmListScreen`, `AlarmEditorScreen` (saving requires notification permission), `SoundPickerSheet` (import uses `ACTION_OPEN_DOCUMENT` with `audio/*`; progress and rejection rows), `OnboardingScreen`, `SettingsScreen` (health-check warnings with buttons to `ACTION_APP_NOTIFICATION_SETTINGS`, `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` and `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`; diagnostics export). Behaviour matches the iOS screens (files 34–38). While `AlarmService` is playing, opening the app shows a Dismiss button at the top of `AlarmListScreen`: Spike 0 showed that with notifications revoked after an alarm was set, the sound plays with nothing else on screen.

##### 61. `android/app/src/main/res/values/strings.xml` (Create) — Stage 2
*   **Type / Scope**: Strings.
*   **Proposed Changes**: All user-facing text. Error and rejection messages are copied word for word from `PARITY.md`.

##### 62. `android/app/src/test/java/app/mellowclock/*` (Create) — Stage 2
*   **Type / Scope**: Unit tests (JUnit, Robolectric).
*   **Proposed Changes**:
    *   `AlarmRulesTest`: same cases as iOS.
    *   `AlarmStoreTest`: decode and re-encode `spec/golden/alarm_store_v1.json` to identical JSON; load failures leave the file untouched.
    *   `SoundLibraryTest`: the four states, including a missing file reported as `absent`, not `unreadable`.
    *   `ReconcilerTest` with a fake `AlarmScheduling`: same cases as iOS.
    *   `AlarmRepositoryTest`: state transitions; `deleteSound` order and failed cancel; `deleteAlarm` cancels before removing.
    *   `FadeShaperTest`: `volumeAt` within ±0.5 dB of `golden/fade_gain_v1.csv` at every 0.5 s; late starts at 0, 10, 23.9 and 24+ seconds elapsed; with a fake clock, the volume steps every 50 ms and stops at 24 s.
    *   `AlarmServiceTest` (Robolectric): unreadable retry then late start; auto-stop at scheduled time + 3 minutes; a second alarm replaces the first; `setStreamVolume` is never called (checked through a shadow `AudioManager`).
    *   `SystemEventReceiverTest`: each system event runs the Reconciler.
    *   `ImportPipelineTest` and `AudioProcessingTest`: every `spec/golden/import_cases/` case, including trim offset, loudness and envelope.

##### 63. `android/app/src/androidTest/java/app/mellowclock/AlarmFlowTest.kt` (Create) — Stage 2
*   **Type / Scope**: Instrumented test (API 33 emulator in CI).
*   **Proposed Changes**: Schedules an alarm 1 minute ahead, waits for `AlarmService`, checks the notification and activity appear, dismisses, and checks a one-time alarm turned off. A second test deletes the sound file before firing and checks the error appears with no `MediaPlayer` started.

##### 64. `android/app/src/main/res/` icons (Create) — Stage 2
*   **Type / Scope**: Resources.
*   **Proposed Changes**: Adaptive launcher icon and notification icon.

#### Design documentation

##### 65. `docs/designs/mellowclock.md` (Modify) — Stage 0 and Stage 4
*   **Type / Scope**: Documentation.
*   **Proposed Changes**: Update with Spike 0 results (Open Questions, Spike 0 table, Risks) and with any rule changes made during the parity pass.

### Verification Plan

*   **Compilation/Build**:
    *   `swift build` in `tools/renderer/`.
    *   `xcodebuild -project ios/MellowClock.xcodeproj -scheme MellowClock build`.
    *   `./gradlew assembleDebug`, run in `android/`.
*   **Unit Tests**:
    *   `swift test --enable-code-coverage` in `tools/renderer/` (FadeKit and the renderer).
    *   `xcodebuild -project ios/MellowClock.xcodeproj -scheme MellowClock -destination 'platform=iOS Simulator,name=iPhone 17,OS=26.1' test` (app tests, which also exercise FadeKit through the import pipeline).
    *   `./gradlew testDebugUnitTest`, run in `android/`.
*   **Static Analysis & Linting**: Swift 6 strict concurrency checking at build time (run `xcodebuild analyze` locally when needed); `./gradlew lint` with the `lint {}` block in file 43. No third-party lint tools.
*   **Test Coverage Requirement**: 90% line coverage for `AlarmRules`, `Reconciler`, `SoundLibrary`, `AppModel` / `AlarmRepository`, `FadeShaper` and `AudioProcessing` / `FadeKit`, enforced in CI by `xccov` (iOS, Swift package) and Kover (Android). UI code is not measured.
*   **Spec checks**: `make_golden.py --check`, `mellow-render --check`, JSON well-formedness and `check_shipped_sounds.sh` in the CI `spec` and `ios` jobs.
*   **E2E/Integration**:
    *   Android instrumented `AlarmFlowTest` on an API 33 emulator in CI.
    *   Every row of `spec/PARITY.md` passes on the device matrix:
        *   iPhone on iOS 26.1 and on the latest iOS 26.x;
        *   an Android 13 device;
        *   Pixel on Android 14 and Android 16;
        *   Samsung on One UI 7 (Android 15);
        *   Xiaomi on HyperOS (Android 15).
    *   Each manual row records the date and device in `spec/PARITY.md`. iOS fire timing is checked in these manual rows, because the iOS app cannot log it.
*   **Release gate**: as defined in Non-Functional Requirements (10 testers per platform, 14 nights, every miss traced, an unexplained miss blocks release).

--------------------------------------------------------------------------------

<!-- Provenance: Indicates initial structural drafting via EGM. -->

*Drafted with EGM (Elephant-Goldfish Model)*
