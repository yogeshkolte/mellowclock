# Consolidated Review Report: MellowClock Design

*   **Target:** `docs/designs/mellowclock.md` (FeatureRange lines 1–508, DetailedRange lines 509–978)
*   **Date:** 2026-11-29
*   **Mode:** Consolidated report, all five stages run without checkpoints. The design document was not edited.
*   **Reviewer context:** the document, plus `research_notes.md` and `concepts_brief.md` (Stage 6 read the document alone). The two claude.ai design links were left out by the author.

## Stage reports

| Stage | Reviewers | Report | Raw result |
| --- | --- | --- | --- |
| 5. Initial Zoom Out | zoom-out, inventive-catalyst | [zoom_out_report.md](zoom_out_report.md) | 0 Blocker, 10 Major, 10 Nit |
| 6. Comprehension Test | comprehension | [comprehension_report.md](comprehension_report.md) | 0 Blocker, 8 Major, 12 Nit |
| 7. Critic Review (1–508) | design, structural, style | [critic_report.md](critic_report.md) | 1 Blocker, 22 Major, 26 Nit |
| 8. Intermediate Zoom Out | zoom-out | [intermediate_zoom_out_report.md](intermediate_zoom_out_report.md) | 1 Blocker, 4 Major, 2 Nit; 5 rejected additions; 14 conflicts settled |
| 9. Implementation Readiness (509–978) | implementation-readiness, codebase-details, style | [implementation_readiness_report.md](implementation_readiness_report.md) | 4 Blocker, 33 Major, 30 Nit |

## Verdict

**Not ready to implement.** The architecture held up in every stage: no reviewer challenged the core approach (AlarmKit with baked 30-second files on iOS, a live `VolumeShaper` ramp on Android, one shared Fade Spec, two native codebases). Every paraphrase in Stage 6 matched the intent.

The problems are in the details that decide whether an alarm rings at the right time with the right sound:
- the one-time alarm lifecycle;
- one-time alarms on iOS after a time-zone change;
- an undefined import pipeline and stored-data format;
- Android ringing details;
- a missing Risks section.

Stage 8's guidance holds: most fixes are deletions, so the design gets smaller.

After deduplication across all stages: **5 🔴 Blockers, 16 🟡 Majors, 1 group of 🟢 Nits.** Two items need an author decision (listed at the end).

---

## 🔴 Blockers

### CB1. A one-time alarm that already rang is scheduled again
*   **Where:** Data model (lines 174–185), next-occurrence rule (202), iOS Reconciler steps 5–6 (255–264), Android Reconciler (312, 881), `StopAlarmIntent` (238, 255, 733–735).
*   **Problem:**
    *   `Alarm` stores no fire time, and line 202 moves a past one-time alarm to tomorrow.
    *   The Reconciler schedules missing alarms (step 5) before it turns off past one-time alarms (step 6). A fired one-time alarm is therefore set again for tomorrow.
    *   `StopAlarmIntent` would also write the store at the same time as the Reconciler, and as written it is a plain App Intent, which AlarmKit's stop button does not accept.
*   **Action:**
    1.  Add `nextFireAt` to `Alarm`, set on every schedule.
    2.  Reorder the Reconciler on both platforms:
        1.  load (abort on error, see CM3);
        2.  check authorization;
        3.  turn off one-time alarms whose `nextFireAt` has passed;
        4.  check the sounds of armed and blocked alarms;
        5.  block alarms whose sound is missing;
        6.  cancel, then schedule, and record `nextFireAt`;
        7.  retry failed cancels.
    3.  Remove `StopAlarmIntent`, so the Reconciler is the only writer. If AlarmKit needs an intent for Stop, use one that only stops the alarm.

### CB2. No Risks & Mitigations section
*   **Where:** Missing. Belongs around line 472. "P3" at line 357 is undefined.
*   **Problem:** Risks recorded in the brief were dropped:
    *   AlarmKit may play its default sound for a missing file.
    *   A restore to a new iPhone leaves alarms shown as on with none scheduled.
    *   AlarmKit same-minute and late-alarm bugs.
    *   An Android force-stop cancels every alarm, and phone makers kill background apps.
    *   A sleeping user never sees the error.

    The security trade-offs are not stated either: weaker file protection, and decoding user-supplied files.
*   **Action:** Add the section with at most 12 rows. Each row is either "accepted" or points to an existing section or Q number; it must not add new mitigations. Include:
    *   the known and possible iOS exceptions (the parity exceptions list);
    *   that iOS fire time cannot be observed;
    *   daylight-saving shifts that create same-minute clashes.

    Replace "P3" with a pointer to this table.

### CB3. iOS one-time alarms ring at the wrong local time after a time-zone change
*   **Where:** Lines 207, 251, 728.
*   **Problem:** A fixed AlarmKit schedule is an absolute moment, not a clock time. This breaks G8 and contradicts line 207.
*   **Action:** Use a relative, non-repeating AlarmKit schedule for one-time alarms. Add a Spike 0 check.

### CB4. The import pipeline is out of order and its numbers are undefined
*   **Where:** Lines 165, 319–337, 641, 713–719, 855–856, 863.
*   **Problem:**
    *   The 3-second check runs before trimming, and the 50 MB check runs after decoding.
    *   There are no steps for the silent, DRM, unreadable and verify-failure cases.
    *   iOS leaves out downmix and resampling.
    *   The silence threshold, loudness window, the behaviour when -16 LUFS would exceed -1 dBTP, and the crossfade length are undefined.
    *   Android stems of up to 10 minutes contradict the 50 MB and 200 MB limits and the 3-minute auto-stop, and they use memory badly.

    Together these break the parity rule at line 337.
*   **Action:**
    *   Write one numbered import order shared by both apps: size and cap check, copy, decode, downmix and resample, trim, length and silence checks, normalise, loop crossfade, then (iOS only) fade, encode, verify.
    *   Put every threshold in `fade_spec_v1.json`.
    *   Make Android stems the same 29.5 s pre-fade excerpt in mono 24 kHz 16-bit WAV. This removes the size clash and the Ogg option.
    *   Add expected trim offset, loudness and first-24-s envelope to each golden import case.

### CB5. The stored JSON format is undefined
*   **Where:** Lines 169–197, 595–597, 683, 794, 829, 929.
*   **Problem:**
    *   iOS `blocked(reason)` and the Android sealed class encode differently from each other and from the schema.
    *   The encodings of `Instant`, UUID letter case and weekday numbering are undefined. Swift counts Sunday as 1; Java counts Monday as 1.
    *   CI depends on a JSON Schema validator that the plan never chooses.
*   **Action:**
    *   Define the exact JSON for each field in the Data model section: a `state` string, a nullable `blockedReason`, `repeatDays` as `["mon",…]`, ISO-8601 UTC times, lower-case UUIDs.
    *   Require hand-written encoders.
    *   Drop `alarm_store.schema.json` and the validator. Test each app against one shared golden JSON fixture by saving and reloading it. This also closes IR M22 and Comp 14.

---

## 🟡 Majors

| ID | Issue | Action |
| --- | --- | --- |
| CM1 | **The fade numbers disagree.** The text says a 30 s file with about 6 s at peak; the spec gives 29.5 s − 24 s − 1 s, about 4.5 s (lines 13, 35, 160–162). | **Author decision D1 below.** Then use one set of numbers everywhere, read from `iosFileSeconds`. |
| CM2 | **Unverified iOS behaviour is stated as fact:** looping, auto-stop, no vibration, the missing-file result, before-first-unlock reads (lines 13, 16, 18, 24, 37, 40, 114). | Add one Overview sentence: "iOS items tagged (Q#) are pending Spike 0." Tag G2 with Q1, G3 with Q3, G6 with Q2 and CUJ 6 with Q4. Keep the details in the Risks table. |
| CM3 | **A store that fails to load makes the Reconciler cancel every alarm** (lines 244, 258, 261, 696–699). | Abort the pass on any load or decode error, or on a newer `schemaVersion`. The Reconciler retries on its next pass. Name the protection class for `alarms.json`. No backup copy (writes are already atomic). |
| CM4 | **The sound validity check is too heavy and misreports missing files.** SHA-256 at fire time puts G1 at risk. On Android, `FileNotFoundException` is an `IOException`, so a missing file reads as "unreadable" (lines 216–223, 306, 847, 889). | A file is valid if it exists, is not empty and its header decodes. Check existence first; only other I/O or security errors count as unreadable. Drop the runtime hash, the timestamp cache and the privacy-manifest entry. Catalogue hashes stay for build checks. |
| CM5 | **iOS keeps work that can never run, and an extra copy.** The blocked-alarm notifier has no background trigger. The master and mirror copies guard against a loss that does not happen, and the master is stored already faded (lines 236–248, 257, 265, 671, 706, 716–719, 741–743). | No iOS background work: remove `BlockedAlarmNotifier` and the iOS notification permission. Keep one file per import in `Library/Sounds`. Fix the diagram so bundled sounds play from the bundle. |
| CM6 | **Android ringing has several defects** (lines 303–312, 868–893, 902–905). | <ul><li>`START_REDELIVER_INTENT`</li><li>Retry an unreadable sound once a second until auto-stop, then start the ramp at the right point</li><li>Slice the `VolumeShaper` curve (dB to amplitude, times rescaled, `INTERPOLATOR_TYPE_LINEAR`, volume 1.0 if 24 s or more have passed)</li><li>`FLAG_IMMUTABLE \| FLAG_UPDATE_CURRENT`, with the alarm ID in the intent's data URI</li><li>`CATEGORY_ALARM`, full-screen intent, ongoing</li><li>`AlarmReceiver` ignores IDs that are not armed</li><li>Cancel the OS alarm before removing it from the store</li><li>A rule for a second alarm firing while one is ringing</li></ul> |
| CM7 | **Android permissions and platform policy are incomplete** (lines 276–278, 297, 805–823, 840). | <ul><li>Mark all four components `directBootAware`</li><li>Saving an alarm requires notification permission</li><li>Foreground-service type and Play Console declaration for each Spike 0 outcome, passed to `startForeground`</li><li>A fixed `targetSdk`</li><li>List every dependency</li><li>Delete the credential-storage migration</li></ul> |
| CM8 | **Alarm states have no full lifecycle.** There is no way back from `blocked`, toggles and re-arms skip the same-minute rule, a revoked AlarmKit permission is not handled, and nothing owns the delete flow (lines 41–46, 180–182, 208, 250, 707, 752–755, 775). | Add a state-transition table with five rows: armed→userOff, armed→blocked, blocked→armed on a picked sound, blocked→armed when the sound returns and the user confirms, userOff→armed from the toggle. Every move to armed runs the same-minute check. Check AlarmKit authorization on each pass; if it is missing, show a banner and skip scheduling. Pick one authorization trigger. Give `deleteSound` one owner with the exact order and a failed-cancel rule. |
| CM9 | **The auto-stop start point varies:** scheduled time in one place, ring start in another (G3, lines 309, 728, 892). | Pick one and use it everywhere, including the error screen. |
| CM10 | **Spike 0 is incomplete** (lines 72–76, 352–361, 519, 552–573). | Say "Q1–Q8". Add procedures and decision rows for: <ul><li>Q5 and Q6</li><li>the autumn daylight-saving overlap</li><li>the one-time relative schedule</li><li>Android loop gap</li><li>Doze on Xiaomi or OnePlus</li></ul> Also add an optional 180 s iOS file test with a rule for adopting it. |
| CM11 | **Stages are loosely defined:** the prerequisites are dated one stage late, the go/no-go has no owner, files are not mapped to stages, and no stage has exit criteria (lines 511–523). | Prerequisites come before Stage 1. The author decides go/no-go. Add a "Stage: N" field to each file and a "done when" list to each stage. Reword the import cut as "deferring G5". |
| CM12 | **The Verification Plan claims checks CI does not run** (lines 541–542, 612–615, 654–657, 937, 959–972). | <ul><li>Coverage tools with a 90% gate</li><li>`xcodebuild analyze`</li><li>An Android `lint {}` block</li><li>A `connectedAndroidTest` step</li><li>Expected values computed from the formula by an independent script</li><li>A CI re-render that compares output byte for byte</li><li>A measurable loop-seam metric</li><li>An Android 13 device and named OS versions in the matrix</li><li>Concrete beta criteria</li><li>iOS fire timing checked with manual device rows</li><li>One manual Android capture row in `PARITY.md`</li><li>Missing tests: delete order, `SystemEventReceiver`, late start, the `setStreamVolume` ban</li></ul> |
| CM13 | **File and data details are undefined** (lines 588–591, 613–621, 722, 745–747, 813–814, 859, 862, 910). | <ul><li>A rejection-code enum with its messages</li><li>The catalogue entry shape (`stemSha256`, `iosSha256`)</li><li>Which generated folders are committed, and the lock line format</li><li>Add `FadeSpec.kt` and `FadeShaper.kt`</li><li>The event-log record format, also mentioned in the Technical Plan</li></ul> |
| CM14 | **The Alternatives section does not explain its rejections** (lines 369–471). Rejection reasons give no trade-off, Alternative G promises a bundled-sound offer the design never describes, and some statistics have no source. | One sentence per rejection naming the deciding trade-off, with the decision ID from the brief. Delete the Alternative G sentence. Cite or cut the 68% figure, the forum claims and the FFmpegKit claim. |
| CM15 | **There is no Android problem statement and no release bar** (lines 22–24, 64, 486). | Add a two-sentence Android paragraph and an engineering release gate. Product metrics stay out of scope. |
| CM16 | **Section structure.** Future Improvements and Additional Resources are nested under the NFRs (lines 491, 500). | Make both `##` headings. |

## 🟢 Nits

About 70 nits remain across the stage reports:
*   Stage 5: ZO 12–20
*   Stage 6: Comp 9–20
*   Stage 7: Critic N1–N26
*   Stage 9: IR N1–N30

They are wording, naming and small consistency fixes. Examples:
*   Broken ASCII diagram borders.
*   `armed` vs "enabled".
*   One Android import path.
*   Rename the app's `Alarm` type to avoid clashing with `AlarmKit.Alarm`.
*   Use `.fileImporter` with security-scoped access instead of document types.
*   Use `getConsolidatedNotificationPolicy()` for the DND check.
*   Mark item 64 as Modify.

Apply them while editing the sections they touch. None changes behaviour.

## Proposed additions rejected by Stage 8 (do not add)

| Proposal | Source | Reason |
| --- | --- | --- |
| iOS `BGAppRefreshTask` sound pre-check | ZO 6, IR M10 | Not guaranteed to run, needs a background mode, and does not help after a restore. |
| Android pre-check alarm before each ring | ZO 6 | Imports live in private storage, so there is little to catch, and it adds night-time wake-ups. |
| Android ringing watchdog | ZO 9 | A force-stop cancels it too. `START_REDELIVER_INTENT` covers system restarts. |
| Last-good store backup | Critic M3 | Writes are atomic, and the store is never overwritten while locked. |
| Saved ringing record | Critic M10 | `START_REDELIVER_INTENT` redelivers the alarm ID and time. |
| `masterSha256` | Critic N3 | The master copy is removed (CM5). |
| Gated RMS instead of LUFS | ZO 5 | Two loudness measures would weaken G4. |
| Clash re-check after a DST shift | Critic N1 | Rare. Listed as an accepted risk. |
| Automated Android audio-capture harness | Critic M12 | Replaced by one manual `PARITY.md` row. |

## Author decisions needed

*   **D1 (CM1): hold time at peak.** Stages 6–8 found the file arithmetic gives about 4.5 s at peak, not the about 6 s in decision R3-1. Choose one:
    *   **Keep 29.5 s, hold about 4.5 s.** Needs no Spike 0 dependency.
    *   **Keep the 6 s hold, file 30.5–31 s.** Needs Spike 0 (Q5) to confirm AlarmKit plays a file over 30 s without cutting it.
    *   **Keep 29.5 s and 6 s by shortening the end release to 0 s.** Each loop then cuts straight from peak to the floor, with a 10 ms start fade.
*   **D2 (CM5): no iOS background work.** This means a user whose sound goes missing while the app is closed (for example after a restore) gets no warning on iOS until they open the app. Stage 8 recommends accepting this as a risk.

## Traceability matrix

| Consolidated item | Stage 5 (ZO) | Stage 6 (Comp) | Stage 7 (Critic) | Stage 8 | Stage 9 (IR) |
| --- | --- | --- | --- | --- | --- |
| CB1 | 7 | 3 | M2, N4, N8 | Changes 2–4, C8 | B1, M9 |
| CB2 | — | 1 | B1, M13, M19 | Blocker, change 15 | — |
| CB3 | — | — | M4 | Change 9 | B2 |
| CB4 | 4, 5, 17 | — | M11 | Changes 10, 17, C4, C5 | B3, M16, N29 |
| CB5 | 12, 14 | 13, 14 | M16 (notation) | Changes 2, 18, C9 | B4, M22 |
| CM1 | — | 2 | M17, N25 | Change 1 | M14 (29.5 hard-coded) |
| CM2 | — | 6 | M18 | Change 1, C13 | — |
| CM3 | — | — | M3 | C10 | M21 |
| CM4 | 11 | — | M11 (hashing) | Hashing Major, change 6, C6/C7 | M1, M17 |
| CM5 | 1, 3, 6 | 12 | — | Changes 7–8, C1 | M10, M14 |
| CM6 | 8, 9 | 8 | M10, N2 | Change 11, C3 | M2, M3, M4, M5, M6 |
| CM7 | 10 | — | M7, M8 | Changes 12–13 | M7, M23, M24, M25, N2 |
| CM8 | — | 5, 7 | M9, M16 | Change 5 | M11, M12, M13, N5 |
| CM9 | — | 15 | — | — | M8 |
| CM10 | 2, 16 | 9, 10 | M5, M6, N7 | Spike 0 Major, change 14 | M27 |
| CM11 | 19 | 11 | — | Change 20 | M26 |
| CM12 | — | 16, 19 | M12, M14 | iOS tracing Major, change 17 | M28–M33 |
| CM13 | — | — | M14 | Event log Nit | M15, M17, M18, M19, M20 |
| CM14 | — | 17 | M1, M21, M22, N26 | Change 19, C12 | — |
| CM15 | — | — | M15 | Change 16, C11 | — |
| CM16 | — | — | M20 | Change 20 | — |
