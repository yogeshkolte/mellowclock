# Stage 6: Comprehension Test

*   **Target:** `docs/designs/mellowclock.md` (FeatureRange 1–508, DetailedRange 509–978)
*   **Reviewer:** `egm-comprehension` (no document standard; self-containment test)
*   **Result:** 0 Blockers, 8 Majors, 12 Nits

### What this proposes

MellowClock is a free, alarm-only app with two native codebases: Swift/SwiftUI for iOS 26.1+ and Kotlin/Compose for Android 13+. Every alarm starts 24 dB below peak at the set time and rises to peak over 24 seconds. Alarms can only be dismissed (no snooze), they stop themselves after 3 minutes, and they never vibrate.

On iOS the fade is built into a ~29.5–30 s mono WAV that AlarmKit loops, so the fade restarts each loop. On Android a foreground service plays an un-faded loopable stem and ramps the player's own gain with `VolumeShaper`, then holds at peak.

Both apps read one shared `fade_spec_v1.json` and one sound catalogue. They meet a written parity contract (`PARITY.md`) and import user audio by copying it in and processing it on the device. If a sound file is missing or damaged, no sound plays and an error is shown. A throwaway "Spike 0" app on each platform must answer Q1–Q8 before any app code is written.

### How the existing system works, per this document

There is no existing MellowClock system. The repository holds only planning documents. The "existing system" here is the set of platform facts the design relies on:
- **The iOS Clock app** plays alarms at full volume. Third-party apps could not ring like real alarms until AlarmKit arrived in iOS 26. AlarmKit plays at ringer volume with no volume control, and is reported to loop custom sounds only from 26.1.
- **On Android**, `setAlarmClock()` with `USE_EXACT_ALARM` (granted at install on 13+) gives exact alarms. Direct-boot-aware receivers and device-protected storage allow ringing before first unlock. `VolumeShaper` gives fine-grained player gain.

The document describes all of this clearly.

---

### Findings

**1. Severity: Major**
**Affected Scope:** Spike 0 table, line 357 ("Keep P3 prevention as the main defence")
**Discrepancy Description & Rationale:** "P3 prevention" is not defined anywhere in the document. Nothing is labelled P1–P3. This sentence is the fallback for the G6 missing-file rule on iOS, so a reader cannot tell what the main defence actually is. It might be the Reconciler's mirror re-copy, the blocked banner, or something from an outside document.

**2. Severity: Major**
**Affected Scope:** Overview line 13, G2 line 35, Fade Spec table lines 160–162, Q1/Q5, Spike table line 356
**Discrepancy Description & Rationale:** The iOS file length and the hold time do not add up.
- The Overview and Q1 say "30-second sound file" with "24 seconds rising, then about 6 seconds at full volume".
- The Fade Spec sets `iosFileSeconds` to 29.5, with a 1000 ms end release that "dips toward the floor".
- That leaves about 29.5 − 24 − 1 = 4.5 s at full volume, not ~6 s.

A reader cannot tell which number is authoritative, or whether "about 6 s" in G2 is a testable claim.

**3. Severity: Major**
**Affected Scope:** Data model `Alarm` (lines 174–185); Alarm rules "Next occurrence" (line 202); iOS Reconciler steps 5–6 (lines 262–263); StopAlarmIntent (line 255)
**Discrepancy Description & Rationale:** The Reconciler must "mark past one-time alarms `userOff`", but the `Alarm` record stores only `hour`/`minute` and has no scheduled date or last-fired time. Meanwhile, a one-time alarm whose time has passed today "is set for tomorrow". From the model alone, a reader cannot see how the Reconciler tells apart:
- a one-time 7:00 alarm that already rang this morning (should become `userOff`), and
- one created at 8:00 for tomorrow at 7:00 (should stay armed).

Step 5 ("schedule any armed alarm that AlarmKit does not have") runs before step 6. A fired one-time alarm that AlarmKit has dropped would therefore be rescheduled for tomorrow before step 6 can turn it off. The document also relies on this path whenever StopAlarmIntent does not run in-process, so the gap affects core behaviour.

**4. Severity: Major**
**Affected Scope:** CUJ 4 (line 102), G6 (line 40), G7, SoundLibrary `delete` (line 707), data model
**Discrepancy Description & Rationale:** After "MyTrack" is deleted, each blocked alarm shows a banner naming the sound ("its sound 'MyTrack' was deleted"). The `Alarm` record holds only `soundId` and `blockedReason: deleted`. The document never says whether the `Sound` record (which holds `displayName`) is kept as a tombstone or removed. If it is removed, the banner has no source for the name, and `soundId` points at nothing. A reader cannot tell what the store looks like after deletion.

**5. Severity: Major**
**Affected Scope:** iOS Reconciler step 2 (line 259); AlarmListView (line 755, "Sound available again. Turn alarm on?")
**Discrepancy Description & Rationale:** The Reconciler checks only "each sound used by an armed alarm". Blocked alarms are not armed, so nothing in the described pass would notice that a blocked alarm's sound has come back. Yet the list screen promises a "Sound available again" prompt. The mechanism behind that prompt is not described.

**6. Severity: Major**
**Affected Scope:** Overview line 16, G3; Q3; Spike table line 358
**Discrepancy Description & Rationale:** The Overview and G3 state auto-stop at 3 minutes and no vibration as settled facts for both platforms. Q3 and the Spike table say AlarmKit may support neither, in which case both become iOS exceptions. A reader who reads only the Overview or Goals comes away with a wrong picture of iOS behaviour. The Overview should flag these as pending Spike 0, as it implicitly does for looping.

**7. Severity: Major**
**Affected Scope:** G8 "No two enabled alarms…" (line 46); Same-minute rule (line 208); AlarmListView toggle (lines 752–753)
**Discrepancy Description & Rationale:** The same-minute rule runs only "on save" in the editor. The list screen has an on/off toggle, and blocked alarms can be re-armed. The document does not say whether turning a `userOff` or blocked alarm back on runs the conflict check. If it does not, G8 can be broken without ever opening the editor.

**8. Severity: Major**
**Affected Scope:** G6 (line 40), CUJ 6 (line 114), AlarmService step 1 (line 306), file 56 (line 889)
**Discrepancy Description & Rationale:** G6 says an unreadable-before-first-unlock file "is not treated as missing". At fire time, though, Android retries for 5 s and then "shows the error without changing the alarm state". As far as I can tell, that means no sound plays, which is the same effect the user gets from a missing file. The document should state plainly what the user hears in this case and how it squares with G6 and CUJ 6 ("rings normally"). As written, "not treated as missing" seems to mean only "not blocked".

**9. Severity: Nit**
**Affected Scope:** Spike 0 section line 352 vs Work order line 519 and file 6 line 573
**Discrepancy Description & Rationale:** Line 352 says Spike 0 "answers Q1–Q7", but Q8 (Android `systemExempted`) is also a Spike 0 question, and the Work order says Q1–Q8. File 6 refers to "the Android device rows", but the Spike decision table has only one Android row and no device-related rows.

**10. Severity: Nit**
**Affected Scope:** Spike 0 decision table (lines 354–361) vs Q5, Q6
**Discrepancy Description & Rationale:** Q5 (exact 30.0 s length and accepted formats) gets a partial answer through `iosFileSeconds`. Q6 (do alarms survive an app update, a restore, or Offload Unused Apps) has no row in the decision table. A reader cannot tell what happens if those answers come back negative.

**11. Severity: Nit**
**Affected Scope:** Prerequisites (line 511) vs Work order Stage 1 (line 520) and file 11
**Discrepancy Description & Rationale:** The source recordings are due "before Stage 2". But `spec/stems/*.wav` are prepared from those recordings and rendered by `mellow-render` in Stage 1. The deadline looks one stage too late.

**12. Severity: Nit**
**Affected Scope:** iOS storage (lines 245–246, 259), `masterFileName`, `restoreMirror` (line 706), ImportPipeline step 6
**Discrepancy Description & Rationale:** Imported iOS sounds keep a "master" in Application Support and a "mirror" in `Library/Sounds/`. The term "mirror" first appears in the Detailed plan, and the reason for keeping two copies is never stated. Presumably `Library/Sounds` can lose files where Application Support does not, but the document does not say so. The iOS diagram also says AlarmKit plays `Library/Sounds/<file>.wav`, which contradicts line 246: bundled sounds play from the app bundle.

**13. Severity: Nit**
**Affected Scope:** Data model `Alarm.fadeSpecVersion` (line 183); NFR Data migration (line 487)
**Discrepancy Description & Rationale:** It is clear why a `Sound` carries `fadeSpecVersion`, but not why an `Alarm` does. Its role in migration is not explained.

**14. Severity: Nit**
**Affected Scope:** Data model `state` + `blockedReason` (lines 180–181) vs file 25 (`blocked(reason)` enum) and file 46 (sealed class)
**Discrepancy Description & Rationale:** The shared schema uses two flat fields, while both apps model the state as an associated-value or sealed type. The mapping is probably simple, but the document does not say how either app encodes it to match `alarm_store.schema.json`.

**15. Severity: Nit**
**Affected Scope:** G3 (line 37) vs file 56 step 4 (line 892)
**Discrepancy Description & Rationale:** G3 says the alarm stops "after 3 minutes without dismissal". Android stops "after 3 minutes from the scheduled time", so a late start gives a shorter ring. This may be intentional, since it mirrors the lateness offset on the fade, but it is not stated as a parity decision.

**16. Severity: Nit**
**Affected Scope:** Verification Plan device matrix (lines 968–970) vs minimum Android 13
**Discrepancy Description & Rationale:** Android 13 is the stated minimum, but the matrix tests only Android 14 and current. The document does not explain why the lowest supported version is left out.

**17. Severity: Nit**
**Affected Scope:** Alternative G (line 405) vs CUJ 3 and Import pipeline rejections
**Discrepancy Description & Rationale:** Alternative G says "a bundled sound is offered only when an import fails, at import time". Neither CUJ 3, the Import pipeline, nor ImportProgressView mentions this offer. The "next step" for each rejection is never spelled out in this document either; it is deferred to `PARITY.md`.

**18. Severity: Nit**
**Affected Scope:** Technical Plan "HealthCheck screen" (line 313) and diagram vs file 60
**Discrepancy Description & Rationale:** The Technical Plan describes a HealthCheck screen. The file list has no such screen; the warnings appear in `SettingsScreen`. These should use one name.

**19. Severity: Nit**
**Affected Scope:** File 20, line 657 ("no step larger than -40 dB relative to peak")
**Discrepancy Description & Rationale:** "A step larger than -40 dB" is ambiguous. It probably means the sample-to-sample discontinuity must stay below −40 dBFS relative to peak, but as worded it cannot be tested.

**20. Severity: Nit**
**Affected Scope:** Footer (lines 976–978), Additional Resources line 494, file 64
**Discrepancy Description & Rationale:** "EGM" and "Goldfish review" are not defined for a reader new to the project. File 64 lists this document itself as "(Create)", which reads oddly.

---

**Summary:** There are no Blockers. Every section can be paraphrased, and the design connects end to end. The biggest gaps:
- **Data model:** it cannot tell a past one-time alarm from a future one (finding 3), and it loses the deleted sound's name (finding 4).
- **Undefined term:** "P3" (finding 1).
- **Contradictions:** the iOS file length and hold time disagree (finding 2), and the Overview presents iOS auto-stop and no-vibration as settled while Q3 leaves them open (finding 6).
