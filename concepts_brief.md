# MellowClock
* **Author:** Yogesh
* **Date:** 2026-11-28 (revised after round-2 review)

## Overview

MellowClock is a free mobile app that does one thing: it is an alarm clock. It runs on iOS 26.1+ and Android. When an alarm fires, it plays a sound that starts quietly and rises to full volume, so the user wakes gradually instead of being jolted awake.

The fade starts at the alarm time. The alarm has no snooze: the user can only dismiss it.

**On iOS** the fade is written into the audio file itself, because developer reports say AlarmKit plays at the ringer volume and gives apps no volume control. Every alarm file is 30 seconds long, with the fade built into those 30 seconds. If AlarmKit loops the file, the fade starts again from quiet each loop. The author accepts that.

**On Android** the app uses its own live volume ramp: it plays the sound on the alarm stream and raises the volume while it plays. (Author decision, round 2. This reverses the round-1 rule that both apps behave the same.) The recommended form is in P1.

The app ships with nature sounds: birds, ocean waves, flowing water and chimes. Users can also import their own audio. The app copies an imported file into its own storage and processes it on the device. On iOS it renders a 30-second file with the fade built in. If an import cannot be processed, the import is rejected and the user picks a bundled sound when saving the alarm. There is no substitute sound at alarm time.

If an alarm's sound file is missing, the app plays no alarm sound and shows an error on screen (author decision R2-7). P3 describes how this works on each platform, and the one iOS case it cannot cover.

Peak loudness is set by the user's ringer volume (iOS) or alarm volume (Android). The app cannot raise it.

**Positioning.** Gradual-volume alarms are already common. Android's stock Clock has one. On iOS there are about ten competitors, including Peter's Gentle Alarm (free, 1 to 60 minute fades), Rising Tunes (fades the user's own songs) and Alarmax (built on AlarmKit) (research notes §1). After round 2, MellowClock's iOS fade is 30 seconds and its Android ramp is 30 seconds, so a fade on its own does not set it apart on either platform. The remaining candidates are: free with no subscription, a curated set of nature sounds, and use of AlarmKit. The brief still has to say which of these is the reason to choose it.

**Glossary.**

| Term | Meaning |
| :-- | :-- |
| Baked fade | The volume rise is written into the audio samples ahead of time (iOS). It is not applied while the sound plays. |
| Live ramp | The player's gain is raised while the sound plays (Android). The user's alarm-volume setting is not changed. |
| Stem | An un-faded, loopable, loudness-normalised version of a sound. Android plays it directly. iOS files are rendered from it. |
| Floor | The starting level of the fade, in dB below peak. |
| Ramp | The part of the fade where level rises from the floor to peak. Its length is T. |
| Hold | The time after the ramp spent at peak: the end of the iOS file, or the rest of the alarm on Android. |
| Peak | The loudest level. Actual loudness = peak × system volume (ringer on iOS, alarm stream on Android). |
| Fade Spec | One versioned document and data table that defines the file length, floor, curve `gain_dB(t)`, T, loudness target and formats for both platforms. |
| Ringer volume (iOS) | The "Ringtone & Alerts" volume. This is not the media volume. |
| Alarm stream volume (Android) | The separate "Alarm" volume slider, distinct from ringer and media. |
| First unlock | The first time the user unlocks the phone after a reboot. Before it, some protected files cannot be read. |
| Device-protected storage (Android) | App storage that can be read before first unlock (direct boot). The default app storage cannot. |
| Blocked alarm | An alarm the app has turned off because its sound is missing or invalid. Different from an alarm the user turned off. |

**Reviewer status (round 2).**

| Reviewer | Status |
| :-- | :-- |
| `egm-design` | completed |
| `egm-codebase-details` | completed |
| `egm-zoom-out` | completed |
| `egm-comprehension` | completed |
| `egm-implementation-readiness` | completed |
| `egm-structural` | completed |
| `egm-inventive-catalyst` | completed |

## Analysis

### Severity summary of round-2 findings

Ranked after removing duplicates. "Consequence" marks an effect of a fixed author decision. It is not a request to reverse that decision.

- **Blocker: files that exist but cannot be read yet would count as missing.** Raised by all 7 lenses. Phones often reboot overnight for OS updates. On Android, the default app storage cannot be read until first unlock, so a boot-time check (`LOCKED_BOOT_COMPLETED`) or a fire-time check would find imported sounds "missing", turn alarms off or play nothing, although the user deleted nothing. On iOS, a sound file whose protection class blocks reads before first unlock may look missing to AlarmKit, which may then play the system default sound. Fix: keep alarm sounds where they can be read before first unlock (Android device-protected storage; iOS `FileProtectionType.none` or `.completeUntilFirstUserAuthentication`, chosen by Spike 0), and make the check tell "absent" from "unreadable right now". Folded into P3.
- **Blocker: the brief gave four conflicting answers for a missing file.** Raised by comprehension and structural. R2-5 limited the rule to files removed by the user; R2-7 says no sound plus an error; the old Known-risks text said "no warning"; the Overview, Goals, import gate and D4 described a fallback sound that read as a fire-time substitute. Resolved in this revision: one rule (see P3), the fallback applies only at import time, and the "no warning" risk is removed.
- **Blocker: the Fade Spec has no numbers.** Raised by implementation-readiness, design, structural and inventive-catalyst. "Same curve and starting level" cannot be built or tested without a floor value, a curve formula, T, a loudness target and formats. Provisional values are in P1.
- **Major: P1 does not say what the Android ramp changes.** Raised by all 7 lenses. If it changes the system alarm slider (`setStreamVolume(STREAM_ALARM)`), the ramp moves in about 7 to 15 coarse steps and cannot follow a smooth dB curve, it changes the user's own setting, and a crash or OEM kill mid-ramp leaves the user's alarm volume low for every later alarm. Fix: ramp the player's gain with `VolumeShaper` (API 26+) and never write the stream volume. Folded into P1.
- **Major: file length and ramp length were treated as one number (consequence of R2-1 and R2-3).** Raised by design, codebase-details, comprehension, implementation-readiness, structural and inventive-catalyst. If the ramp fills all 30 seconds, the iOS file reaches peak only at its last sample. When it loops, it drops from peak to the floor at once, every 30 s. If iOS 26.0 plays the file once, as one report says, the user gets about 30 mostly quiet seconds and then silence. Recommendation: a ramp of about 24 s followed by a short hold inside the same file (P1). This keeps R2-1 and R2-3 but moves the peak in the R2-3 example from 7:00:30 to about 7:00:24, which needs the author's approval.
- **Major: the P2 missing-file row is not true on iOS.** Raised by all 7 lenses. P3's own gap case, and the forum report that `AlertSound.named` plays the default sound when the named file is missing, mean iOS cannot promise "no sound plus an error" in every case. The row must be a known platform exception until Spike 0 answers.
- **Major: the "after 30 s" iOS behaviour depends on the iOS version.** Raised by design, codebase-details, zoom-out and comprehension. Reports say 26.0 plays a custom sound once and 26.1 loops it. The P2 row and the minimum iOS version both depend on this (consequence of R2-1).
- **Major: no auto-stop.** Raised by all 7 lenses. P1 holds at peak until dismissed, which is open-ended. The stock Clock stops after a set time (10 minutes by default, unverified). AlarmKit may have its own limit. Recommendation: a fixed auto-stop on Android (for example 10 minutes), set after Spike 0 measures AlarmKit, and listed in P2.
- **Major: imports on Android were under-specified.** Raised by design, codebase-details, zoom-out, comprehension and structural. If Android keeps a document-picker (SAF) URI instead of a copy, the user deleting or moving the original, or a revoked permission, makes missing files routine. The stem length, its loop seam, and which part of an imported track iOS uses were also undefined. Fix: copy every import into app storage; the same excerpt start on both platforms (P1).
- **Major: P3's state model and lifecycle were undefined.** Raised by structural, implementation-readiness and comprehension. "Turns that alarm off" mixed a user's choice with a system block, lost the user's intent for repeating alarms, and gave no rule for turning the alarm back on. P3's checks also duplicated the D4 reconciliation pass, and its "after deletion" trigger conflicted with Stage 5's "a sound in use cannot be deleted". Fix: a `blocked(reason)` state, one reconciliation pass, one delete policy (P3).
- **Major: most missing-file causes can be prevented.** Raised by design, codebase-details, zoom-out and inventive-catalyst. The user cannot reach `Library/Sounds` (iOS) or app-private storage (Android) from outside the app, and iOS does not purge them (only `Caches` and `tmp`). If bundled iOS files ship inside the app bundle, imports are copied in, file names are unique and never reused, and in-app delete is ordered, the realistic remaining causes are backup restore, device migration and storage faults. This shrinks the iOS gap.
- **Major: an error the user does not see is not much use.** Raised by design, codebase-details, comprehension and inventive-catalyst. An alarm blocked at boot or in the background shows its error only when the user next opens the app. Recommendation: also post a silent local notification with the same text. It is not an alarm sound, so it stays within R2-7. Consequence of R2-7: on Android, the fire-time error appears on a silent screen while the user is asleep.
- **Major: one curve, three implementations.** Raised by structural, codebase-details and inventive-catalyst. The build-time renderer for bundled iOS files, the on-device iOS renderer for imports and the Android live ramp can drift apart. Fix: one `gain_dB(t)` table in the Fade Spec, with conformance tests on all three paths.
- **Major: the Android loop seam becomes audible.** Raised by design, codebase-details, zoom-out and implementation-readiness. On iOS the restart from quiet hides the seam. On Android, holding at peak exposes it on every loop. MP3 and AAC add padding gaps; `MediaPlayer.setLooping` leaves gaps on some devices. Fix: WAV or Ogg Vorbis stems with a crossfaded loop point, and a Spike 0 comparison of `MediaPlayer` and Media3 looping.
- **Major: Android behaviours with no rule.** Raised by codebase-details, comprehension and implementation-readiness. Do Not Disturb with "Alarms" turned off mutes `USAGE_ALARM` audio on Android, while AlarmKit breaks through Focus. Audio focus during a phone call, Bluetooth and headphone routing, and the foreground service type (`systemExempted` or `mediaPlayback`) are undecided.
- **Major: migration hazards.** Raised by implementation-readiness and structural. A Fade Spec change makes existing iOS renders stale; re-rendering under the same name while AlarmKit may read it is unsafe. The alarm record needs `schemaVersion`, a stable sound ID, `blockedReason` and the spec version from v1. Moving Android imports to device-protected storage later would be a data migration, so v1 should start there.
- **Major: observability.** Raised by codebase-details. iOS app code does not run when AlarmKit fires, so iOS fire-time behaviour cannot be observed. Android can log it. An on-device event log with reason codes is the only way to triage "didn't wake me".
- **Major (consequence): differentiation.** Raised by design, zoom-out, comprehension. A fixed 30-second Android ramp is roughly what the free stock Clock already offers. A 30-second iOS fade is shorter than competitors' 1 to 60 minute fades.
- **Major (consequence): iCloud restore to a new phone.** Raised by implementation-readiness and inventive-catalyst. AlarmKit alarms are probably not restored. The app may show alarms as on while none are scheduled until it is opened. Spike 0 should test this and "Offload Unused Apps".
- **Nits.**
  - A file of exactly 30.0 s may hit a limit inherited from notification sounds (files must be under 30 s, unverified for AlarmKit). Use about 29.5 s until Spike 0 tests 29 s and 31 s.
  - Storage is no longer a concern: a 30 s mono 22.05 kHz 16-bit LPCM file is about 1.3 MB, so the IMA4 question can be dropped.
  - Error wording: "was deleted" assumes a cause the app may not know. Use "can't be found".
  - The P3 example uses an alarm label; labels are not in the alarm options list. Add labels or change the example.
  - The round-1 timbral crescendo does not fit an un-faded looping Android stem (it would repeat every loop). Keep it out of v1 stems, or use the intro-plus-loop stem split (Alternatives).
  - "Shared import pipeline" means a shared written spec and shared test vectors unless D5 picks a shared code core.
  - The R2 decision table was split by a blank line and rendered as two tables. Fixed.
  - Vibration during the quiet phase, and on the Android missing-file screen, is undecided (D8).

### Inventive contradictions (round 2)

Round-1 contradictions about long fades, ramp-length storage and strict parity were resolved by R2-1 and R2-6 and are removed.

| # | Contradiction | What conflicts |
| :-- | :-- | :-- |
| C1 | Gentle start vs. the iOS loop | A low floor makes 7:00:00 gentle, but each loop then drops further from peak. The first loop cannot differ from later loops because AlarmKit replays one file. |
| C2 | Checking for missing files vs. files that exist but are locked | A strict check catches real loss but disables valid alarms after an overnight reboot. A loose check misses real loss. |
| C3 | One fade curve vs. three implementations | Two iOS renderers and one Android live ramp must produce the same envelope, but share no code unless D5 chooses so. |
| C4 | Hold at peak on Android vs. a seamless loop | Holding at peak is better for waking, but makes every loop seam audible. |
| C5 | Free choice of import vs. one defined excerpt | iOS can use only about 30 s of a track; Android can play all of it. Users may hear different audio on each platform. |
| C6 | Letting the user delete sounds vs. never losing an alarm silently | Blocking deletion frustrates the user; allowing it creates the missing-file case R2-5 describes. |

### Suggested patterns

- **Readable before first unlock (C2).** Alarm sounds and alarm data live where they can be read before first unlock. The check has three outcomes: available, absent or invalid (blocks the alarm), and unreadable right now (retry, never block).
- **Prevent before detect (C2, C6).** Bundled iOS files ship inside the app bundle under versioned names that are never renamed (a CI check fails the build if a shipped name disappears). Imports are copied in. Every render gets a new unique name and is never overwritten. Detection is a backup, not the main defence.
- **Master copy and repair (C2).** iOS keeps each rendered import in Application Support and mirrors it into `Library/Sounds`. If the mirror is missing but the master exists, the app re-copies it instead of blocking the alarm.
- **One gain table (C3).** The Fade Spec ships `gain_dB(t)` as a data table sampled about every 0.5 s. iOS renderers apply it to samples. Android converts it to linear-amplitude `VolumeShaper` points (amplitude = 10^(dB/20)). Golden test: apply the table to the stem offline and compare with the iOS render, ±1 dB per 1 s RMS window.
- **Shape the file for the loop (C1).** Within the 30 s file: rise over about 24 s, hold at peak for the rest, and end with a short release into the floor so the loop sounds like a dip, not a cliff. Prefer sounds with a natural envelope (waves) or sparse events (birds, chimes), where a dip sounds intended.
- **Crossfaded loop point (C4).** Every stem, bundled or imported, gets a crossfaded loop point and is stored as WAV or Ogg Vorbis.
- **Same excerpt start (C5).** After leading silence is trimmed, both platforms start from the same point. The first T seconds on Android match the iOS file.
- **Ordered delete (C6).** Deleting a sound in use shows which alarms it affects, then blocks those alarms, cancels them with the OS, waits for confirmation and only then deletes the file.
- **Loudness normalisation.** Every stem is normalised to one LUFS target with a true-peak limit, so the iOS peak and the Android peak at gain 1.0 match relative to their system volumes.
- **Single source of truth with reconciliation.** The app's alarm store is authoritative. One reconciliation pass pushes it to the OS and checks sound availability (P3), on launch, on foreground, after an alarm or sound change, and on Android system events (`LOCKED_BOOT_COMPLETED`, `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`, `MY_PACKAGE_REPLACED`). On iOS it compares `AlarmManager.shared.alarms` with the store.

### Secondary trade-offs

- A higher floor (about -24 dB rather than -35 dB) makes each loop dip smaller but makes 7:00:00 less gentle.
- A hold at the end of the iOS file shortens the ramp to about 24 s.
- `FileProtectionType.none` on iOS and device-protected storage on Android leave imported audio less protected at rest. The files are the user's own audio, not sensitive data, so this is judged acceptable.
- A master copy plus mirror doubles iOS import storage (about 1.3 MB per import).
- Copying imports into app storage uses space. A length cap on Android stems and an overall storage cap limit it.
- The `VolumeShaper` curve is piecewise linear in amplitude, so the dB curve is approximated with many points.
- A notification for blocked alarms adds a notification permission request on both platforms.
- A fixed Android auto-stop means an unattended phone eventually goes quiet. That is the stock Clock's behaviour.

### Ideal Final Result

On iOS, each alarm is one rendered and checked 30-second file, stored where it can be read before first unlock and named so it is never overwritten. No app code runs at alarm time. On Android, the same gain table drives a `VolumeShaper` on the player, from the same stem, and the user's volume setting is never touched. A sound can disappear only when the user deletes it in the app, and that blocks and cancels the affected alarms before the file is removed. "Missing file" is then a user decision, not a system accident.

## Goals vs. Non-Goals

**Goals (v1)**
- Alarms fire on time through the system alarm mechanism: AlarmKit on iOS; `AlarmManager.setAlarmClock()` plus a full-screen activity on Android.
- The fade starts at the alarm time and follows one versioned Fade Spec on both platforms: from the floor to peak over T, then hold. On iOS this is baked into a 30-second file; on Android it is a live player-gain ramp (P1).
- Bundled nature sounds: birds, ocean waves, flowing water, chimes.
- Users can import their own audio through the Files app or Android's document picker. The file is copied into app storage and processed through the import gate. If processing fails, the import is rejected with a reason and a next step.
- Dismiss only.
- A missing or invalid sound file means no alarm sound and an on-screen error (R2-7), implemented as in P3.
- A parity contract written as testable properties (P2).
- Accurate claims. "Gentle" is described as a feeling: less stress, less jolt. The research notes (§2.2, §2.5) do not support claims of improved alertness.

**Non-Goals (v1)**
- A loud backup or failsafe alarm, or any response to oversleeping (author decisions, rounds 1 and 2).
- Snooze (author decision, round 2).
- Fades longer than the 30-second file on iOS (author decision, round 2). A longer Android-only ramp is deferred (Alternatives).
- Playing a substitute sound when an alarm's sound file is missing (author decision, round 2).
- Sleep sounds, sleep tracking, smart wake windows, breathing content.
- Support for iOS versions before 26.1 or a background-audio fallback (R3-2).
- Vibration (R3-4).
- Importing DRM-protected or streaming-service tracks (Apple Music, Spotify, YouTube Music).
- Ads in v1. If ads are added later, no ad SDK or third-party code may run in the scheduling, firing or dismissal path or on the full-screen alarm screen.
- Claiming identical loudness on both platforms.
- Changing the user's system alarm or ringer volume.

## Alternatives Weighed

| Option | Outcome | Technical reason |
| :-- | :-- | :-- |
| Support iOS before 26 with notification sounds or all-night background audio | Rejected by author: iOS 26+ only. | Notification sounds are capped at 30 s and are silent in silent mode. Background audio stops if the user force-quits the app or iOS ends it. |
| Live volume ramp on Android | Rejected in round 1; **adopted by author in round 2.** | It is simpler on Android: no baking and no storage cost, and it matches the stock Clock. |
| Same pre-faded files on Android (strict parity) | Rejected by author in round 2. | It removes a capability Android already has and leaves the app doing less than the stock Clock. |
| Long (multi-minute) baked iOS files | Rejected by author in round 2: 30-second files. | Avoids depending on unverified long-file playback and large files. The cost is a short ramp that restarts on every loop. |
| Snooze | Rejected by author in round 2. | Dismiss only. |
| Loud backup alarm, failsafe, or a low-volume warning | Rejected by author (oversleeping is not a v1 concern). | Every major competitor has a backup (research notes §2.5). Recorded under Known risks. |
| Sleep sounds, tracking, smart wake windows | Rejected by author: alarm clock only in v1. | Smart wake windows also have weak independent evidence (research notes §2.3). |
| Leave user imports out of v1 | Rejected by author: imports are in v1. | Reviewers flagged imports as the most complex v1 feature. Kept, with the import gate, and staged after the bundled-sound release path so it can be cut without blocking it. |
| iOS only for v1, Android later | Rejected by author: both platforms. | Android differentiation is weakest and OEM background killing adds risk. Recorded as an open product risk. |
| Android ramp by changing the alarm stream volume (`setStreamVolume`) | Rejected (round 2). | Coarse steps, changes the user's setting, and leaves it changed after a crash. |
| Android copies the iOS loop restart | Rejected (round 2). | The iOS restart is a platform limit, not a wanted behaviour. |
| Longer Android-only ramp (for example 1 to 5 minutes) | Deferred. | Cheap to build, and it would answer the stock Clock. It needs a second setting and makes the platforms feel different. Revisit after v1. |
| Intro stem plus separate loop stem per sound | Deferred. | Lets a timbral crescendo live only in the first T seconds, so Android never repeats it. Doubles sound-design work and needs gapless playlist playback. Adopt only if bundled sounds get a crescendo. |
| Fire-time fallback to a bundled sound when a file is missing | Rejected by author (R2-7). | No substitute sound. The bundled sound is offered only when an import fails. |
| Android keeps a SAF URI to the user's original file | Rejected (round 2). | The original can be deleted or moved and the permission revoked, making missing files routine. It also cannot be read before first unlock. |
| Block deletion of a sound in use | Rejected by author (R3-5): ask, then turn alarms off. | Simpler, but forces the user to change every alarm first. |
| Full 30-second ramp on iOS | Rejected by author (R3-1): 24 s ramp plus ~6 s hold. | With a 30 s ramp, every loop drops from peak straight to the floor. |
| Support iOS 26.0 | Rejected by author (R3-2). | Reported to play a custom sound once and then stop. |
| Separate missing-file check loop | Rejected (round 2). | Would duplicate and drift from D4 reconciliation. The check runs inside the single reconciliation pass. |
| IMA4-compressed iOS files | No longer needed. | A 30 s mono LPCM file is about 1.3 MB. LPCM removes an AlarmKit codec question. |
| Cross-platform UI framework (Flutter, React Native) | Leaning rejected; pending D5. | The difficult parts (AlarmKit, Android receivers, the full-screen activity, direct boot, `VolumeShaper`) are native anyway. |
| FFmpegKit for decoding | Rejected. | Retired and archived in 2025. Use AVFoundation on iOS and MediaExtractor/MediaCodec or Media3 on Android. |
| Importing through `MPMediaPickerController` (Music library) | Rejected for v1. | Subscription and cloud-only items return a nil `assetURL`. Use the Files picker or SAF (`ACTION_OPEN_DOCUMENT`), which also avoids `READ_MEDIA_AUDIO` review. |

## Key Decisions & Staging for Next Steps

### Author decisions, round 2 (these override anything in this brief that conflicts)

| ID | Decision | Consequence the author accepts |
| :-- | :-- | :-- |
| R2-1 | iOS alarm files are 30 seconds long, with the fade built into those 30 s. If AlarmKit loops the file, the fade restarts from quiet. | On iOS, "gentle" means a 30-second rise followed by a repeating quiet-to-loud pattern. It is not a multi-minute fade like competitors' 1–60 min options. |
| R2-2 | The user must be able to dismiss the alarm. There is no snooze. | Snooze is removed from D8 and Staging. |
| R2-3 | The fade starts at the alarm time. | At 7:00 the sound starts quietly. On iOS it reaches its peak at 7:00:30. (P1 recommends a ramp of about 24 s, which would move this to about 7:00:24; pending author approval.) |
| R2-4 | Oversleeping is not a product concern for v1. | It stays out of the goals. It is listed under known risks for the record only. |
| R2-5 | If a sound file is missing, the alarm does not work. If the user's own action removed the file, the app must not play an alarm. | The open question is whether iOS respects this (see Remaining open questions). |
| R2-6 | Android uses a live volume ramp. | The two apps no longer share one method. D1 (parity) and the "Live volume ramp on Android" alternative are reversed. |
| R2-7 | If a sound file is missing, the app does nothing (no alarm sound) and shows an error message on screen. | See P3 for how this is carried out on iOS, where the app is not running when AlarmKit fires. |

### Author decisions, round 3 (override anything in this brief that conflicts)

| ID | Decision | Consequence / open point |
| :-- | :-- | :-- |
| R3-1 | Ramp length T = 24 s on both platforms. The iOS 30-second file holds at peak for the last ~6 s. | At 7:00 the sound starts quietly and reaches peak at about 7:00:24. Settles the T row in P1. |
| R3-2 | Minimum iOS version is 26.1. | Resolves D11. Avoids the reported 26.0 behaviour where a custom sound plays once and stops. |
| R3-3 | Auto-stop after 3 minutes with no dismissal, on both platforms. | Android: the foreground service stops at 3 min. iOS: the app is not running when AlarmKit fires, so Spike 0 (I1) must show whether AlarmKit lets an app set an auto-stop. If it does not, P2 records this as a known iOS exception. |
| R3-4 | No vibration. | Android: the alarm plays with no vibration. iOS: Spike 0 must check whether AlarmKit vibrates by default and whether an app can turn it off. If it cannot, P2 records a known iOS exception. |
| R3-5 | Deleting a sound an alarm uses: ask, then turn those alarms off (blocked state). | Adopts P3's confirm-and-block delete. The "Block deletion of a sound in use" alternative is rejected. |

Reading R2-5 and R2-7 together (recommended, pending author approval): "missing" means the file is absent or cannot be decoded, for any cause. The result is always no alarm sound plus an on-screen error. "Does nothing" means plays no sound, not shows nothing.

### Recommended proposals (revised after round-2 review; recommended, pending author approval)

**P1. Android ramp, and the shared Fade Spec. (Recommended, pending author approval.)**

*Fade Spec v1 (provisional numbers, tuned by listening in Stage 2 and confirmed by Spike 0):*

| Item | Value |
| :-- | :-- |
| iOS file length | About 29.5 s (30.0 s if Spike 0 shows AlarmKit accepts it). |
| Ramp length T | 24 s on both platforms (R3-1). |
| Floor | -24 dB below peak (listening range to test: -18 to -30 dB). |
| Curve | Linear in dB: `gain_dB(t) = F · (1 − t/T)` for 0 ≤ t ≤ T, then 0 dB. Amplitude = 10^(gain_dB/20). Shipped as a table sampled every 0.5 s. |
| iOS file shape | Ramp 0 to T, hold at peak, then a release of about 1 s into the floor at the end, so a loop sounds like a dip. A 10 ms fade-in at the start to avoid a click. |
| Loudness | Stems normalised to one integrated LUFS target (for example -16 LUFS) with a -1 dBTP true-peak limit. |
| iOS format | Mono LPCM `.wav`, 22.05 or 24 kHz, 16-bit (about 1.3 MB). |
| Android stem format | WAV or Ogg Vorbis, with a 100–200 ms crossfaded loop point. No MP3 or AAC. |
| Version | Each rendered file and each alarm record stores the spec version. |

*Android playback:*
- A foreground service (type chosen in Spike 0; `systemExempted` is the candidate) plays the stem on a loop through `MediaPlayer` or Media3, with `AudioAttributes` `USAGE_ALARM` and `CONTENT_TYPE_SONIFICATION`. The ramp runs in the service, not the alarm screen, so it still works if full-screen intent is revoked.
- The ramp is a `VolumeShaper` on the player's gain, built from the Fade Spec table. The app never changes `STREAM_ALARM`. Peak = gain 1.0 × the user's alarm volume.
- Gain is computed from the time elapsed since the scheduled alarm time. If playback starts late or the service restarts, the ramp resumes at that point on the curve. It never restarts from the floor.
- After T, Android holds at peak until the user dismisses or the 3-minute auto-stop (R3-3) ends the alarm. No vibration (R3-4).

*Sources and pipeline:*
- Each bundled sound ships as one stem. The iOS files for bundled sounds are rendered from the stems at build time and shipped in the app bundle. Android ships the stems in `res/raw`, which can be read before first unlock.
- Imports on both platforms: copy into app storage → decode → trim leading silence → normalise → make loopable (crossfade; extend short clips with crossfaded repeats) → check. Android stores the result as the stem, with a length cap (for example 10 minutes), in device-protected storage. iOS then applies the fade, cuts to the file length, re-decodes and checks duration, peak and non-silence, and writes the file under a new unique name.
- Both platforms start from the same point after trimming, so the first T seconds match.
- "Shared pipeline" means one written spec and shared golden test vectors, unless D5 chooses a shared code core.

*Tests:*
- Unit: the `VolumeShaper` points match the gain table within ±0.5 dB at every second.
- Golden: each iOS render matches the gain table applied to its stem, ±1 dB per 1 s RMS window.
- Device: an Android capture at fixed alarm volume is within ±1 dB of the iOS golden envelope over 0 to T, and flat ±1 dB after T. Loop seam gap under 20 ms with no click.

*Why these choices:* one curve on both platforms; Android holds at peak because the iOS restart is a platform limit; player gain because the stream slider is coarse and belongs to the user.

**P2. Parity contract. (Recommended, pending author approval.)**

Each "Must match" row becomes a numbered test case in the Stage 1 parity matrix, run with the same input on both platforms.

| Property | Rule | Type |
| :-- | :-- | :-- |
| Bundled sounds | Same list, names and stable sound IDs. | Must match |
| Start time | The sound starts at the set time, within 2 s. Late starts resume on the curve (Android). | Must match |
| Fade envelope | Gain relative to peak matches the Fade Spec table, ±1 dB per 1 s window, over 0 to T. Measured on the rendered file (iOS) and the gain function (Android), not on speaker loudness. | Must match |
| Loudness target | Same LUFS target and true-peak limit on every stem. | Must match |
| Dismiss | Dismiss only, no snooze. | Must match |
| Alarm options | Time, repeat days, sound, label (if added), on/off. Repeat rules as decided in D8. | Must match |
| Alarm rules | Maximum number of alarms, same-minute policy, DST and time-zone rule, one-time alarm turns off after dismissal (D8). | Must match |
| Auto-stop | Same duration, or a documented difference if AlarmKit imposes its own. | Must match (pending Spike 0) |
| Vibration | Same policy (D8). | Must match |
| Import rules | Accepted formats (the set both decoders read), rejection reasons, message wording, excerpt start point. | Must match |
| Missing-file rule | No alarm sound and an on-screen error, wherever the app controls it. Same blocked-alarm lifecycle and error wording. | Must match |
| After T | iOS: hold to the end of the file, then loop from the floor (26.1+) or silence (26.0, if Spike 0 confirms). Android: hold at peak to dismissal or auto-stop. | May differ |
| Imported track length | iOS uses about 30 s. Android loops the stem up to its length cap. | May differ |
| Peak cap | iOS ringer volume vs Android alarm volume. | May differ |
| How the fade is made | Baked file vs live player gain. | May differ |
| Alarm screen and error location | AlarmKit system UI and the alarm list (iOS) vs the app's full-screen screen and the alarm list (Android). Both also post a notification when an alarm is blocked. | May differ |
| Permissions and setup | Whatever each OS requires. | May differ |
| Phone call, Bluetooth, headphones | Platform behaviour. | May differ |
| Do Not Disturb | AlarmKit breaks through Focus. Android mutes alarms if the user's DND turns them off; the health check warns about it. | May differ |
| Missing file at iOS fire time | If the file is lost while the iOS app is not running, AlarmKit fires anyway and may play the system default sound or nothing (Spike 0). | Known iOS exception |
| Fire-time observability | Android logs fire-time events. iOS cannot. | Known iOS exception |

**P3. Missing-file handling. (Recommended, pending author approval.)**

*Prevent first:*
- Bundled iOS sounds are referenced from the app bundle under versioned names (for example `birds_v1.wav`) that are never renamed or removed. A CI check fails the build if a shipped name disappears.
- Imports are copied into app storage at import. iOS keeps a master copy in Application Support and a mirror in `Library/Sounds` (never `Caches` or `tmp`). Android keeps imports in device-protected storage.
- Every render gets a new unique name and is never overwritten. To replace a render: write the new file, reschedule the alarm, confirm, then delete the old file.
- Alarm audio can be read before first unlock: iOS file protection `none` or `.completeUntilFirstUserAuthentication` (Spike 0 picks), Android device-protected storage.

*Check:*
- The check runs inside the single reconciliation pass (D4): on launch, on foreground, after an import, delete or alarm change, on Android boot and system events, and on Android at fire time.
- Each sound resolves to one of: **available**; **absent** (the file does not exist); **invalid** (zero bytes, fails to decode, or hash mismatch); **unreadable** (a lock or permission error).
- Absent or invalid blocks the alarm. Unreadable never blocks: the app logs it and retries.
- On iOS, if the mirror is absent but the master copy exists, the app re-copies it and does not block.
- On iOS, the pass compares `AlarmManager.shared.alarms` with the store and cancels any alarm the store has blocked. If cancelling fails, it retries on the next pass.

*Alarm state:*
- Each alarm is `armed`, `userOff` or `blocked(reason, soundID, detectedAt)`. `blocked` is set only by reconciliation or an in-app delete.
- A blocked alarm's toggle opens the sound picker. Choosing a sound returns it to `armed` and schedules the next occurrence; missed occurrences are not caught up.
- If the file comes back (for example after a delayed restore), the app does not turn the alarm on by itself. It clears the reason and asks: "Sound available again. Turn alarm on?"

*Delete:*
- Deleting a sound in use shows: "This sound is used by 2 alarms. They will be turned off." On confirmation the app blocks those alarms, cancels them with the OS, waits for confirmation, and only then deletes the file. If cancelling fails, the file is kept.

*What the user sees:*
- A banner on the alarm list that stays until the user picks another sound or deletes the alarm, for example: "Morning alarm is off: its sound 'MyTrack' can't be found. Choose another sound."
- A silent local notification with the same text whenever an alarm is blocked while the app is not on screen.
- Android at fire time: if the sound is absent or invalid, the alarm screen (or the notification, if full-screen intent is revoked) shows the error and plays no sound. Vibration is decided in D8.

*Remaining iOS gap:* if the file and its master copy are lost while the iOS app is not running (backup restore, device migration, storage fault), AlarmKit fires anyway and the app cannot stop it. Spike 0 finds out whether AlarmKit then plays the system default sound or nothing. If it plays the default sound, R2-7 cannot be met in this case and P2 records it as a known iOS exception.

### Remaining open questions after round 2

1. **Does AlarmKit loop a 30-second file on 26.1+?** Reports say it repeats until dismissed. Minimum version is now 26.1 (R3-2); Spike 0 confirms the loop.
2. **What does AlarmKit do when the named file is missing, empty, corrupt or replaced under the same name at fire time?** A forum report says `AlertSound.named` plays the system default sound. That would break R2-7 in P3's remaining gap.
3. **Can AlarmKit read a sound file before first unlock, under each file protection class?**
4. **Does AlarmKit accept a file of exactly 30.0 s, and does it stop an alarm by itself after some time?**
5. **Do AlarmKit alarms survive an app update, a backup restore to a new device and "Offload Unused Apps"?**
6. **Can an AlarmKit alarm auto-stop at 3 minutes (R3-3), and can its vibration be turned off (R3-4)?** If not, each becomes a known iOS exception in P2.
7. **Alarm labels, repeat rules, maximum alarms, same-minute policy and DST rule** still need author decisions (D8). These are routine and can be settled in `/egm-draft`.

### Decisions register (round 1, updated; round-2 decisions above take precedence)

| ID | Decision | Status |
| :-- | :-- | :-- |
| D1 | Parity contract. Superseded by R2-6 and P2. | Replaced |
| D2 | Fade delivery. iOS: baked into a 30-second file (R2-1). Android: live player-gain ramp (R2-6, P1). | Fixed (author); shape provisional per P1 |
| D3 | Sound pipeline. One versioned Fade Spec and gain table, golden tests on all three paths, formats as in P1. | Provisional until Spike 0 |
| D4 | Scheduling. AlarmKit on iOS. `setAlarmClock()` plus a full-screen activity on Android, `directBootAware`, with alarm data and alarm sounds in device-protected storage. The app store is the source of truth, with one reconciliation pass that also checks sounds (P3). | Fixed |
| D5 | Codebase strategy. Reviewers lean toward two native apps (SwiftUI, Kotlin/Compose) built from one written spec plus shared golden audio and gain table, optionally with a shared DSP core or KMP model. | Open |
| D6 | Reliability. No failsafe in v1 (author decision). Mitigations inside the file and onboarding only: a hold at peak in the file, a minimum floor, a "test alarm in 1 minute" step, onboarding text explaining that the ringer or alarm volume sets the peak, and an Android health check (permissions, DND). | Fixed |
| D7 | Monetisation. Free. Any future ads are limited to management screens. Decide privacy and telemetry posture (privacy manifest, ATT) before ads are added. | Fixed |
| D8 | Alarm semantics. Decided: auto-stop 3 min (R3-3), no vibration (R3-4), confirm-and-block delete (R3-5). Still open: repeat rules, maximum number of alarms, same-minute policy, alarm labels, DST gap/overlap rule, one-time alarm behaviour after dismissal. | Partly fixed |
| D9 | Minimum Android version. Reviewers suggest API 33, so the exact-alarm permission has a single path (`USE_EXACT_ALARM`). `VolumeShaper` needs API 26. | Open |
| D10 | Success metrics. Placeholder: fire-time accuracy (scheduled vs. actual), the rate of "did not wake me" reports, and beta retention against testers' previous alarm. | Open (author: undefined) |
| D11 | Minimum iOS version: 26.1 (R3-2). | Fixed |

### Staging

1. **Stage 0: Spike 0 (go/no-go gate).** No product code before this.
   - **iOS** (oldest supported 26.x and current 26.x, two iPhone models, a 30 s test file with an audible marker at 0 s):
     - I1 Loop: ring 5 minutes without dismissing. Record loop, stop or silence; seam gap (pass under 100 ms); any auto-stop time.
     - I2 Conditions: repeat I1 locked, after force-quit, in silent mode, with a Focus on, with Bluetooth connected.
     - I3 Format and length: LPCM `.wav` and `.caf`, 29 s, 29.5 s, 30.0 s and 31 s, from the bundle and from `Library/Sounds`.
     - I4 Missing or broken file: with the app terminated, delete, rename, empty, corrupt, or replace the file under the same name before the alarm fires. Record default sound, silence or no alert.
     - I5 Before first unlock: reboot without unlocking, with file protection `.completeUntilFirstUserAuthentication` and `none`.
     - I6 Survival: app update, backup restore to a second device, "Offload Unused Apps".
     - I7 Ringer volume: minimum and maximum, "Change with Buttons" on and off.
     - Same-minute alarms, if cheap to test.
   - **Android** (Pixel and Samsung on Android 14 and 16, plus one Xiaomi or OnePlus):
     - A1 Ramp: `VolumeShaper` on `USAGE_ALARM` at alarm volume steps 1, 4 and max; envelope within ±1 dB of the table.
     - A2 Loop seam: `MediaPlayer` looping vs Media3, WAV vs Ogg; gap under 20 ms.
     - A3 Before first unlock: sound in device-protected vs default storage.
     - A4 Full-screen intent granted and revoked; foreground service type.
     - A5 Doze: idle 8 hours or more, including the Xiaomi or OnePlus device; fires within 1 s.
     - A6 DND with alarms turned off.
   - **Exit:** fix the Fade Spec v1 numbers, decide D11 (minimum iOS version), confirm the format and file length, settle the iOS missing-file exception in P2, and set the auto-stop.
2. **Stage 1: Spec freeze.** Author approval of P1, P2 and P3. Write the Fade Spec and gain table, the alarm record (`schemaVersion`, stable sound ID, `blockedReason`, spec version), the sound availability states, the blocked-alarm lifecycle, and the parity test matrix. Settle D5, D8, D9 and D10.
3. **Stage 2: Renderer and bundled sounds.** Build the renderer with golden tests. Produce the bundled stems with loudness normalisation and crossfaded loop points, and render the iOS files at build time. Record the licence for each recording. Add the CI check for shipped file names.
4. **Stage 3: Core alarm with bundled sounds only, on both platforms.**
   - scheduler adapters and the reconciliation pass, including sound checks
   - Android foreground service and `VolumeShaper` ramp, restart-safe
   - permission flows, including denied or revoked AlarmKit authorization, full-screen intent and `POST_NOTIFICATIONS`
   - a launch health check that warns when the app cannot ring (permissions, Android DND)
   - OEM battery-exemption guidance
   - an on-device event log with reason codes (scheduled, OS-acknowledged, fired with scheduled vs actual time on Android, sound check result, blocked, dismissed) and optional user export
   - internal use over real nights
5. **Stage 4: Import pipeline.** Copy-in, the import gate, the iOS fade render, the blocked-alarm lifecycle and notifications, the delete policy, and a storage cap. This stage can be cut from the first release without blocking Stage 3.
6. **Stage 5: Release.**
   - a TestFlight and Play closed beta over real nights, against the manual device matrix
   - App Store phased release and Play staged rollout
   - submit the Play exact-alarm and full-screen-intent declarations during Stage 3

### Known risks carried forward
- **AlarmKit plays the default sound for a missing file.** In P3's remaining iOS gap, a loud system sound may play instead of nothing, which R2-7 forbids. Depends on Spike 0.
- **AlarmKit may not allow a 3-minute auto-stop or turning off vibration** (R3-3, R3-4). Depends on Spike 0; would become known iOS exceptions.
- **Silent alarms after a reboot** if any alarm audio ends up in storage that cannot be read before first unlock. Prevented by P3's storage rules; must be tested in Spike 0.
- **Weak differentiation.** A 30-second fade on iOS is shorter than competitors' 1–60 minute fades. A fixed 30-second Android ramp is close to what the free stock Clock offers.
- **A sleeping user does not see an error** (consequence of R2-7). The Android fire-time error appears on a silent screen; iOS errors appear only in the app and in a notification.
- **Restore to a new iPhone** may leave the app showing alarms as on while none are scheduled, until the app is opened.
- **AlarmKit 26.x bugs** reported on forums but not confirmed by Apple: silent same-minute alarms, late alarms when many are scheduled.
- **Android user force-stop** cancels all alarms and cannot be recovered from.
- **OEM background killing** (Samsung, Xiaomi, OnePlus) can stop the foreground service.
- **Oversleeping** (the author says this is not a v1 concern; recorded for completeness).
