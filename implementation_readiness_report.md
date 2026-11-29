# Goldfish Review Report: Stage 9, Implementation Readiness Test

**Target:** `/Users/yogeshkolte/Code/mellowclock/docs/designs/mellowclock.md` (lines 509-978, the Detailed Implementation Plan and Verification Plan)
**Mode:** REVIEW
**Standard:** `implementation-readiness-standard.md`, used by the implementation-readiness and codebase-details reviewers. The style reviewer used its own default.
**Background given to reviewers:** `research_notes.md`, `concepts_brief.md`

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-implementation-readiness` (IR) | completed |
| `egm-codebase-details` (CD) | completed (no code exists yet, so it checked platform facts only; unverified claims are marked) |
| `egm-style` (ST) | completed |

**Verdict: not ready to implement.** After merging duplicates there are 4 Blockers, 33 Majors and 30 Nits.

The main themes:
- one-time alarm lifecycle and time-zone handling on iOS;
- import order and undefined DSP numbers, which break parity between the two apps;
- an undefined JSON encoding for the alarm store;
- Android ringing details (`VolumeShaper`, `PendingIntent`, notifications);
- a Verification Plan that claims CI gates no planned file sets up.

Severity rules: when reviewers rated the same issue differently, I set the final severity by its impact on alarm correctness, and I note the disagreement. Line numbers refer to the target file.

---

## Prioritized Findings (Blockers -> Major -> Nits)

### 🔴 Blockers

#### B1. The plan can't tell that a one-time alarm has already rung, so the Reconciler turns it back on
* **Reviewer Lens:** IR
* **Affected Scope:** Lines 739, 881 (and lines 202, 255, 258-264 for context)
* **Discrepancy Description:**
  * The `Alarm` model has no stored fire time.
  * Line 202 moves a past one-time alarm to tomorrow, so it never looks "past".
  * Step 5 (schedule any armed alarm AlarmKit doesn't have) runs before step 6 (mark past one-time alarms `userOff`). A fired one-time alarm is therefore scheduled again.
  * Android re-sets every armed alarm, including one-time alarms whose time passed while the phone was off.
* **Suggested fix:** Add `scheduledFor` to `Alarm` and the schema, and set it on every schedule. Have the Reconciler mark armed one-time alarms with `scheduledFor <= now` as `userOff` before it schedules anything.

#### B2. The iOS one-time schedule drifts after a time-zone change
* **Reviewer Lens:** CD
* **Affected Scope:** Lines 728, 731
* **Discrepancy Description:** A one-time alarm uses a "fixed schedule". AlarmKit's `.fixed(Date)` is an absolute moment, not a wall-clock time, so after a time-zone change the alarm rings at the old moment. This breaks G8 and contradicts line 207 ("AlarmKit schedules are wall-clock based"). CD rated this Major. I raised it to Blocker because the alarm rings at the wrong time.
* **Suggested fix:** Use `.relative(Alarm.Schedule.Relative(time: .init(hour:minute:), repeats: .never))` for one-time alarms.

#### B3. The import steps are in the wrong order and the key DSP numbers are undefined
* **Reviewer Lens:** IR, ST
* **Affected Scope:** Lines 713-719, 855, 641, 863
* **Discrepancy Description:**
  * Step 3 checks the 3 s limit before step 4 trims, but line 333 says the limit applies after trimming.
  * The 50 MB check runs after decoding when it should run before copying.
  * These checks have no step: silent, unreadable, DRM, and verify-failure.
  * The iOS steps leave out downmix and resampling to 24 kHz.
  * Nothing defines the silence threshold (dBFS), the loudness window, what `normalise(toLUFS:truePeak:)` does when -16 LUFS would exceed -1 dBTP, or the import crossfade length.
  * Line 337 requires both apps to take audio from the same first sample, so these gaps break parity.
* **Suggested fix:** Write one numbered import order shared by both apps: size and cap, copy, decode, trim, length and silence checks, then normalise. Put every threshold in `fade_spec_v1.json`.

#### B4. The JSON encoding of the alarm store is undefined and doesn't match the data model
* **Reviewer Lens:** IR, ST
* **Affected Scope:** Lines 683, 829, 595-597 (model at lines 180-181)
* **Discrepancy Description:**
  * The schema stores `state` and `blockedReason` as two separate fields.
  * iOS uses an enum with an attached value (`blocked(reason)`) and Android uses a sealed class. Their default `Codable` and kotlinx encodings differ from each other and from the schema.
  * The encodings of `Instant`, UUID letter case and `Weekday` are also undefined. Swift counts Sunday as 1; Java's `DayOfWeek` counts Monday as 1.
* **Suggested fix:** Define the exact JSON for each field in `alarm_store.schema.json`, for example a `state` string, a nullable `blockedReason`, `repeatDays` as `["mon",...]`, and ISO-8601 UTC times. Require hand-written encoders on both platforms.

---

### 🟡 Major

**Scheduling and ringing correctness**

#### M1. A missing Android sound file is reported as `unreadable` instead of `absent`
* **Reviewer Lens:** CD, ST
* **Affected Scope:** Line 847
* **Discrepancy Description:** `FileNotFoundException` is a subclass of `IOException`, so a missing file is never blocked. This breaks G6 and CUJ 5.
* **Suggested fix:** Check `exists()` and `length() > 0` first, and map only the remaining I/O and security errors to `unreadable`.

#### M2. A stale `PendingIntent` extra can remove the fade from repeating Android alarms
* **Reviewer Lens:** CD, IR (N4)
* **Affected Scope:** Lines 868, 890
* **Discrepancy Description:**
  * The request code is reused and no flags are given. Without `FLAG_UPDATE_CURRENT`, the extra carrying the previous occurrence's scheduled time survives.
  * `AlarmService` then computes a huge elapsed time and starts at full volume.
  * "Stable hash" names no function, and hash collisions could merge two alarms.
* **Suggested fix:** Require `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`, put the alarm ID in the Intent data URI (`mellowclock://alarm/<uuid>`), and name the hash function.

#### M3. The `VolumeShaper` late start is not implementable as written
* **Reviewer Lens:** IR, CD
* **Affected Scope:** Line 890 (and line 308)
* **Discrepancy Description:**
  * `VolumeShaper` has no public way to start partway along the curve; `setXOffset` is `@hide`.
  * Its volumes are linear 0..1, not dB, and its default interpolator is cubic.
  * No `onStartCommand` return mode is named for keeping the alarm ID and time after a service restart.
* **Suggested fix:** Build a sliced curve: convert the remaining points from dB to amplitude, rescale times to 0..1, set the duration to `24 - elapsed`, and use `INTERPOLATOR_TYPE_LINEAR`. If elapsed is 24 s or more, play at volume 1.0. Return `START_REDELIVER_INTENT`.

#### M4. Deleted Android alarms can keep firing
* **Reviewer Lens:** CD, ST
* **Affected Scope:** Lines 759, 881
* **Discrepancy Description:** Android cannot list OS alarms, and the Reconciler only cancels request codes of alarms still in the store. An alarm removed from the store leaves an orphaned OS alarm, and nothing says what `AlarmService` does with an unknown ID.
* **Suggested fix:** Cancel the `PendingIntent` before removing the alarm from the store, and have `AlarmReceiver` log and ignore unknown IDs.

#### M5. Android behaviour when an alarm fires during another ring is undefined
* **Reviewer Lens:** IR
* **Affected Scope:** Lines 883-893
* **Discrepancy Description:** A 7:02 alarm can fire during a 7:00 alarm's 3-minute ring, and the plan gives no rule.
* **Suggested fix:** State the rule (for example, "the new alarm replaces the current one: finish the first, then start the second") and add a test.

#### M6. The ringing notification may be suppressed by Do Not Disturb
* **Reviewer Lens:** CD
* **Affected Scope:** Lines 886, 902, 905
* **Discrepancy Description:** No `CATEGORY_ALARM` is set, so under "alarms allowed" DND the notification and the full-screen screen may be hidden.
* **Suggested fix:** Set `setCategory(CATEGORY_ALARM)`, `setFullScreenIntent(pi, true)` and `setOngoing(true)`.

#### M7. No behaviour is defined for when `POST_NOTIFICATIONS` is denied on Android
* **Reviewer Lens:** CD
* **Affected Scope:** Lines 886, 905
* **Discrepancy Description:** With notifications denied, the sound plays with no screen and no Dismiss button. Only the 3-minute auto-stop ends it.
* **Suggested fix:** Specify the fallback (for example, refuse to arm alarms and explain why) and add a `PARITY.md` row.

#### M8. The auto-stop timing differs between sections
* **Reviewer Lens:** ST, IR (N3)
* **Affected Scope:** Lines 728, 888-892 (G3, line 309)
* **Discrepancy Description:**
  * Line 892 counts 3 minutes from the scheduled time; G3 says 3 minutes without dismissal.
  * The iOS item gives no starting point.
  * The Android error path doesn't mention auto-stop at all.
* **Suggested fix:** Pick one starting point, use it in G3 and on lines 728 and 892, and apply it to the error screen too.

#### M9. `StopAlarmIntent` and the AlarmKit configuration types are underspecified
* **Reviewer Lens:** CD, ST
* **Affected Scope:** Lines 728, 733-735
* **Discrepancy Description:**
  * AlarmKit's `stopIntent` must be a `LiveActivityIntent`; a plain App Intent won't compile there.
  * `AlarmAttributes`, the metadata type, the `Alert` title and `tintColor` are undefined.
  * "It does nothing else" could be read as "it must not stop the alarm".
* **Suggested fix:** Declare `StopAlarmIntent: LiveActivityIntent` with an `alarmID` parameter, define `MellowAlarmMetadata` and the presentation values, and reword line 735 to "besides stopping, it only marks one-time alarms `userOff`".

#### M10. The background blocked-alarm notification can never fire
* **Reviewer Lens:** CD
* **Affected Scope:** Line 743 (lines 257, 671)
* **Discrepancy Description:** The Reconciler only runs on launch, on foreground and after changes, and the plan says "No background modes". No path runs it in the background.
* **Suggested fix:** Name a background trigger (for example `BGAppRefreshTask` with its Info.plist entry) or drop the behaviour.

#### M11. No error handling in the iOS `AlarmScheduler`
* **Reviewer Lens:** IR
* **Affected Scope:** Lines 727-730
* **Discrepancy Description:** The plan doesn't say what happens when authorization is denied or `schedule()` throws.
* **Suggested fix:** Define the alarm state, the user message and the Reconciler's retry rule for both cases.

#### M12. AlarmKit authorization is requested at two different times
* **Reviewer Lens:** CD
* **Affected Scope:** Line 775 (against line 250)
* **Discrepancy Description:** Line 775 requests it during onboarding; line 250 says "on first alarm save".
* **Suggested fix:** Pick one trigger and use it in both places.

#### M13. Nothing owns the G7 sound-delete flow
* **Reviewer Lens:** IR
* **Affected Scope:** Lines 707, 766, 849
* **Discrepancy Description:** No component runs the sequence confirm, block, save, cancel, delete, and there is no rule for a cancel that fails.
* **Suggested fix:** Add `AppModel.deleteSound(_:)` and its Android equivalent with the exact order and a failed-cancel rule.

**Data, files and specs**

#### M14. Master, mirror, copy and "playable file" are used loosely, and the master is stored faded
* **Reviewer Lens:** ST
* **Affected Scope:** Lines 706, 716, 718 (lines 191-192, 487, 583)
* **Discrepancy Description:**
  * Four terms are used for two files.
  * The master is written after the fade, which makes the re-render path on line 487 impossible.
  * Line 716 hard-codes 29.5 s, although the Fade Spec is supposed to be the only home of these numbers.
* **Suggested fix:** Define "master" (un-faded) and "mirror" (`Library/Sounds/mellow_...`) once, use only those terms, and replace 29.5 s with `iosFileSeconds`.

#### M15. Import rejection codes are not listed
* **Reviewer Lens:** IR, ST (37)
* **Affected Scope:** Lines 722, 859, 613 (file 13 at lines 617-621)
* **Discrepancy Description:** The text says codes "match PARITY.md", but no codes are defined there. The import test cases also miss the over-50 MB, corrupt and DRM cases.
* **Suggested fix:** List the enum cases (`unreadable`, `drm`, `silent`, `tooShort`, `tooLarge`, `capReached`, `verifyFailed`) with their messages, and add one test case per code.

#### M16. The Android import output format, memory use and cap counting are undefined
* **Reviewer Lens:** IR, ST (40)
* **Affected Scope:** Lines 641, 855-856, 863
* **Discrepancy Description:**
  * No output sample rate or channel count is given, and the stated mono input contradicts `downmixToMono`.
  * Nothing says how to decode a 50 MB file without running out of memory.
  * It is unclear what counts toward the 200 MB cap.
* **Suggested fix:** Fix the output format, choose streaming or early-truncation decoding, and define how the cap is counted.

#### M17. The catalogue `sha256` field and field types are ambiguous
* **Reviewer Lens:** IR, ST
* **Affected Scope:** Lines 588-591, 649
* **Discrepancy Description:** One `sha256` name covers the stem, the iOS file and the Android file. Field types and required fields are undefined.
* **Suggested fix:** Give the exact entry shape (`stemSha256`, `iosSha256`, ...) and say which fields the renderer writes.

#### M18. Generated and committed sound files conflict, and the lock format is undefined
* **Reviewer Lens:** IR, CD, ST
* **Affected Scope:** Lines 535, 546, 589, 813-814
* **Discrepancy Description:**
  * `.gitignore` ignores "renderer output folders", but the renderer's output is committed.
  * Android `res/raw` is filled by a Gradle task, so it is empty when the CI `spec` job runs `check_shipped_sounds.sh`.
  * The lock uses file names with `.wav`; `androidRaw` names have no extension.
* **Suggested fix:** State which folders are committed (or write generated files to `build/generated/` and check against `spec/stems`), and define the lock line format (for example `ios:mellow_birds_v1.wav`).

#### M19. Android has no source files for the Fade Spec loader or `FadeShaper`
* **Reviewer Lens:** CD, ST
* **Affected Scope:** Lines 862, 890, 932
* **Discrepancy Description:** `FadeShaperTest` tests a class no file creates, and nothing parses `assets/fade_spec_v1.json`.
* **Suggested fix:** Add `ringing/FadeShaper.kt` and `FadeSpec.kt` (Create) with their functions.

#### M20. The event log record format is undefined
* **Reviewer Lens:** IR
* **Affected Scope:** Lines 747, 910 (used by line 972)
* **Discrepancy Description:** The fields of each `events.jsonl` line are not defined, so the two apps can't produce comparable logs.
* **Suggested fix:** Define `{ts, type, alarmId?, soundId?, detail}` with a fixed list of `type` values shared by both apps.

#### M21. Store failure handling is vague
* **Reviewer Lens:** ST
* **Affected Scope:** Lines 696-699 (item 48)
* **Discrepancy Description:**
  * "Retry" has no actor or trigger.
  * A corrupt store file is not covered.
  * The file protection class for `alarms.json` is unnamed.
  * The Android store doesn't say it follows the same rules.
* **Suggested fix:** Say that the Reconciler retries on its next pass, define corrupt-file handling, name the protection class, and add "same rules" to item 48.

**Build, dependencies and platform policy**

#### M22. No JSON Schema validator is chosen
* **Reviewer Lens:** IR, CD, ST
* **Affected Scope:** Lines 540, 597, 794, 807, 929, 962
* **Discrepancy Description:** CI and the unit tests on both platforms validate against JSON Schema, but the plan rules out other dependencies and names no validator. IR rated this Blocker and ST rated it Nit. I set it to Major because it is a contained tooling choice.
* **Suggested fix:** Name the tools (for example `check-jsonschema` in CI and a test-only validator on each platform), or replace schema checks with golden-fixture tests.

#### M23. The Android dependency list is incomplete
* **Reviewer Lens:** CD
* **Affected Scope:** Lines 805-807
* **Discrepancy Description:** The list leaves out libraries the plan itself uses: `kotlinx-coroutines`, `activity-compose`, `androidx.core` and lifecycle/viewmodel-compose.
* **Suggested fix:** List every artifact and version in `libs.versions.toml`.

#### M24. `targetSdk` is not a fixed number
* **Reviewer Lens:** CD, ST
* **Affected Scope:** Line 812
* **Discrepancy Description:** "The current Play requirement" leaves the choice open, and behaviour differs between API 35 and 36.
* **Suggested fix:** State the API level (probably 36; unverified, check Play's target API policy).

#### M25. Foreground-service type and Play Console declaration are missing
* **Reviewer Lens:** CD, ST (49)
* **Affected Scope:** Lines 819, 823, 886
* **Discrepancy Description:**
  * Apps targeting API 34+ must declare each foreground-service type in the Play Console.
  * `foregroundServiceType` has no value, and `startForeground` needs a type argument.
  * Using `mediaPlayback` for alarms may not be accepted under Play policy (unverified).
* **Suggested fix:** Give the type for each Spike 0 outcome (`FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED` is expected), pass it to `startForeground`, and add the Play Console declaration to the rollout checklist.

**Plan structure and verification**

#### M26. The stage gates are unclear and files are not mapped to stages
* **Reviewer Lens:** ST (rated Blocker), IR
* **Affected Scope:** Lines 511, 517-523, 525-950
* **Discrepancy Description:**
  * The prerequisites are labelled "before Stage 2", but Stage 1 needs the recordings.
  * Nobody owns the go/no-go decision, and "below" is ambiguous.
  * "Can be cut without blocking Stage 2" is illogical, since Stage 3 comes after Stage 2.
  * None of the 64 files is tied to a stage, and no stage has exit criteria.
* **Suggested fix:**
  * Relabel the prerequisites "before Stage 1" and name the author as the decider.
  * Add a "Stage: N" field and a "done when" test list to each stage.
  * Reword the Stage 3 cut as "deferring G5".

#### M27. Spike 0 doesn't cover Q5 and Q6, and the question range is inconsistent
* **Reviewer Lens:** IR, ST (26-28, 31)
* **Affected Scope:** Lines 519, 552-561, 577 (lines 352-361)
* **Discrepancy Description:**
  * There are no test steps for Q6 (app update, backup restore, Offload).
  * The decision table has no rows for Q5 or Q6.
  * Line 519 says Q1-Q8 while line 352 says Q1-Q7.
  * The Q7 test covers only the spring-forward DST gap, not the repeated autumn hour.
* **Suggested fix:** Add the Q6 and DST-overlap procedures and the Q5/Q6 decision rows, and align the range to Q1-Q8.

#### M28. CI doesn't match the Verification Plan
* **Reviewer Lens:** IR, CD, ST
* **Affected Scope:** Lines 541-542, 937, 959-963 (file 44)
* **Discrepancy Description:**
  * No coverage tool or 90% gate exists.
  * `xcodebuild analyze` is claimed to run in CI but is not in `ci.yml`.
  * There is no lint severity block or `lint.xml`.
  * There is no `connectedAndroidTest` step.
  * `swift test` (line 959) and `xcodebuild test` (line 541) disagree about how FadeKit is tested.
* **Suggested fix:** Make file 3 list every command the Verification Plan says runs in CI, including coverage (`xccov`, Kover/JaCoCo) with a threshold. Add a `lint {}` block to file 44.

#### M29. Several journeys and goals have no defined test
* **Reviewer Lens:** IR
* **Affected Scope:** Lines 786-797, 925-944, 965-971
* **Discrepancy Description:**
  * No tests for G7 deletion order, `SystemEventReceiver` (reboot, time change, time-zone change), `AlarmService` `unreadable` and late-start paths, `StopAlarmIntent`, or "never calls `setStreamVolume`".
  * G1 and G2 have no measurement procedure.
* **Suggested fix:** Add these unit and instrumented tests, and write a measurement procedure (setup and tolerance) for the G1 and G2 PARITY rows.

#### M30. Where the expected test values come from is undefined
* **Reviewer Lens:** IR, ST
* **Affected Scope:** Lines 612-615, 654-655
* **Discrepancy Description:** If `mellow-render` produces the gain table and envelopes, the tests check the renderer against its own output. The format of `import_cases` expected outcomes is undefined.
* **Suggested fix:** Generate the expected values with an independent script (give its path) from the formula, and define an `expected.json` format.

#### M31. No CI check that committed sounds match the renderer
* **Reviewer Lens:** IR, ST (42)
* **Affected Scope:** Lines 540-542, 649
* **Discrepancy Description:** "Renders are deterministic" is stated but never checked.
* **Suggested fix:** Add a CI step that re-renders into a temporary folder and compares the files and hashes byte for byte.

#### M32. The loop-seam check can't be measured
* **Reviewer Lens:** IR, ST (43)
* **Affected Scope:** Line 657
* **Discrepancy Description:** "No step larger than -40 dB relative to peak" doesn't define the metric or which files it applies to.
* **Suggested fix:** Define it as: the largest sample-to-sample difference across the seam is at most peak × 10^(-40/20), checked on every iOS file and Android stem.

#### M33. Android 13 is supported but not tested, and the test criteria are vague
* **Reviewer Lens:** IR, CD, ST
* **Affected Scope:** Lines 967-972 (line 812)
* **Discrepancy Description:**
  * `minSdk` is 33 (Android 13), but the device matrix starts at Android 14.
  * "Current" is not a version, and the Xiaomi/OnePlus row has no OS version.
  * The beta criteria (10 testers in total or per platform, who traces misses, whether a miss blocks release) are vague.
* **Suggested fix:**
  * Add an Android 13 device and name the OS versions.
  * Rewrite the beta criteria as "10 testers per platform for 14 nights; the author traces every miss; an unexplained miss blocks release".

---

### 🟢 Nits

| # | Lines | Reviewer(s) | Issue | Suggested fix |
| --- | --- | --- | --- | --- |
| N1 | 948 | IR, CD, ST | `docs/designs/mellowclock.md` is marked Create but already exists; "the final version" is vague. | Mark it Modify and say "update with Spike 0 results". |
| N2 | 840 | IR, CD, ST | The credential-protected storage migration has nothing to move in v1, and `moveSharedPreferencesFrom` only moves preferences. | Delete the sentence, or name the files and use `File.renameTo`. |
| N3 | 889 | ST | "Retries for 5 s, then shows the error" reads as if the error always appears. | Write "retries for up to 5 s; if the sound is still unreadable, shows the error". |
| N4 | 820 | ST | The boot and time intent filters read as if they also apply to `AlarmReceiver`. | Split the sentence: `AlarmReceiver` has no system filters. |
| N5 | 755 | IR | How a blocked alarm's sound "reappears" is unclear, and re-arming skips the same-minute check. | Offer this only for `absent` and `invalid`, and run `conflicts()` on re-arm. |
| N6 | 775 | IR | "Test alarm in 1 minute": is it stored, and does it count toward the 50-alarm limit or the same-minute rule? | State that it is a temporary AlarmKit alarm that is never stored. |
| N7 | 960 | IR, ST | The simulator destination has no OS version and no `-project`, and the scheme must be shared. | Add `OS=26.1` and `-project ios/MellowClock.xcodeproj`, and share the scheme. |
| N8 | 671 | CD | `CFBundleDocumentTypes` registers the app as an opener for audio files, which the Files picker doesn't need. | Remove it and use `.fileImporter`. |
| N9 | 712-713, 765 | CD | No security-scoped resource access on the picked URL. | Call `startAccessingSecurityScopedResource()` and `stopAccessingSecurityScopedResource()` in step 1. |
| N10 | 681-683, 724-731 | CD | The app's `Alarm` type clashes with `AlarmKit.Alarm`. | Rename it `MellowAlarm` or require qualified names. |
| N11 | 914 | CD | `getCurrentInterruptionFilter` can miss active DND rules. | Use `getConsolidatedNotificationPolicy()` and check `PRIORITY_CATEGORY_ALARMS`. |
| N12 | 915, 919 | CD | The "relevant system settings" screens are not named. | Name `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`, `ACTION_APP_NOTIFICATION_SETTINGS` and `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`. |
| N13 | 566, 573 | CD, ST | The docs already allow `systemExempted` with `USE_EXACT_ALARM`; "Android device rows" is undefined, and Play policy is not a runtime question. | Record the expected result, name the rows, and confirm Play policy separately. |
| N14 | 931 | CD | `AlarmManager` is final, so it can't be faked. | Fake an `AlarmScheduler` interface or use Robolectric's `ShadowAlarmManager`. |
| N15 | 801-819 | CD | The Gradle wrapper, `gradle.properties`, module `namespace` and app icons are missing from the file list. | Add them as Create entries. |
| N16 | 778 | CD (unverified) | AlarmKit may not find sounds placed in a bundle subfolder. | Copy resources flat to the bundle root and test this in Spike 0. |
| N17 | 728 | CD (unverified) | The `stopButton` parameter of `AlarmPresentation.Alert` may be deprecated in the 26.1 SDK. | Confirm the current initializer in Spike 0. |
| N18 | 548, 577 | ST | `spike/` is called throwaway but holds `RESULTS.md`. | Keep `spike/` in the repository, or move `RESULTS.md` to `docs/`. |
| N19 | 583 | ST | Fade Spec fields are described in prose. | List the JSON keys (`iosFileSeconds`, `iosStartFadeMs`, ...). |
| N20 | 589 (485) | ST | The example file name differs (`mellow_birds_v1.wav` here, `birds_v1.wav` on line 485). | Use `mellow_birds_v1.wav` in both places. |
| N21 | 606, 625, 971 | ST | Passive voice hides who acts, and "appended, never edited" is self-contradictory. | Name the author or release owner, and say "append-only". |
| N22 | 611 | ST | The gain table has points "at each second" (25), but the spec has 49 points at 0.5 s. | State the point count and spacing. |
| N23 | 637, 688 | ST | Swift signatures mix styles. | Use selector form: `gainDb(at:)`, `nextOccurrence(of:after:in:)`. |
| N24 | 645, 759, 790 | ST | Grammar drift: an imperative item, the fragment "Delete alarm.", and "the 50 limit". | Use "Decodes...", "Includes a Delete alarm button", "the 50-alarm limit". |
| N25 | 776, 919 | ST | iOS links to a licences screen that no file creates. | Add `LicencesView.swift` to item 39. |
| N26 | 833, 888 | ST | "Earlier offset" vs "earlier instant"; states not in code format. | Use "earlier instant" and write `absent` and `invalid` as code. |
| N27 | 846, 856 (292) | ST | The Android imported-file path is given two ways. | Use `files/sounds/mellow_<uuid>_v1.wav` everywhere. |
| N28 | 813-814, 546 | ST | The second Gradle task has no name, and the `res/raw/` paths differ. | Name the task and use the full path in both places. |
| N29 | 863 | ST | "Same behaviour as `FadeKit`" is only checked for accept/reject outcomes. | Narrow the wording, or add sample-level golden outputs (especially the trim start). |
| N30 | 905, 933, 944, 961 | ST | Small ambiguities: what "used when denied" refers to; whether the import tests are one class or two; "bundled sound" should be "imported"; the `./gradlew` working directory. | Split the sentence, name both test classes, say "imported sound", and give the working directory. |
