# Goldfish Review Report: Stage 5 (Initial Zoom Out)

**Target:** `/Users/yogeshkolte/Code/mellowclock/docs/designs/mellowclock.md` (lines 1–978; the zoom-out reviewer counted 979 lines)

**Mode:** REVIEW

**Background read by both reviewers:** `/Users/yogeshkolte/Code/mellowclock/research_notes.md`, `/Users/yogeshkolte/Code/mellowclock/concepts_brief.md`

## Reviewer Status

| Reviewer | Status | Notes |
| --- | --- | --- |
| `egm-zoom-out` | completed | Applied `zoom-out-standard.md`. Verdict: passes with changes. |
| `egm-inventive-catalyst` | completed | Its persona doesn't use a document standard. It doesn't use Blocker, and its findings are advice. |

## Severity Breakdown

| Severity | Count |
| --- | --- |
| 🔴 Blocker | 0 |
| 🟡 Major | 10 |
| 🟢 Nit | 10 |

Two pairs of overlapping findings were merged (Android stem length, and the `StopAlarmIntent` / Reconciler ordering). Where the two reviewers pull in opposite directions, the conflict is stated in the finding. The author decides.

## Where the reviewers disagree

- **Background work on iOS.** Zoom-out says the iOS `BlockedAlarmNotifier` can never fire and should be removed (finding 1). Inventive catalyst suggests adding a `BGAppRefreshTask`, which would give the Reconciler a background run and the notifier a reason to exist (finding 6). Decide first whether iOS gets any background work. That answer settles both findings.
- **Duplicated audio processing.** Zoom-out wants less Swift/Kotlin DSP duplication (finding 5). Inventive catalyst accepts the duplication as the author's decision and asks for stronger parity tests instead (finding 17). These can be combined: simplify what is duplicated, then pin the remainder with output-level tests.
- **iOS file length and storage.** Inventive catalyst suggests testing a 180 s iOS file (finding 2). That would make files larger. Zoom-out pushes to make storage smaller (findings 3 and 4). If the 180 s variant is adopted, removing the master copy (finding 3) matters more.

---

## Prioritized Findings (Blockers -> Major -> Nits)

No Blockers.

### 1. 🟡 The iOS blocked-alarm notification can never fire - Severity: Major
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 236–237, 257, 265, 671, 741–743
* **Discrepancy Description**: On iOS, the Reconciler runs only on launch, on return to the foreground, and after an alarm or sound change (line 257). The app also declares no background modes (line 671). So the Reconciler never runs while the app is in the background, and that is the only time `BlockedAlarmNotifier` would post (line 265). The design still pays for the component, a notification permission request, and tests.
* **Rationale & Recommendation**: Remove `BlockedAlarmNotifier` and its permission request on iOS. Keep the in-app banner. Android keeps its notification, because `SystemEventReceiver` does reconcile in the background there. If finding 6 (background refresh) is adopted, keep the notifier instead.

### 2. 🟡 Spike 0 never tests an iOS file that lasts the whole alarm - Severity: Major
* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** Lines 13, 35, 160, 354–361, 371–375, 553
* **Discrepancy Description**: The design treats the iOS fade restarting from quiet every ~30 s as a fixed limit (line 35). Spike 0 tests only 29, 29.5, 30 and 31 s files (line 553). The research notes cite a report that files up to 10 minutes play fully. Nobody tests one file that covers the 3-minute ring window: a 24 s fade followed by a hold at peak. That is not a longer fade, so it does not break the non-goal.
* **Rationale & Recommendation**: Add a 180 s variant (24 s ramp, then hold at peak) to the Spike 0 iOS matrix, with its own row in the go/no-go table. Keep 29.5 s as the default. If the 180 s file plays fully, the loop dips go away. If it plays once and stops, it also gives a 3-minute auto-stop that Q3 may not. The costs:
  * Each sound grows to about 6–9 MB, and the bundle grows by about 25–35 MB.
  * Imports fill the 200 MB cap faster.
  * The loop seam in short imports becomes audible at peak.
  * The approach relies on AlarmKit behaviour that nobody has verified.

### 3. 🟡 The iOS master copy and mirror guard against a loss that doesn't happen - Severity: Major
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 192, 245–246, 259, 706, 718–719
* **Discrepancy Description**: Each iOS import is stored twice: a master copy in Application Support and a mirror in `Library/Sounds`. Reconciler step 2 (line 259) copies the master again if the mirror goes missing. The concepts brief notes that iOS does not purge `Library/Sounds`, and backup or migration treats both folders the same way. The design names no cause that would lose the mirror but keep the master. The cost is double storage, a `masterFileName` field, a `restoreMirror` function, two-file checks, and a Reconciler step.
* **Rationale & Recommendation**: Store a single file in `Library/Sounds`. Remove `masterFileName`, `restoreMirror`, and the repair branch of step 2. Add them back only if Spike 0 (Q6) shows the mirror being lost.

### 4. 🟡 Android imports can be 10 minutes long, but no alarm plays longer than 3 - Severity: Major
* **Reviewer Lens:** `egm-zoom-out` (Major), `egm-inventive-catalyst` (Nit). Merged.
* **Affected Scope:** Lines 37, 335–336, 481, 855–856 (also 513 and 604 for bundled stems)
* **Discrepancy Description**: Android stores imports as WAV, up to 10 minutes long (lines 336, 855). A 10-minute stereo 48 kHz WAV is about 115 MB, so the 200 MB cap holds fewer than two imports. Auto-stop ends every alarm at 3 minutes, so audio after that point is never heard. Playing the full file also makes the two platforms sound different after the first 24 s (contradiction C5 in the brief).
* **Rationale & Recommendation**: The reviewers propose two options:
  * **Zoom-out:** cap Android stems at the same ~30 s looped excerpt as iOS. Storage drops about 20-fold, the two pipelines become identical up to the fade, and the "Imported track length" parity gap disappears.
  * **Inventive catalyst:** cap stems at the auto-stop length plus a small margin, derived from one value in the Fade Spec. Imports that long never loop, so no seam is heard, and storage still drops by about 70%.

  Either option is better than 10 minutes. With the second, the original file is not kept, so a longer future auto-stop would mean users re-import.

### 5. 🟡 The audio processing is written twice, in Swift and in Kotlin - Severity: Major
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 522, 606, 641, 851–863
* **Discrepancy Description**: `AudioProcessing.kt` re-implements all of `FadeKit`: trim, BS.1770 LUFS measurement, true-peak normalisation, crossfade looping, extend-by-looping, downmix and WAV encoding. Two copies of non-trivial audio code will drift apart, and golden tests only catch the drift after it happens. This is the largest source of v1 complexity, and it exists only for imports, which line 522 already says can be cut.
* **Rationale & Recommendation**: Reduce how much code is duplicated:
  * Apply finding 4.
  * Use a simpler loudness measure for imports, such as gated RMS. Keep full LUFS for the bundled stems, which are prepared by hand.
  * Have Android output the same mono 24 kHz format as iOS.

  State plainly that Stage 3 (imports) is the first thing to cut if the schedule slips. See finding 17 for the inventive catalyst's test-based alternative.

### 6. 🟡 A missing sound file is only found when the alarm fires or the app is opened - Severity: Major
* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** Lines 18, 108, 265, 306, 357
* **Discrepancy Description**: If the user doesn't open the app, a lost sound file is found only when the alarm fires. On Android, the error then shows on a silent screen while the user is asleep. On iOS, the design accepts Q2's possible fallback to the system default sound. The Reconciler never runs on a schedule ahead of the alarm.
* **Rationale & Recommendation**: Add a check that runs before each alarm:
  * **Android:** use an inexact `setAndAllowWhileIdle` alarm a few hours before each armed alarm (or once each evening) to run the Reconciler.
  * **iOS:** register a `BGAppRefreshTask` that runs the Reconciler. It can block or cancel the alarm before it fires, which shrinks the Q2 exception.

  Neither check plays sound, so G6 still holds. The costs:
  * iOS background refresh is not guaranteed. Low Power Mode or a user setting can turn it off.
  * Android adds extra wake-ups.
  * The notifications could arrive at night.
  * A file that is only `unreadable` must never block an alarm.

  This conflicts with finding 1.

### 7. 🟡 The Reconciler step order turns dismissed one-time alarms back on - Severity: Major
* **Reviewer Lens:** `egm-zoom-out` (Major), with a related point from `egm-inventive-catalyst` (Nit). Merged.
* **Affected Scope:** Lines 169, 202, 210, 255, 257–264, 735, 739, 892
* **Discrepancy Description**:
  * Step 5 ("schedule any armed alarm that AlarmKit does not have", line 262) runs before step 6 ("mark past one-time alarms `userOff`", line 263).
  * After a one-time alarm fires, AlarmKit removes it, but the store still says `armed`.
  * On the next launch, step 5 schedules it again for tomorrow (line 202). Step 6 then turns it off, and only a later pass cancels the extra AlarmKit alarm.
  * The data model stores no fire time, so the app can't reliably tell "has passed" from "was edited for tomorrow".

  The inventive catalyst adds that `StopAlarmIntent` (line 255) can rewrite `alarms.json` while a Reconciler pass is running. The Reconciler only serialises passes within one process, so an update can be lost.
* **Rationale & Recommendation**:
  * Store a `nextFireAt` (or `lastScheduledFor`) time on each alarm.
  * Run "mark past one-time alarms off" before "schedule missing alarms".
  * Make the Reconciler the only writer of the store. Zoom-out suggests removing `StopAlarmIntent` and using AlarmKit's default Stop button. The inventive catalyst suggests keeping the intent, but having it append a "dismissed" record to a small journal file that the Reconciler folds into the store.

  Apply the same ordering on Android.

### 8. 🟡 On Android, a file that can't be read yet gives 5 s of retries, then a silent alarm - Severity: Major
* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** Lines 40, 306, 308, 889
* **Discrepancy Description**: G6 says a file that can't be read yet is not "missing". Even so, the fire-time path gives up after 5 s and shows an error with no sound for the rest of the alarm. The file is fine, but the user is not woken.
* **Rationale & Recommendation**: Keep retrying for the whole 3-minute window, with increasing delays. When the file becomes readable, start the `VolumeShaper` at the point on the curve that matches the elapsed time, using the late-start logic already at line 308. Show the error only if the window ends without success. The costs:
  * A late start comes in louder, and after 24 s it starts at full volume.
  * The service holds its wake lock longer.
  * There are more states to test.

### 9. 🟡 Nothing restarts the Android alarm service after the system kills it - Severity: Major
* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** Lines 308, 317, 890–892
* **Discrepancy Description**: Line 308 says the ramp resumes "if the service restarts". Nothing in the design restarts `AlarmService` after a phone maker's battery manager kills it. Only the passive HealthCheck warning addresses that risk, so the resume logic never runs.
* **Rationale & Recommendation**: Add a watchdog:
  * While the alarm rings, keep a `setExactAndAllowWhileIdle` alarm for the same alarm ID about 30–60 s ahead, and push it forward on each heartbeat.
  * Dismiss or auto-stop cancels the watchdog.
  * If the service is killed, the watchdog restarts it, and the ramp resumes on the curve until the same 3-minute deadline.

  This is not the backup alarm the design rules out: it plays the same sound and is never louder. To stop the alarm ringing again after a dismiss, save the dismissed state before cancelling, and check it whenever the watchdog fires.

### 10. 🟡 Android moves data out of a storage location that v1 never uses - Severity: Major (small)
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Line 840
* **Discrepancy Description**: On first launch, the Android store moves files out of credential-protected storage "to cover future changes", but v1 never writes there. This code path is built only for a possible future need.
* **Rationale & Recommendation**: Remove it. Write a migration when a later version actually changes where data is stored.

### 11. 🟢 Hashing and the timestamp cache add work and a privacy declaration for little gain - Severity: Nit
* **Reviewer Lens:** `egm-zoom-out` (rated Major by the reviewer; rated lower here because it costs effort, not correctness)
* **Affected Scope:** Lines 193, 218–223, 325, 477, 591, 649, 675, 705
* **Discrepancy Description**: Only the app writes these files, and the user can't reach the folders. Even so, every check compares a SHA-256 hash. A size/modification-time cache makes this affordable, and that cache is the only reason the app needs the privacy-manifest "file timestamp API" entry (lines 477, 675). It also makes the renderer write hashes back into `sound_catalog.json` (line 649).
* **Rationale & Recommendation**: Define "valid" as: the file exists, is not empty, and its header decodes. Drop `sha256`, the cache, and the privacy-manifest entry. The import-time re-decode (line 325) already catches files that were bad when written.

### 12. 🟢 A shared schema for a store file that never moves between platforms - Severity: Nit
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 540, 595–597, 794, 929
* **Discrepancy Description**: `alarm_store.schema.json` and the tests on each platform enforce the same shape, but no iOS store file is ever read on Android, or the other way round. The Android tests would also need a JSON Schema library.
* **Rationale & Recommendation**: Keep schemas only for the two shared spec files. Describe the data model in `PARITY.md`, and test each store with save-and-reload tests.

### 13. 🟢 The fade curve is written down in four places - Severity: Nit
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 158–159, 583, 612, 654
* **Discrepancy Description**: The curve appears as a formula, as a 49-point table in the JSON spec, as `gain_table_v1.csv`, and in tests that compare the table against the CSV. A straight line in dB needs only two numbers, T and F.
* **Rationale & Recommendation**: Pick one source. Either ship T and F and let each platform compute the curve, or ship the table and drop the formula and the CSV. Move the iOS-only fields (`iosFileSeconds`, `iosStartFadeMs`, `iosEndReleaseMs`) into the renderer's settings.

### 14. 🟢 Some data-model fields belong elsewhere or have no use - Severity: Nit
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 182–183, 188–189, 704
* **Discrepancy Description**:
  * `Alarm.fadeSpecVersion` repeats `Sound.fadeSpecVersion`, and alarms don't render anything.
  * Nothing reads `blockedAt`.
  * Bundled sounds come from the catalogue (line 704), so storing `kind: bundled` entries in the store is redundant.
* **Rationale & Recommendation**: Keep `fadeSpecVersion` on `Sound` only. Drop `blockedAt` unless the UI uses it. Store only imported sounds.

### 15. 🟢 The check against renaming shipped sounds also covers Android, which doesn't need it - Severity: Nit
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Line 546
* **Discrepancy Description**: The never-rename rule exists because AlarmKit keeps file names inside scheduled alarms. Android looks sounds up by `soundId` when the alarm fires, so renaming a file can't break a pending alarm.
* **Rationale & Recommendation**: Limit `check_shipped_sounds.sh` to the iOS sounds folder.

### 16. 🟢 The custom daylight-saving gap logic may not survive Spike 0 - Severity: Nit
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 204, 361, 688, 790, 833
* **Discrepancy Description**: The design builds and tests custom gap handling on both platforms, across three time zones. But the Spike 0 table (line 361) already allows adopting AlarmKit's behaviour as the rule for both apps.
* **Rationale & Recommendation**: Settle the rule from the Spike 0 result before writing `AlarmRules`. If the platform default is acceptable, remove the custom gap code.

### 17. 🟢 The import parity tests check only accept or reject, not the audio produced - Severity: Nit
* **Reviewer Lens:** `egm-inventive-catalyst`
* **Affected Scope:** Lines 337, 612–615, 863
* **Discrepancy Description**: The claim that "the first 24 s match" on both platforms (line 337) holds only if the shared test cases pin down the output. Each case now expects only "accepted" or "rejected with a reason". AVFoundation and MediaCodec may also handle the silent padding at the start of MP3 and AAC files differently, which would shift where the audio starts.
* **Rationale & Recommendation**: Give each case expected outputs, checked within a tolerance on both platforms:
  * the trim offset in samples;
  * the measured loudness;
  * a 1-second loudness envelope over the first 24 s.

  Include MP3 and AAC cases with known start padding. See finding 5.

### 18. 🟢 A shared app library lives under `tools/` - Severity: Nit
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 142, 627–633, 665
* **Discrepancy Description**: `FadeKit` ships inside the iOS app, but it lives in `tools/renderer/`, a folder name that suggests build-only code.
* **Rationale & Recommendation**: Move it to `ios/Packages/FadeKit`, and have the command-line renderer depend on it from there.

### 19. 🟢 The file plan goes into great detail before the go/no-go point - Severity: Nit
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 525–950 (see also 356)
* **Discrepancy Description**: The plan lists 64 files with function signatures. The "Stop. Revisit the iOS fade approach" outcome of Spike 0 (line 356) could make much of the iOS part obsolete.
* **Rationale & Recommendation**: Mark the iOS file list as provisional until Spike 0 passes.

### 20. 🟢 The document lists itself as a file to create - Severity: Nit
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Line 948
* **Discrepancy Description**: Item 64 tells the implementer to create `docs/designs/mellowclock.md`, which is this document.
* **Rationale & Recommendation**: Remove the item.
