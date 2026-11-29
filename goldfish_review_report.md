# Goldfish Annotated Review Report

**Status: resolved** (2026-11-29). Author chose "auto accept": 20 PROPOSE FIX items applied to `docs/designs/mellowclock.md` (CB1–CB5, CM2–CM16, plus the listed nit fixes). Escalated items CM1 (hold time) and the D2 part of CM5 (iOS background work) were not applied; they are recorded in the design as Open Questions Q9 and Q10. 0 contested. About 55 nits declined.

**Target:** `docs/designs/mellowclock.md` (full file, lines 1–978)
**Findings source:** [consolidated_review_report.md](consolidated_review_report.md), which merges the five stage reports. Item IDs (CB, CM) match that report.

**Summary of suggestions:**

| Suggestion | Count | Items |
| --- | --- | --- |
| PROPOSE FIX | 20 | CB1–CB5, CM2–CM16 |
| ESCALATE | 2 | CM1, plus part of CM5 (D2) |
| CONTEST | 0 | |
| DECLINE | about 55 nits | Wording-only nits, folded into the sections that the fixes already rewrite where it costs nothing |

No finding is contested. I checked the five Blockers against the document text, and each one is accurate.

## Prioritized Findings & AI Suggestions

### [Issue 1] CB1 [`egm-design`, `egm-comprehension`, `egm-zoom-out`, `egm-implementation-readiness`] - Severity: Blocker
*   **Affected Scope:** [Lines 174-264](docs/designs/mellowclock.md#L174-L264) (Data model, Alarm rules, iOS Reconciler); [lines 733-739](docs/designs/mellowclock.md#L733-L739); [line 881](docs/designs/mellowclock.md#L881)
*   **Discrepancy Description:** `Alarm` has no fire time. Line 202 moves a past one-time alarm to tomorrow. The Reconciler schedules missing alarms (step 5) before it turns off past one-time alarms (step 6), so a one-time alarm that already rang is set again. `StopAlarmIntent` is a second writer to the store, and as written it is the wrong intent type for AlarmKit.
*   **Rationale:** A one-time alarm rings again the next day. This breaks G8.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** The finding is accurate: the step order is written exactly as described at lines 262–263. Adding one field and reordering the steps fixes it. Removing `StopAlarmIntent` also removes the concurrent-write problem (Critic N4) without adding a write journal.
*   ***Proposed Edit:***
    *   Location: Data model `Alarm` block. Change: add `nextFireAt: Instant?  // when the OS alarm is set to ring; null when not scheduled`.
    *   Location: Alarm rules, "After ringing". Change: "A one-time alarm whose `nextFireAt` is in the past becomes `userOff`. Each app's Reconciler applies this rule on its next pass."
    *   Location: iOS Reconciler steps. Change: replace the seven steps with:
        1.  Load the store; abort on error.
        2.  Check AlarmKit authorization.
        3.  Turn off one-time alarms whose `nextFireAt` has passed.
        4.  Check the sounds of armed and blocked alarms.
        5.  Block alarms whose sound is absent or invalid.
        6.  Cancel OS alarms that are not armed, schedule armed alarms that are missing, and record `nextFireAt`.
        7.  Retry failed cancels on the next pass.
    *   Location: Android Reconciler, and file 55. Change: "same order".
    *   Location: `StopAlarmIntent` paragraph, file 31, and the CUJ 1 iOS note. Change: delete them. If AlarmKit requires an intent for the Stop button, it is a `LiveActivityIntent` that only stops the alarm and never writes the store.

### [Issue 2] CB2 [`egm-design`, `egm-structural`, `egm-comprehension`, `egm-zoom-out`] - Severity: Blocker
*   **Affected Scope:** No section exists; it belongs before [line 473](docs/designs/mellowclock.md#L473). "P3" appears at [line 357](docs/designs/mellowclock.md#L357).
*   **Discrepancy Description:** There is no Risks & Mitigations section. Risks recorded in the brief were dropped, along with the security trade-offs. "P3" is never defined.
*   **Rationale:** The feature-spec standard requires a Risks & Mitigations section.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** Accurate. A human reader needs this section, not only the reviewers. Following Stage 8, the table is capped at 12 rows, and each row is either "accepted" or points to an existing part of the design.
*   ***Proposed Edit:***
    *   Location: new `## Risks & Mitigations` section after Alternatives. Change: a 12-row table with columns Risk / Trigger / Effect / Handling:
        1.  Missing file plays the iOS default sound (Q2).
        2.  Restore or offload leaves alarms shown as on but not scheduled (Q6).
        3.  AlarmKit same-minute and late-firing bugs.
        4.  Auto-stop and vibration may not be settable on iOS (Q3).
        5.  Android force-stop.
        6.  Phone makers killing background apps.
        7.  A sleeping user never sees the error.
        8.  iOS fire time cannot be observed.
        9.  A daylight-saving shift creates a same-minute clash.
        10. Weaker file protection for alarm audio.
        11. Decoding user-supplied files.
        12. Oversleeping (accepted by the author).
    *   Location: line 357. Change: "Keep P3 prevention as the main defence" becomes "Keep the prevention rules in Storage and Risks row 1 as the main defence."

### [Issue 3] CB3 [`egm-design`, `egm-codebase-details`] - Severity: Blocker
*   **Affected Scope:** [Line 207](docs/designs/mellowclock.md#L207), [line 251](docs/designs/mellowclock.md#L251), [line 728](docs/designs/mellowclock.md#L728)
*   **Discrepancy Description:** A fixed AlarmKit schedule is an absolute moment. After a time-zone change, a one-time alarm rings at the old moment.
*   **Rationale:** This breaks G8 and contradicts line 207.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** Accurate. A relative schedule that does not repeat keeps the clock time.
*   ***Proposed Edit:***
    *   Location: AlarmScheduler (Technical Plan and file 30). Change: "a fixed schedule (one-time)" becomes "a relative schedule with no recurrence (one-time), so it keeps the clock time across time-zone changes".
    *   Location: Spike 0. Change: add a row that checks this.

### [Issue 4] CB4 [`egm-implementation-readiness`, `egm-style`, `egm-zoom-out`, `egm-inventive-catalyst`, `egm-design`] - Severity: Blocker
*   **Affected Scope:** [Lines 160-166](docs/designs/mellowclock.md#L160-L166), [lines 319-337](docs/designs/mellowclock.md#L319-L337), [lines 713-719](docs/designs/mellowclock.md#L713-L719), [lines 855-863](docs/designs/mellowclock.md#L855-L863)
*   **Discrepancy Description:** The import steps are in the wrong order. Several thresholds are undefined, and some failure cases have no step. Android stems can be 10 minutes long, which conflicts with the size limits and the 3-minute auto-stop.
*   **Rationale:** Parity (line 337) cannot be met, and the size limits contradict each other.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** Accurate. Making the Android stem the same 29.5 s excerpt makes both pipelines identical up to the fade step. That fixes the size clash and removes the Ogg option.
*   ***Proposed Edit:***
    *   Location: Fade Spec table. Change: add these fields:
        *   `silenceThresholdDbfs` (-50)
        *   `minSecondsAfterTrim` (3)
        *   `loudnessMethod` (ITU-R BS.1770 integrated, whole clip)
        *   `normaliseRule` ("gain to -16 LUFS, then a true-peak limiter at -1 dBTP")
        *   `loopCrossfadeMs` (150)
        *   `sampleRateHz` (24000), `channels` (1)
        *   `androidStemSeconds` (= `iosFileSeconds`)
    *   Location: Import pipeline. Change: replace the flow with one numbered order shared by both apps:
        1.  Size check (50 MB) and cap check (200 MB).
        2.  Copy in.
        3.  Decode (stop if DRM or unreadable).
        4.  Downmix to mono and resample to 24 kHz.
        5.  Trim leading silence.
        6.  Check silence and minimum length.
        7.  Take a 29.5 s excerpt, extending short clips by looping.
        8.  Normalise.
        9.  Crossfade the loop point.
        10. [iOS] Apply the fade.
        11. Encode WAV.
        12. Re-decode and verify.
    *   Location: Android stem length (line 336, file 50). Change: delete the 10-minute cap; the stem is the same 29.5 s pre-fade excerpt in mono 24 kHz WAV.
    *   Location: `spec/golden/import_cases`. Change: each case also expects a trim offset, a loudness value and the first-24 s envelope.

### [Issue 5] CB5 [`egm-implementation-readiness`, `egm-style`, `egm-zoom-out`, `egm-comprehension`] - Severity: Blocker
*   **Affected Scope:** [Lines 169-197](docs/designs/mellowclock.md#L169-L197), [lines 595-597](docs/designs/mellowclock.md#L595-L597), [line 683](docs/designs/mellowclock.md#L683), [line 829](docs/designs/mellowclock.md#L829)
*   **Discrepancy Description:** The JSON encoding is undefined, and the two apps' state types would encode differently. Day and time formats are undefined. No schema validator is chosen.
*   **Rationale:** The two apps would write incompatible files, and CI cannot run without a validator.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** Accurate. Stage 8 (C9) and Stage 9 (B4) disagree on whether to keep the schema. Defining the exact JSON in the document and testing against one golden fixture satisfies both, and needs no validator dependency.
*   ***Proposed Edit:***
    *   Location: Data model. Change: replace the pseudo-type block with a JSON example plus a field table. Field formats:
        *   `id`: lower-case UUID string.
        *   `hour`, `minute`: integers.
        *   `repeatDays`: array of `"mon"`…`"sun"`.
        *   `label`: string or null.
        *   `soundId`: string.
        *   `state`: `"armed"`, `"userOff"` or `"blocked"`.
        *   `blockedReason`: `"absent"`, `"invalid"`, `"deleted"` or null.
        *   `blockedSoundName`: string or null.
        *   `nextFireAt`: ISO-8601 UTC string or null.

        `Sound` keeps `id`, `kind`, `displayName`, `fileName`, `durationMs` and `createdAt`. The store holds imported sounds only. Remove `Alarm.fadeSpecVersion`, `blockedAt`, `masterFileName` and `sha256`.
    *   Location: files 10, 25, 42, 46, 62 and CI. Change: delete `alarm_store.schema.json`. Add `spec/golden/alarm_store_v1.json`. Both apps hand-write their encoders and check them by decoding and re-encoding that file to an identical result.

### [Issue 6] CM1 [`egm-comprehension`, `egm-design`, `egm-structural`, `egm-style`] - Severity: Major
*   **Affected Scope:** [Line 13](docs/designs/mellowclock.md#L13), [line 35](docs/designs/mellowclock.md#L35), [lines 160-162](docs/designs/mellowclock.md#L160-L162)
*   **Discrepancy Description:** The text promises about 6 s at peak. A 29.5 s file with a 24 s ramp and a 1 s end release leaves about 4.5 s.
*   **Rationale:** The numbers contradict each other.
*   ***AI Suggestion:*** ESCALATE
*   ***Justification:*** The finding is accurate. Which number to keep is the author's call, because decision R3-1 says about 6 s, and it cannot be settled from the files.
*   ***Proposed Edit:***
    *   Location: Overview, G2, Fade Spec. Change: depends on decision D1:
        *   **(a)** Keep 29.5 s and about 4.5 s at peak.
        *   **(b)** Lengthen the file to about 31 s to keep 6 s; this depends on Spike 0 Q5.
        *   **(c)** Keep 29.5 s and 6 s by removing the end release.

### [Issue 7] CM2 [`egm-style`, `egm-comprehension`] - Severity: Major
*   **Affected Scope:** [Lines 13-24](docs/designs/mellowclock.md#L13-L24), [G2/G3/G6](docs/designs/mellowclock.md#L35-L40), [CUJ 6](docs/designs/mellowclock.md#L110-L114)
*   **Discrepancy Description:** iOS behaviour that has not been verified is stated as fact.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** Accurate.
*   ***Proposed Edit:*** Add an Overview sentence: "iOS behaviours tagged (Q#) are pending Spike 0." Add the tags "(iOS: Q1)" to G2, "(iOS: Q3)" to G3, "(iOS: Q2)" to G6 and "(iOS: Q4)" to CUJ 6. Attribute "no volume control" to developer reports.

### [Issue 8] CM3 [`egm-design`, `egm-style`] - Severity: Major
*   **Affected Scope:** [Lines 244-261](docs/designs/mellowclock.md#L244-L261), [lines 696-699](docs/designs/mellowclock.md#L696-L699)
*   **Discrepancy Description:** If the store fails to load, it reads as empty, and the Reconciler then cancels every alarm. The protection class is not named.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** Accurate. Following Stage 8, the fix is to abort the pass; no backup copy is needed.
*   ***Proposed Edit:*** Add to the Reconciler and files 27 and 48: "If the store is missing, it is treated as empty only on first launch. If it is unreadable, fails to decode, or has a newer `schemaVersion`, the pass stops without scheduling or cancelling anything, and runs again on the next trigger." Name the iOS protection class: `completeUntilFirstUserAuthentication` for `alarms.json`.

### [Issue 9] CM4 [`egm-zoom-out`, `egm-codebase-details`, `egm-style`] - Severity: Major
*   **Affected Scope:** [Lines 213-223](docs/designs/mellowclock.md#L213-L223), [line 306](docs/designs/mellowclock.md#L306), [line 847](docs/designs/mellowclock.md#L847)
*   **Discrepancy Description:** The SHA-256 check runs at fire time. On Android, `FileNotFoundException` is an `IOException`, so a missing file is reported as `unreadable`.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** Accurate.
*   ***Proposed Edit:*** Sound check states:
    *   `absent`: the file does not exist (checked first).
    *   `invalid`: the file is zero bytes or its header does not decode.
    *   `unreadable`: any other I/O or security error.

    Remove the hash, the cache and the privacy-manifest timestamp entry. Keep the catalogue hashes for build-time checks only.

### [Issue 10] CM5 [`egm-zoom-out`, `egm-codebase-details`, `egm-comprehension`] - Severity: Major
*   **Affected Scope:** [Lines 233-265](docs/designs/mellowclock.md#L233-L265), [lines 706-719](docs/designs/mellowclock.md#L706-L719), [lines 741-743](docs/designs/mellowclock.md#L741-L743)
*   **Discrepancy Description:** The iOS background notifier can never fire. The master and mirror copies guard against a loss that does not happen. The diagram is wrong about where bundled sounds play from.
*   ***AI Suggestion:*** PROPOSE FIX for the storage and diagram; ESCALATE for decision D2 (no iOS background work).
*   ***Justification:*** Accurate. Dropping the notifier means iOS users learn about a missing sound only when they open the app. That trade-off is the author's to accept.
*   ***Proposed Edit:*** Delete `BlockedAlarmNotifier` (diagram, Technical Plan, file 33) and the iOS notification permission. Keep one file per import, `Library/Sounds/mellow_<uuid>_v1.wav`. Delete `masterFileName`, `restoreMirror` and the mirror re-copy step. In the diagram, bundled sounds play from the app bundle. Add Risks row 7.

### [Issue 11] CM6 [`egm-codebase-details`, `egm-implementation-readiness`, `egm-design`, `egm-zoom-out`] - Severity: Major
*   **Affected Scope:** [Lines 300-312](docs/designs/mellowclock.md#L300-L312), [lines 864-905](docs/designs/mellowclock.md#L864-L905)
*   **Discrepancy Description:** Android ringing has several gaps:
    *   no restart mode;
    *   a 5 s give-up on unreadable files;
    *   a `VolumeShaper` start offset that is not public API;
    *   missing `PendingIntent` flags;
    *   no `CATEGORY_ALARM`;
    *   orphaned OS alarms;
    *   no rule for an alarm that fires while another is ringing.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** Accurate. Each fix is a one-line specification.
*   ***Proposed Edit:*** In the AlarmService section and files 52, 53, 56 and 58:
    *   `onStartCommand` returns `START_REDELIVER_INTENT`.
    *   Retry an unreadable sound once per second until auto-stop. When it becomes readable, start at the right point on the curve.
    *   Build the shaper from the remaining table points: convert dB to amplitude, rescale times to 0–1, set the duration to (24 s − elapsed), use `INTERPOLATOR_TYPE_LINEAR`, and play at volume 1.0 if 24 s or more have passed.
    *   `PendingIntent` uses `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`, with data URI `mellowclock://alarm/<uuid>`.
    *   The notification sets `CATEGORY_ALARM`, a full-screen intent and ongoing.
    *   `AlarmReceiver` logs and ignores IDs that are not armed.
    *   Deleting an alarm cancels its `PendingIntent` before removing it from the store.
    *   A second alarm that fires while one is ringing stops the first and starts its own ring.

### [Issue 12] CM7 [`egm-design`, `egm-codebase-details`, `egm-zoom-out`] - Severity: Major
*   **Affected Scope:** [Lines 276-298](docs/designs/mellowclock.md#L276-L298), [lines 801-840](docs/designs/mellowclock.md#L801-L840)
*   **Discrepancy Description:** The direct-boot text does not match the manifest. If notifications are denied, an alarm rings that cannot be dismissed. The foreground-service type and the Play declaration are missing. `targetSdk` is not a fixed number, the dependency list is incomplete, and there is a migration with nothing to migrate.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Proposed Edit:***
    *   Mark all four components `directBootAware` in the Technical Plan.
    *   Saving an alarm requires `POST_NOTIFICATIONS`. If it is denied, the editor shows why and links to Settings.
    *   `foregroundServiceType="systemExempted"`, with `mediaPlayback` as the fallback after Spike 0. Pass the type to `startForeground`, and add the Play Console declaration to Rollout.
    *   Set `targetSdk = 36` (confirm against Play's target-API policy at Stage 2).
    *   List the dependencies: coroutines, `activity-compose`, `core-ktx`, `lifecycle-viewmodel-compose`.
    *   Delete the migration sentence in file 48.

### [Issue 13] CM8 [`egm-design`, `egm-structural`, `egm-comprehension`, `egm-implementation-readiness`, `egm-codebase-details`] - Severity: Major
*   **Affected Scope:** [Lines 41-46](docs/designs/mellowclock.md#L41-L46), [lines 205-210](docs/designs/mellowclock.md#L205-L210), [line 250](docs/designs/mellowclock.md#L250), [lines 752-775](docs/designs/mellowclock.md#L752-L775)
*   **Discrepancy Description:** There is no way back from `blocked`. Re-arming skips the same-minute rule. A revoked AlarmKit permission is not handled. Two places give different times for requesting authorization. Nothing owns the delete flow, and scheduler errors are not handled.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Proposed Edit:***
    *   Add a "State transitions" table with five rows.
    *   Every move to `armed` runs `conflicts()`.
    *   The Reconciler checks authorization on every pass. If it is missing, show the banner "Alarms can't ring: allow alarms in Settings" and skip scheduling.
    *   Request authorization once, in onboarding.
    *   `AppModel.deleteSound` (iOS) and `AlarmRepository.deleteSound` (Android) run in this order: confirm, block alarms, save, cancel OS alarms, delete the file. If a cancel fails, the file is kept.
    *   If `schedule()` throws, the alarm stays `armed`, the event is logged, a banner is shown, and the next pass retries.

### [Issue 14] CM9 [`egm-style`, `egm-implementation-readiness`, `egm-comprehension`] - Severity: Major
*   **Affected Scope:** [G3 line 37](docs/designs/mellowclock.md#L37), [line 892](docs/designs/mellowclock.md#L892)
*   **Discrepancy Description:** The 3-minute auto-stop is measured from different start points in different sections.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** The Ringing screen design already uses the scheduled time ("Stops by itself at 7:03"). Using that start point everywhere matches what the user sees.
*   ***Proposed Edit:*** G3: "stops 3 minutes after the scheduled alarm time". Apply the same wording to the Android error screen and the iOS scheduler.

### [Issue 15] CM10 [`egm-design`, `egm-structural`, `egm-implementation-readiness`, `egm-zoom-out`] - Severity: Major
*   **Affected Scope:** [Lines 66-76](docs/designs/mellowclock.md#L66-L76), [lines 350-361](docs/designs/mellowclock.md#L350-L361), [lines 552-577](docs/designs/mellowclock.md#L552-L577)
*   **Discrepancy Description:** Spike 0 says "Q1–Q7". Q5 and Q6 have no decision row. The autumn daylight-saving overlap, the relative one-time schedule and the Android loop and Doze rows are missing.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Proposed Edit:*** Say "Q1–Q8". Add decision rows for:
    *   Q5 (length or format rejected: render at the longest accepted length);
    *   Q6 (alarms lost: Risks row 2; the Reconciler reschedules on the next launch);
    *   the one-time relative schedule;
    *   Android loop gap over 20 ms (switch to Media3 gapless);
    *   Doze delay over 1 s on a Xiaomi or OnePlus phone (Risks row 6 plus health-check guidance).

    Add the Q6 and autumn-overlap procedures to file 5. Add an optional 180 s file test, adopted only if it plays fully and total bundle growth is under 40 MB.

### [Issue 16] CM11 [`egm-implementation-readiness`, `egm-style`, `egm-comprehension`] - Severity: Major
*   **Affected Scope:** [Lines 509-523](docs/designs/mellowclock.md#L509-L523)
*   **Discrepancy Description:** The prerequisites are timed one stage late. The go/no-go decision has no owner. Files are not mapped to stages, and no stage has exit criteria.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Proposed Edit:*** The prerequisites come before Stage 1. Add the line "The author makes the go/no-go decision from `spike/RESULTS.md`." Add a Stage→files table and a "Done when" line for each stage. Reword the Stage 3 cut as "can be deferred (G5) without changing Stage 2".

### [Issue 17] CM12 [`egm-implementation-readiness`, `egm-codebase-details`, `egm-style`, `egm-zoom-out`, `egm-design`] - Severity: Major
*   **Affected Scope:** [Lines 529-542](docs/designs/mellowclock.md#L529-L542), [lines 952-972](docs/designs/mellowclock.md#L952-L972)
*   **Discrepancy Description:** CI does not run what the Verification Plan claims. Expected test values are produced by the code under test, the loop-seam metric is undefined, Android 13 has no test device, and iOS fire times cannot be traced.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Proposed Edit:***
    *   `ci.yml` adds:
        *   `xcodebuild analyze`;
        *   `xccov` and Kover with a 90% gate on the named classes;
        *   a re-render-and-compare step;
        *   `connectedAndroidTest` on an API 33 emulator.
    *   Add a `lint {}` block to file 44.
    *   Add `tools/golden/make_golden.py` (standard library only), which computes the gain table and envelopes from the formula.
    *   Define the loop-seam metric: the largest jump in adjacent samples across the seam is at most peak × 0.01.
    *   Device matrix:
        *   iPhone on iOS 26.1 and 26.x latest;
        *   Android 13 (any device);
        *   Pixel on Android 14 and 16;
        *   Samsung on One UI 7;
        *   Xiaomi on HyperOS.
    *   Beta: 10 testers per platform for 14 nights. The author traces every missed alarm. An unexplained miss blocks release. iOS timing is checked from tester reports and manual device rows.
    *   Add tests for the delete order, `SystemEventReceiver`, late start and the `setStreamVolume` ban.

### [Issue 18] CM13 [`egm-implementation-readiness`, `egm-codebase-details`, `egm-style`] - Severity: Major
*   **Affected Scope:** [Lines 583-625](docs/designs/mellowclock.md#L583-L625), [lines 745-747](docs/designs/mellowclock.md#L745-L747), [lines 813-863](docs/designs/mellowclock.md#L813-L863)
*   **Discrepancy Description:** The rejection codes, the catalogue fields, the event-log format and the lock-file format are undefined. It is unclear which generated files are committed. Android has no FadeSpec or FadeShaper files.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Proposed Edit:***
    *   Enum `ImportRejection` = `tooLarge`, `capReached`, `unreadable`, `drm`, `silent`, `tooShort`, `verifyFailed`.
    *   Catalogue entries use `stemSha256` and `iosSha256`.
    *   Event record = `{ts, type, alarmId?, soundId?, detail}`, with the type list given.
    *   Lock lines look like `ios:mellow_birds_v1.wav` and `android:mellow_birds_v1`.
    *   Rendered iOS files are committed. The Android `res/raw` copies are generated into `build/` and checked against `spec/stems`.
    *   Add Android files `ringing/FadeShaper.kt` and `sounds/FadeSpec.kt`.
    *   Mention the event log in the Technical Plan.

### [Issue 19] CM14 [`egm-design`, `egm-structural`, `egm-style`, `egm-comprehension`] - Severity: Major
*   **Affected Scope:** [Lines 362-471](docs/designs/mellowclock.md#L362-L471)
*   **Discrepancy Description:** The rejection reasons give no trade-off. Alternative G promises an offer the design never describes. Some statistics have no source.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Proposed Edit:*** Rewrite each "Reason for Rejection" as "Rejected by author (R#-#): <trade-off>" or "Rejected in review: <trade-off>". Delete the bundled-sound-offer sentence in Alternative G. Cite the October 2026 Android distribution source. Link the forum threads listed in `research_notes.md`. Change the FFmpegKit wording to "archived by its maintainers in 2025 (per developer reports)".

### [Issue 20] CM15 [`egm-design`] - Severity: Major
*   **Affected Scope:** [Lines 20-30](docs/designs/mellowclock.md#L20-L30), [lines 484-487](docs/designs/mellowclock.md#L484-L487)
*   **Discrepancy Description:** There is no Android problem statement and no release bar.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Proposed Edit:*** Add an Android paragraph: the stock Clock app's gradual setting is a separate toggle, offers no bundled nature sounds, and does not fade a custom sound the same way on both platforms. Add a release gate to Rollout that repeats the beta criteria from CM12.

### [Issue 21] CM16 [`egm-structural`] - Severity: Major
*   **Affected Scope:** [Line 491](docs/designs/mellowclock.md#L491), [line 500](docs/designs/mellowclock.md#L500)
*   **Discrepancy Description:** "Additional Resources" and "Future Improvements" are H3 headings, so they sit inside the NFR section.
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Proposed Edit:*** Promote both to `##`.

### [Issue 22] Nits [all reviewers] - Severity: Nit
*   **Affected Scope:** ZO 12–20, Comp 9–20, Critic N1–N26, IR N1–N30.
*   ***AI Suggestion:*** PROPOSE FIX for the nits that affect correctness or build; DECLINE the rest.
*   ***Justification:*** Most nits are wording-only. The ones below change what an implementer would build, so they are worth fixing.
*   ***Proposed Edit (fixed):***
    *   Rename the app type to `MellowAlarm` (IR N10).
    *   Use `.fileImporter` with security-scoped access instead of document types (IR N8, N9).
    *   Use `getConsolidatedNotificationPolicy()` for the DND check (IR N11).
    *   Name the settings intents (IR N12).
    *   Fake the `AlarmScheduler` interface in tests (IR N14).
    *   Add the Gradle wrapper and app icons (IR N15).
    *   Add Spike 0 checks for the bundle-root sound and the `stopButton` initializer (IR N16, N17).
    *   Make the test alarm temporary and never stored (IR N6).
    *   Change item 64 to Modify (IR N1, ZO 20).
    *   Add `LicencesView.swift` (IR N25).
    *   Use one Android import path (IR N27).
    *   Use `armed` throughout (Critic N21).
    *   Use "earlier instant" throughout (Critic N15, IR N26).
    *   Give the CUJ 5 banner text (Critic N18).
    *   Mark the example file name `mellow_birds_v1.wav` (IR N20).
    *   Define "EGM" in the footer (Comp 20).
*   ***Declined:*** ASCII border alignment (Critic N5), renaming sections to the standard's names (Critic N6), subjective-phrase rewording (Critic N12–N14, N19, N20, N22–N24), Swift signature style (IR N23), and grammar drift (IR N24, N30). These are recorded here and not applied.
