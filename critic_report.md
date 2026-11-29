# Goldfish Review Report: Stage 7 Critic Review

**Target:** `/Users/yogeshkolte/Code/mellowclock/docs/designs/mellowclock.md` (lines 1–508)
**Mode:** REVIEW
**Standards:** `egm-design` and `egm-structural` used `resources/document_standards/feature-spec-standard.md`. `egm-style` used its persona's built-in checks, because the plugin ships no separate style standard.
**Background read by every reviewer:** `research_notes.md`, `concepts_brief.md`

## Reviewer Status

| Reviewer | Status | Raw findings |
| --- | --- | --- |
| `egm-design` | completed | 1 Blocker, 14 Major, 7 Nit |
| `egm-structural` | completed | 1 Blocker, 6 Major, 9 Nit |
| `egm-style` | completed | 0 Blocker, 10 Major, 20 Nit |

**After merging duplicates:** 1 🔴 Blocker, 22 🟡 Major, 26 🟢 Nit.

When reviewers gave the same issue different severities, the report uses the highest one. The synthesizer checked these findings against the document text: the Reconciler step order (lines 257–264), the Spike 0 scope (line 352), and the fade numbers (lines 160–162).

---

## 🔴 Blockers

### B1. The required Risks & Mitigations section is missing
* **Reviewers:** `egm-design`, `egm-structural`
* **Lines:** the whole range. The closest material is at 69–76, 313–317, 354–361 and 475–487. The natural place for the new section is around lines 471–473.
* **Problem:** The standard requires the spec to name its failure modes, its security trade-offs and its scale limits, and to say how each is handled. Several risks from the concepts brief were dropped:
  * AlarmKit plays its default sound when a file is missing.
  * After a restore to a new iPhone, alarms show as on but none are scheduled.
  * AlarmKit has reported bugs with alarms in the same minute and with late alarms.
  * An Android force-stop cancels every alarm.
  * Some phone makers kill background apps.
  * A sleeping user never sees the error screen.
  * Differentiation from other apps is weak, and the risk of oversleeping was accepted.

  The security trade-offs are not stated either: weaker file protection at rest (`none` / device-protected storage), and decoding audio files supplied by the user.
* **Fix:** Add a `## Risks & Mitigations` section with one row per risk: trigger, impact, mitigation (or "accepted"), and the Q number or Spike 0 row it links to.

---

## 🟡 Major

### M1. Rejection reasons repeat the decision instead of giving a trade-off
* **Reviewers:** `egm-design`, `egm-structural`, `egm-style`
* **Lines:** 369, 375, 381, 387, 393, 405, 411, 417, 423, 429, 435, 441, 447, 453, 459, 465, 471
* **Problem:** Most rejections say only "Rejected by author" or "Rejected during review", with no reason and no link, which breaks the Alternatives Rule. Lines 423 and 471 give no trade-off at all. The wording of the entries also varies.
* **Fix:** Rewrite each Reason line as one sentence that names the trade-off that decided it. Cite the decision ID from `concepts_brief.md` (for example R2-1 or R3-1), and use one consistent opening.

### M2. The Reconciler re-schedules a one-time alarm that has already rung
* **Reviewers:** `egm-design`
* **Lines:** 202, 255, 262–263; data model 174–185; Android 312
* **Problem:** Step 5 (schedule any armed alarm that AlarmKit does not have) runs before step 6 (mark past one-time alarms `userOff`). Once a one-time alarm fires, AlarmKit drops it. Step 5 then re-schedules it, and line 202 sets it for tomorrow, so it rings again. The model stores no fire time, so "has passed" cannot be worked out reliably. Android has the same gap if the service dies before the alarm is dismissed.
* **Fix:** Add `nextFireAt: Instant` to `Alarm`. On both platforms, run "mark past one-time alarms `userOff`" (checked against `nextFireAt`) before the scheduling step.

### M3. If the store fails to load, the Reconciler cancels every alarm
* **Reviewers:** `egm-design`
* **Lines:** 244, 247, 258, 261
* **Problem:** The store can fail to load: before first unlock, when the file is corrupt, or when it has a newer `schemaVersion`. The store then reads as empty, and step 4 cancels every AlarmKit alarm. The file protection class for `alarms.json` itself is not stated.
* **Fix:** On any load or decode error, abort the pass without cancelling anything. Keep a last-good backup copy, and give `alarms.json` an explicit protection class.

### M4. iOS one-time alarms do not follow time-zone changes
* **Reviewers:** `egm-design`, `egm-style`
* **Lines:** 207, 251
* **Problem:** A fixed (absolute-date) schedule rings at the wrong local time after a time-zone change, until the app is opened again. The claim that AlarmKit schedules are wall-clock based has not been checked.
* **Fix:** Use a relative, non-repeating AlarmKit schedule for one-time alarms, or reschedule on time-zone change. Either way, add a Spike 0 check for it.

### M5. Spike 0 says it answers Q1–Q7 and has no Android test plan
* **Reviewers:** `egm-design`, `egm-structural`, `egm-style`
* **Lines:** 76, 307, 352, 360
* **Problem:** Q8 is tagged Spike 0 and has its own row at line 360, but line 352 says only "Q1–Q7". The Android checks from the brief were dropped: the `VolumeShaper` envelope, the `MediaPlayer` loop gap, overnight Doze and phone-maker app killing, Do Not Disturb, and a revoked full-screen intent.
* **Fix:** Change the text to "Q1–Q8 (Q1–Q7 iOS, Q8 Android)". Add Android questions and Spike 0 rows: loop gap under 20 ms, an overnight Doze test on a Xiaomi or OnePlus phone, and an envelope capture.

### M6. Spike 0 questions Q5 and Q6 have no outcome
* **Reviewers:** `egm-structural`
* **Lines:** 73, 74, 160, 354–361
* **Problem:** Q6 asks whether alarms survive an app update, a restore and "Offload Unused Apps". It has no table row and no stated consequence. Q5's answer appears only as a note in the fade table.
* **Fix:** Add go/no-go rows for Q5 and Q6, each with an action.

### M7. Android components needed before first unlock are not marked direct-boot aware
* **Reviewers:** `egm-design`
* **Lines:** 276–278, 290, 304–306, 311
* **Problem:** Only `AlarmReceiver` is `directBootAware`. `SystemEventReceiver`, `AlarmService` and `AlarmActivity` also need it, so CUJ 6 (phone restarts overnight) fails.
* **Fix:** Mark all four components `directBootAware`. Require every read on the fire path to go through `createDeviceProtectedStorageContext()`.

### M8. With notifications denied, a ringing Android alarm cannot be dismissed
* **Reviewers:** `egm-design`
* **Lines:** 297, 311, 314
* **Problem:** On Android 13 and later, denying notifications hides both the full-screen alarm and the Dismiss button, but the sound still plays. The user has to wait 3 minutes or find the app.
* **Fix:** Block alarm saves, or show a persistent blocking banner, while notifications are denied. If the app is opened while an alarm is ringing, take the user straight to `AlarmActivity`.

### M9. Denied or revoked AlarmKit permission is not handled
* **Reviewers:** `egm-design`
* **Lines:** 250, 257–264
* **Problem:** Permission is requested once. If it is later revoked, scheduling fails silently and alarms still show as armed.
* **Fix:** Check AlarmKit authorization on every Reconciler pass. If it is missing, show a blocking "Alarms can't ring" state with a link to Settings.

### M10. A restarted Android service cannot resume the ramp or the auto-stop
* **Reviewers:** `egm-design`
* **Lines:** 283–284, 308–309
* **Problem:** A sticky restart arrives with a null intent, so the service knows neither the scheduled time nor when ringing started. It cannot resume the fade curve or keep the 3-minute auto-stop.
* **Fix:** Before playback starts, save a ringing record (alarm id, scheduled time, start time) to device-protected storage, and read it back on restart.

### M11. The import size limits conflict with each other and with the 2-second start goal
* **Reviewers:** `egm-design`
* **Lines:** 33, 165, 223, 306, 334–336, 481
* **Problem:** A 10-minute stereo 48 kHz stem is about 115 MB. That breaks the 50 MB limit, and the 200 MB total holds only one such import. Hashing a file that size at fire time, plus the 5-second "unreadable" retry, both break G1's 2-second start. Processing 10 minutes of audio at once also takes too much memory on iOS.
* **Fix:** Limit Android stems to 1–2 minutes of mono 24 kHz audio (or Ogg). Never hash on the fire path. Start playback first and report "unreadable" afterwards. Process imports as a stream.

### M12. The Android parity tests check settings, not real sound output
* **Reviewers:** `egm-design`
* **Lines:** 28, 48, 341
* **Problem:** The test compares `VolumeShaper` control points against the golden table. It never measures what the device actually plays, so the claim that "the first 24 seconds sound the same" is untested.
* **Fix:** Add a device capture test: Android output compared against the iOS golden envelope, within ±1 dB over 0–24 s, with no click at the loop point.

### M13. "Known iOS exceptions" are mentioned but never listed
* **Reviewers:** `egm-structural`
* **Lines:** 48, 70, 71, 256, 357, 358, 361
* **Problem:** The document says several times that a result will be recorded as a known exception in `PARITY.md`. It never lists what must match, what may differ, and what is already a known exception.
* **Fix:** Add a short parity subsection with three lists: "Must match", "May differ" and "Known exception (pending Q#)".

### M14. Without an event log, "it didn't wake me" reports cannot be investigated
* **Reviewers:** `egm-design`
* **Lines:** 221, 475–487
* **Problem:** "Logged" appears once, with no design behind it, so G1 (on time within 2 s) cannot be checked during the beta.
* **Fix:** Specify a local, size-capped event log with reason codes: scheduled, fired (scheduled vs actual time), sound check result, blocked, dismissed. Add an export the user triggers, with no network access.

### M15. No Android problem statement and no success measures
* **Reviewers:** `egm-design`
* **Lines:** 22–24, 64, 486
* **Problem:** The problem statement covers only iOS, yet Android's stock Clock app already ramps the volume. With no metrics, the beta has no pass/fail bar.
* **Fix:** Add a short Android problem paragraph. Add release-gate measures, such as fire-time accuracy and missed-alarm rate in the beta.

### M16. There is no way for an alarm to leave the blocked state
* **Reviewers:** `egm-design`, `egm-structural`
* **Lines:** 41–42, 102, 180–182, 219–220
* **Problem:** The document says how an alarm becomes `blocked`, but not how it returns to `armed`. It also writes the state two ways: `state` + `blockedReason`, and `blocked(absent)`.
* **Fix:** Add a state-transition table:
  * The toggle opens the sound picker.
  * Picking a sound re-arms the alarm after a new same-minute check.
  * If the missing file reappears, ask the user before re-enabling.

  Use one notation for the blocked state throughout.

### M17. The file length and peak-hold time disagree
* **Reviewers:** `egm-style`, `egm-design`, `egm-structural`
* **Lines:** 13, 35, 160–162, 381
* **Problem:** The Overview and G2 describe a "30-second" file with "about 6 seconds" at peak. The spec says 29.5 s, minus a 24 s ramp and a 1 s release, which leaves about 4.5 s.
* **Fix:** Use 29.5 s everywhere and state the hold as "about 4.5 s (file length − 24 s − 1 s)".

### M18. Unverified AlarmKit behaviour is stated as fact
* **Reviewers:** `egm-style`
* **Lines:** 13, 16, 18, 24, 114, 483
* **Problem:** Several claims are stated as fact but are only forum or developer reports, or are still open Spike 0 questions:
  * looping until dismissed (Q1)
  * 3-minute auto-stop and no vibration (Q3)
  * "no alarm sound and an error" (Q2 admits AlarmKit may play its default sound)
  * no volume control
  * "rings normally" after a restart (Q4)
  * "readable before first unlock" (Q4)
* **Fix:** Add the caveat and the question number to each, for example "(iOS: pending Spike 0, Q1)". Attribute the volume claim to "developer reports".

### M19. "P3" is never defined
* **Reviewers:** `egm-structural`, `egm-style`, `egm-design`
* **Lines:** 357
* **Problem:** "Keep P3 prevention as the main defence" uses a label from the brainstorm brief. A reader of this document cannot tell what it means.
* **Fix:** Spell out the prevention rules, or point to the Storage sections and line 485.

### M20. "Future Improvements" and "Additional Resources" are nested under Non-Functional Requirements
* **Reviewers:** `egm-structural`
* **Lines:** 491, 500
* **Problem:** Both headings are H3, so they read as parts of the non-functional requirements.
* **Fix:** Change both headings to `##`.

### M21. Statistics and claims without a source
* **Reviewers:** `egm-style`, `egm-design`, `egm-structural`
* **Lines:** 69, 369, 374, 445, 458, 470
* **Problem:** These have no source: "68% of active devices ran Android 13+", the forum reports, and the claim that FFmpegKit was retired. The 68% figure is in neither background file.
* **Fix:** Link the forum threads listed in `research_notes.md`, and cite the source for the device figure or remove it.

### M22. Alternative G mentions a bundled-sound offer that the design never describes
* **Reviewers:** `egm-style`
* **Lines:** 405; compare with 96 and 319–337
* **Problem:** Alternative G says a bundled sound is offered when an import fails. Neither CUJ 3 nor the import pipeline includes that offer.
* **Fix:** Add the offer to CUJ 3's failure path and to the import Rejections list, or delete the sentence.

---

## 🟢 Nits

| # | Reviewers | Lines | Issue | Suggested fix |
| --- | --- | --- | --- | --- |
| N1 | design | 46, 204, 208 | A daylight-saving shift can move one alarm onto the same minute as another, which hits the reported AlarmKit same-minute bug. | Re-check for clashes after the daylight-saving adjustment. |
| N2 | design | 303–304, 312 | Android cannot list its scheduled alarms, so a leftover OS alarm can fire for a deleted alarm. A request code hashed from the id can also collide with another. | `AlarmReceiver` ignores ids that are not armed; put the alarm id in the intent's data URI. |
| N3 | design | 183, 192–193 | The purpose of `fadeSpecVersion` is not explained, and the iOS master copy has no hash. | Document each field, and add `masterSha256`. |
| N4 | design | 169, 255 | `StopAlarmIntent` and the Reconciler can both write the store at once, so one change can be lost. | Send all store writes through one serial writer. |
| N5 | structural | 233–239, 274–286 | The right-hand borders of the ASCII diagrams are broken. | Widen the boxes, or move AlarmKit and AlarmManager outside them. |
| N6 | structural | 20, 128 | Section names do not match the standard. | Rename them to "Problem Statement" and "Proposed Architecture". |
| N7 | structural | 72–76 | Q4, Q5, Q6 and Q8 do not say what happens if the answer is "no". | Add a one-line consequence to each. |
| N8 | structural | 255 | Whether `StopAlarmIntent` runs in the app's process is an unknown, but it is not listed as an open question. | Add it as Q9, or fold it into Q3. |
| N9 | structural | 120 | CUJ 7's Then clause starts a second scenario. | Move that scenario into the Given clause, or split it into its own CUJ. |
| N10 | structural, style | 494–498 | The claude.ai links may not open for other readers. The Apple and Android references have no URLs. "Goldfish" is internal jargon. | Add the URLs from `research_notes.md`, note who can open the links, and say "reviewer". |
| N11 | structural | 451 | "the sleep apps the author referenced" relies on context outside the document. | Name the type of app, or link to research_notes §1. |
| N12 | style | 22 | "For many people this abrupt start is jarring" has no source, and "offers no control" is vague. | Say exactly what is missing: custom sounds and control over ramp length. |
| N13 | style | 24, 29, 40 | Informal or filler wording: "So a fade…", "curated", "simply". | Use "The fade must therefore…", drop "curated", delete "simply". |
| N14 | style | 48, 49 | The goal titles "Same behaviour where it matters" and "Honest claims" are vague, and G10 touches marketing, which is out of scope. | Rename them to "Cross-platform parity" and "Claim limits", and say which in-app text G10 covers. |
| N15 | style | 47, 75, 205 | The repeated-hour rule is worded three different ways. | Use "the earlier of the two instants" everywhere. |
| N16 | style | 70 | It is unclear what "This" refers to. | "If so, G6 becomes a known iOS exception." |
| N17 | style | 96 | CUJ 3's failure text is vaguer than the Rejections list and leaves out the size limits. | Match the wording at lines 331–335, or point to it. |
| N18 | style | 108 | CUJ 5 does not give the error banner text. | Give the wording, for example "its sound 'X' can't be found." |
| N19 | style | 169, 440–441 | "a database adds nothing" is absolute, and the argument is repeated in Alternative M. | Say "is not needed", and keep the reasoning only in Alternative M. |
| N20 | style | 204 | "most date libraries" generalises from one example. | "Common date libraries do not do this by default; for example…" |
| N21 | style | 46, 124, 208 | "enabled" and "armed" are both used for the same state. | Use `armed` throughout, or define "enabled" once. |
| N22 | style | 386, 391, 397, 434 | Subjective phrases: "simple to write", "No extra cost", "the easy parts". | Replace each with a concrete effect. |
| N23 | style | 421 | "every major competitor has one" goes beyond what the research shows. | Name the competitors that have one. |
| N24 | style | 480, 486 | "a few MB" and "review takes time" cannot be measured. | Give the total size in MB and the expected review lead time. |
| N25 | style | 13, 160 | Readers will take "30-second" as exact (see M17). | Fixed by M17. |
| N26 | style | 441, 459, 465, 471 | Rejection entries start in different ways (see M1). | Fixed by M1. |
