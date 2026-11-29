# Goldfish Review Report: Stage 8 Intermediate Zoom Out

**Target:** `/Users/yogeshkolte/Code/mellowclock/docs/designs/mellowclock.md` (lines 1-978, not edited since Stages 5-7)
**Mode:** REVIEW
**Standard:** `/Users/yogeshkolte/.claude/plugins/cache/egm/egm/0.1.1/resources/document_standards/zoom-out-standard.md`
**Earlier reports considered:** `zoom_out_report.md` (Stage 5, "ZO"), `comprehension_report.md` (Stage 6, "Comp"), `critic_report.md` (Stage 7, "Critic"; it covered lines 1-508 only)

## Reviewer Status

| Reviewer | Status |
| --- | --- |
| `egm-zoom-out` | completed |

**Severity breakdown (this report only):** 🔴 Blocker 1 (re-confirmed: Critic B1, narrowed) · 🟡 Major 4 · 🟢 Nit 2 · plus 5 rejected additions and 14 resolved conflicts.

## Overall verdict

The design passes, but it needs changes. Fixing every proposed item as written would add an iOS background mode, two kinds of extra Android alarms, a backup store file, a crash journal, 180-second iOS files and an automated audio-capture harness. None of these is needed to close the problems they target. About 20 document changes close the one Blocker and every Major, and most of those changes are deletions. The net effect is that the design gets smaller.

Because the Stage 7 critic only reviewed lines 1-508, several of its "missing" items are already in the file plan. Critic M5 is covered at lines 565-573, M7 at 820-824, and M14 at 745-747 and 907-910.

---

## Prioritized Findings (Blockers -> Major -> Nits)

### The Risks section must not become a place to add features - 🔴 Blocker (re-confirms Critic B1, narrowed)
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** New `## Risks & Mitigations` section, placed around line 472. Also line 357 ("P3").
* **Discrepancy Description**: B1 still stands, because the design has no Risks section. If B1 is answered with a new mitigation for each risk, the ideas dropped below (watchdog, background refresh, backup) come back in.
* **Rationale & Recommendation**: Add a table of at most 12 rows. Each row either says "accepted" or points to an existing section, line or Q number. The table must not create new mitigations. It should also absorb the parity-exceptions list (M13), the definition of "P3" (M19, Comp 1) and the security trade-offs. Replace "P3" at line 357 with a pointer to the table.

### Hashing runs at the moment the alarm fires - 🟡 Major (Stage 5 rated it a Nit)
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 218, 223, 306, 889. Related: 477, 591, 649, 675, 705.
* **Discrepancy Description**: On Android, the sound is resolved when the alarm fires, and a sound only counts as "available" if its SHA-256 matches. If a file's size or modification time has changed, it is hashed right then. That puts G1 ("start within 2 s", line 33) at risk. Together with Critic M11, this makes it a correctness problem, not just extra effort.
* **Rationale & Recommendation**: Drop the hash and the timestamp cache. A valid file is one that exists, is not empty, and has a header that decodes. This also removes the privacy-manifest timestamp entry and makes `masterSha256` (Critic N3) unnecessary.

### The beta cannot trace when iOS alarms fire - 🟡 Major (new)
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 33 and 972.
* **Discrepancy Description**: The iOS app is not running when AlarmKit fires an alarm, so its event log cannot record "fired at". Line 972 relies on that log to trace missed alarms.
* **Rationale & Recommendation**: State that iOS fire timing is checked with manual device test rows and beta reports. Add this limit to the Risks table.

### Spike 0 already has an Android plan; the gaps are wording and decision rows - 🟡 Major (Critic M5, the fix is mostly text)
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 352-361, 553, 565-573.
* **Discrepancy Description**: Lines 565-573 already contain an Android spike plan. What is missing is the "Q1-Q8" wording at line 352, plus decision-table rows for Q5, Q6, the one-time relative schedule, Android loop gaps, and phone-maker Doze behaviour.
* **Rationale & Recommendation**: Fix the wording and add those rows. Add an optional 180 s test file to Spike 0, with a rule for when to adopt it (see C6/C7).

### Two Stage 5 additions should be rejected - 🟡 Major (verdict differs from Stage 5)
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** ZO 6 (background pre-checks) and ZO 9 (Android ringing watchdog). Design lines 106, 265, 290-292, 308, 671.
* **Discrepancy Description**: On iOS, `BGAppRefreshTask` is not guaranteed to run. It also needs a background mode, and line 671 says the app has none. And it would likely not help in a restore, the main way the design says a file gets lost (line 106), because the app has not run on the new phone yet. On Android, imports live in the app's private, device-protected storage (lines 290-292). That leaves little for a pre-check to catch, and it would add wake-ups and night-time notifications. The watchdog targets phone-maker battery killers. Those usually force-stop the app, and a force-stop cancels the watchdog too.
* **Rationale & Recommendation**: Do not add either one. Record the losses as accepted risks. Use `START_REDELIVER_INTENT` for service restarts (see C3).

### The direct-boot gap is a wording mismatch - 🟢 Nit (Critic rated it Major, M7)
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 276-278 and 304, compared with 820-824.
* **Discrepancy Description**: The manifest section already marks all four components `directBootAware`. Only the earlier text disagrees.
* **Rationale & Recommendation**: Edit lines 276-278 to match.

### The event log already exists - 🟢 Nit (Critic rated it Major, M14)
* **Reviewer Lens:** `egm-zoom-out`
* **Affected Scope:** Lines 745-747 and 907-910.
* **Discrepancy Description**: The file plan defines the event log, but the Technical Plan and NFRs do not mention it.
* **Rationale & Recommendation**: Add one line that mentions it in the Technical Plan or the NFRs.

All other findings in the three earlier reports are agreed at their original severity.

---

## Proposed fixes: keep, shrink or drop

| Proposed fix (source) | Call | Why |
|---|---|---|
| Risks & Mitigations section (Critic B1) | Keep, shrink | At most 12 rows, each "accepted" or pointing to something that exists. |
| `nextFireAt` on `Alarm` (ZO 7, Comp 3, Critic M2) | Keep | One field tells "already rang" apart from "set for tomorrow". It also makes `StopAlarmIntent` unnecessary. |
| Reorder the Reconciler steps | Keep | Costs nothing. |
| Abort the pass when the store fails to load (Critic M3) | Keep | Stops step 4 (line 261) from cancelling every alarm. |
| Last-good store backup (Critic M3) | Drop | Writes are already atomic (line 169), and the store is never overwritten while the phone is locked (line 699). |
| Explicit file protection class for `alarms.json` (Critic M3) | Keep | One line at 244-247. |
| iOS `BGAppRefreshTask` pre-check (ZO 6) | Drop | See the Major above. |
| Android pre-check alarm (ZO 6) | Drop | See the Major above. |
| Remove iOS `BlockedAlarmNotifier` (ZO 1) | Keep | With no background work it can never fire. |
| Android ringing watchdog (ZO 9) | Drop | A force-stop cancels it too. |
| Saved ringing record (Critic M10) | Shrink | Use `START_REDELIVER_INTENT` instead. The intent already carries the alarm ID and the scheduled time (lines 868, 873). |
| Retry an unreadable file with increasing delays (ZO 8) | Shrink | Retry once a second until readable or until auto-stop, then start the ramp at the right point. |
| Drop SHA-256 and the timestamp cache (ZO 11) | Keep, raise to Major | See the Major above. |
| `masterSha256` (Critic N3) | Drop | Not needed once the master copy goes. |
| Drop the iOS master copy and mirror (ZO 3) | Keep | |
| 180 s iOS file (IC 2) | Shrink | Spike 0 test only. Adopting it costs about 8.6 MB per sound, about 35 MB in the bundle. |
| Android stem length (ZO 4 / IC 4 / Critic M11) | Shrink | A 29.5 s excerpt in mono 24 kHz WAV (see C4). |
| Gated RMS instead of LUFS (ZO 5) | Drop | Two loudness measures would weaken G4. C4 gives the real saving. |
| Golden import cases (ZO 17) | Keep | Test data only. |
| Automated Android capture harness (Critic M12) | Shrink | One manual `PARITY.md` row that reuses the Spike 0 envelope recording (line 567). |
| One-time iOS alarms on a relative schedule (Critic M4) | Keep | One schedule type. Rescheduling on a time-zone change can't work on iOS. |
| Gate alarm saves on notification permission (Critic M8) | Shrink | Gate saving and keep the HealthCheck warning (line 314). Drop the plan to send the user straight to the alarm screen. |
| Check AlarmKit authorization on every pass (Critic M9) | Keep | If it is missing, show a banner and skip scheduling and cancelling. |
| State-transition table (Critic M16) | Keep | Four or five rows. It also closes Comp 5 and Comp 7. |
| Event log (Critic M14) | Shrink to Nit | It already exists. |
| Success metrics (Critic M15) | Shrink | Only an engineering release gate, because line 64 rules out product metrics. |
| Remove the Android credential-storage migration (ZO 10) | Keep | |
| Drop `alarm_store.schema.json` (ZO 12) | Keep | This also removes the need for Comp 14. |
| Bundled-sound offer after a failed import (Critic M22, Comp 17) | Drop the sentence at line 405 | Deleting it is smaller than designing the offer. |
| Re-check for clashes after a DST shift (Critic N1) | Drop | Rare. Accept the risk. |
| Wait for Spike 0 before custom DST code (ZO 16) | Keep, partly | `nextOccurrence` is needed anyway. Only the gap rule waits for the spike. |

---

## Where the proposed fixes conflict, and how to resolve each

- **C1. iOS background work.** ZO 1 says remove the notifier; ZO 6 says add `BGAppRefreshTask`. **Resolution:** no iOS background work. Remove the notifier and the iOS notification permission, and record Q2 as an accepted risk.
- **C2. Android pre-check (ZO 6) against the cost of night notifications (concepts brief).** **Resolution:** drop the pre-check. Checking at fire time is enough.
- **C3. Android service restart.** ZO 9 wants a watchdog and Critic M10 wants a saved ringing record. Meanwhile, line 308 assumes a restart that nothing performs. **Resolution:** use `START_REDELIVER_INTENT`, with no watchdog and no record. Accept the force-stop risk.
- **C4. Android stem length.** ZO 4 says about 30 s, IC says the full auto-stop length, Critic M11 says 1-2 min of mono or Ogg. **Resolution:** use the same 29.5 s pre-fade loopable excerpt as iOS, in mono 24 kHz 16-bit WAV. The two import pipelines are then identical up to the fade step, the 50 MB / 115 MB size clash goes away, and Ogg isn't needed.
- **C5. Less duplicated audio code (ZO 5) against more parity tests (ZO 17, M12).** **Resolution:** do C4 first, then pin what remains with golden data and one manual capture row.
- **C6/C7. Hashing and the master copy.** ZO 3 and ZO 11 say drop; N3 says add `masterSha256`; IC 2's 180 s file would raise storage. **Resolution:** drop both. A 180 s file, if adopted, only strengthens the case.
- **C8. Writes to the store.** ZO says remove `StopAlarmIntent`, IC wants a dismissal journal, and Critic N4 wants a single serial writer. **Resolution:** remove `StopAlarmIntent` (lines 238, 255, 733-735). `nextFireAt` lets the Reconciler turn off one-time alarms on the next launch, so the store has no second writer, and neither the journal nor N4 is needed. If AlarmKit requires an intent for the Stop button, use one that does nothing.
- **C9. Store schema.** ZO 12 says drop it; Comp 14 says document how each app maps to it. **Resolution:** drop it. Each app tests its own store with save-and-reload tests.
- **C10. Store load failure.** **Resolution:** abort only, with no backup.
- **C11. Success metrics (M15) against Non-Goal line 64.** **Resolution:** an engineering release gate only.
- **C12. Alternative G's offer (M22).** **Resolution:** delete the sentence at line 405.
- **C13. Inline caveats (M18) against the Risks table (B1).** **Resolution:** one sentence in the Overview plus "(Q#)" tags in the Goals. The details live only in the Risks table.
- **C14. DST custom code (ZO 16) against an extra clash check (N1).** **Resolution:** settle the rule after Spike 0, with no extra check.

---

## Smallest set of changes that closes the Blocker and all Majors

1. **Overview, Goals and CUJ 6 (lines 13, 16, 18, 35, 37, 40, 114, 160-162).**
   - Add one sentence: "iOS items tagged (Q#) are pending Spike 0."
   - Tag G2 with Q1, G3 with Q3, G6 with Q2 and CUJ 6 with Q4.
   - Use 29.5 s everywhere and state the hold as file length − 24 s − 1 s (about 4.5 s). **The author needs to confirm this, because earlier decision R3-1 said about 6 s.**
   - Closes M17, M18, Comp 2, Comp 6, N25.
2. **Data model (lines 174-197).**
   - Add `nextFireAt: Instant?`.
   - Replace `blockedAt` with `blockedSoundName: String?`.
   - Remove `Alarm.fadeSpecVersion`, `masterFileName` and `sha256`.
   - Store only imported sounds, and use one notation, `blocked(reason)`.
   - Closes M2, Comp 3, Comp 4, ZO 14, Comp 13, N3, part of M16.
3. **Reconciler (lines 257-264, 312, 739, 881).** New order:
   1. Load the store, and abort on a load or decode error or a newer `schemaVersion`.
   2. Check AlarmKit authorization. If it is missing, show a banner and skip scheduling and cancelling.
   3. Turn off one-time alarms whose `nextFireAt` has passed.
   4. Check the sounds of both armed and blocked alarms.
   5. Block alarms whose sound is missing.
   6. Cancel, then schedule, and record `nextFireAt`.
   7. Retry failed cancels.

   Remove the master re-copy branch, and use the same order on Android. Closes ZO 7, M2, M3, M9, Comp 3, Comp 5.
4. **Remove `StopAlarmIntent` (lines 238, 255, 733-735).** Closes ZO 7 (the second-writer part), N4, N8.
5. **New state-transition table after line 210.** Five rows:
   - armed to userOff
   - armed to blocked
   - blocked to armed, when the user picks a sound, with a same-minute check
   - blocked to armed, when the sound reappears, with user confirmation
   - userOff to armed, from the toggle, with a same-minute check

   Closes M16, Comp 5, Comp 7.
6. **Sound validity check (lines 216-223, 477, 591, 649, 675, 705).** A valid file exists, is not empty, and has a header that decodes. Remove the hash and the cache, and never hash at fire time. Remove the privacy-manifest timestamp entry. Closes ZO 11, the hashing Major, and part of M11.
7. **iOS storage (lines 237, 243-248, 706, 718-719).**
   - Keep one file per import in `Library/Sounds`.
   - Fix the diagram so bundled sounds play from the app bundle.
   - State the protection class for `alarms.json`.

   Closes ZO 3, Comp 12, part of M3.
8. **Remove iOS `BlockedAlarmNotifier` (lines 236-237, 265, 741-743).** Closes ZO 1 and settles ZO 6 for iOS.
9. **One-time iOS alarms use a relative, non-repeating schedule (lines 207, 251, 728).** Closes M4.
10. **Android stems become a 29.5 s pre-fade excerpt in mono 24 kHz WAV (lines 165, 336, 481, 855-856).** Closes ZO 4, part of M11, most of ZO 5.
11. **Android fire path (lines 306, 308, 868, 873, 889-890).**
    - Retry an unreadable file once a second until the alarm auto-stops, starting the ramp at the right point.
    - Use `START_REDELIVER_INTENT`.
    - `AlarmReceiver` ignores IDs that are not armed, and the alarm ID goes in the intent's data URI.

    Closes ZO 8, Comp 8, M10, N2, and settles ZO 9.
12. **Android text (lines 276-278, 297, 313).**
    - Mark all four components `directBootAware`.
    - Use one name for the HealthCheck screen.
    - Saving an alarm requires notification permission.

    Closes M7, Comp 18, M8.
13. **Delete line 840 (the credential-storage migration).** Closes ZO 10.
14. **Spike 0 (lines 352-361, 553).**
    - Change the wording to "Q1-Q8".
    - Add decision rows for Q5, Q6, the one-time relative schedule, Android loop gaps and phone-maker Doze behaviour.
    - Add an optional 180 s test file with a rule for adopting it.

    Closes M5, M6, Comp 9, Comp 10, N7, IC 2.
15. **New `## Risks & Mitigations` section around line 472, at most 12 rows.**
    - Known and possible iOS exceptions.
    - A missing file playing the default sound.
    - Restore and offload.
    - Force-stop and phone-maker kills.
    - A sleeping user who never sees the error.
    - iOS fire time can't be observed.
    - Clashes caused by DST shifts.
    - The AlarmKit same-minute bug.
    - File protection `none` or device-protected storage.
    - Decoding user files with the platform decoders.

    Replace "P3" at line 357 with a pointer to this section. Closes B1, M13, M19, Comp 1, N1, N2, and the iOS-tracing Major.
16. **Problem statement and Rollout (lines 22-24, 486, 972).** Add a two-sentence Android problem paragraph and an engineering release gate. Closes M15.
17. **Tests (lines 341, 612-615, 654, 863).**
    - Each golden import case also expects a trim offset, a loudness value and the first 24 s of the envelope.
    - Drop `gain_table_v1.csv` and test against the JSON table.
    - Add one manual `PARITY.md` row for the Android capture.

    Closes ZO 17, M12, ZO 13.
18. **Drop `alarm_store.schema.json` (lines 540, 595-597, 794, 929).** Closes ZO 12, Comp 14.
19. **Alternatives (lines 369-471).** Give each rejection a one-sentence trade-off with its R-ID, and delete the bundled-sound offer at line 405. Closes M1, M22, Comp 17, N26.
20. **Headings, sources and cleanups.**
    - Make lines 491 and 500 `##` headings.
    - Source or cut lines 69, 374, 445 and 458.
    - Limit line 546 to iOS.
    - Mark the iOS file list as provisional until Spike 0.
    - Move `FadeKit`.
    - Move the prerequisites before Stage 1.
    - Add Android 13 to the device matrix.
    - Reword the −40 dB check at line 657.
    - Mention the event log in the Technical Plan.
    - Delete item 64.
    - Remaining nits: N5, N6, N9-N24, Comp 15/16/19/20.

    Closes M20, M21, N10, ZO 15/18/19/20, M14, Comp 11/15/16/19/20.

**Net effect:** These changes remove the iOS master copy, hashing, the store schema, `StopAlarmIntent`, the iOS notifier, the Android migration and the 10-minute Android stems. They add one field, one state table, one Risks section and a few Spike 0 rows.

*Line numbers come from the reviewer's reading of the unedited document. Recheck them if the design file changes before you apply the fixes.*
