# MellowClock parity contract

Both apps must behave as this file says. Each row has a test ID that appears in both apps' test suites (automated rows) or in the device checklist below (manual rows). Every number comes from `fade_spec_v1.json`. Full design: [docs/designs/mellowclock.md](../docs/designs/mellowclock.md).

**v1.0 scope:** rows marked (v1.1) cover importing sounds, which is deferred to v1.1 (decision D3). v1.0 must pass every other row.

**Kinds:** **Match**: both apps behave the same. **May differ**: the platforms differ on purpose. **iOS exception**: an AlarmKit limit, pending or confirmed by Spike 0.

## Contract

| ID | Property | Kind | Rule | How it's tested |
| :-- | :-- | :-- | :-- | :-- |
| PAR-01 | Bundled sound list | Match | IDs `melody`, `strings`, `ambient`, `kalimba`, `keys`, `marimba`, `guitar`, with display names from `sound_catalog.json`. | Both apps load the catalog copy; unit test compares IDs and names. |
| PAR-02 | Start time (G1) | Match | The sound starts within 2 s of the alarm time. | Manual: alarm screen or sound start against a reference clock. |
| PAR-03 | Fade curve (G2) | Match | Linear in dB from −24 dB to 0 dB over 24 s. iOS: rendered file within ±1 dB per 1 s window of `golden/envelope_<id>_v1.csv`. Android: `FadeShaper.volumeAt` within ±0.5 dB of `golden/fade_gain_v1.csv`. | `RenderedStemTests` (FadeKit); `FadeShaperTest` (Android); manual Android recording within ±1 dB per second. |
| PAR-04 | After the ramp | May differ | iOS: about 4.5 s at peak, a 1 s dip, then the 29.5 s file loops and the fade restarts (decision D1). Android: holds at full volume. | Manual listening check. |
| PAR-05 | Loudness | Match | −16 LUFS integrated, true peak ≤ −1 dBTP. | FadeKit `normaliseHitsTargetAndCeiling`; golden import cases. |
| PAR-06 | Dismiss only | Match | One dismiss action. No snooze. | UI tests; manual. |
| PAR-07 | Auto-stop | iOS exception (Q3) | Android stops 3 min after the scheduled time. The AlarmKit SDK has no auto-stop option. | `AlarmServiceTest`; Spike 0 Q3 device check. |
| PAR-08 | No vibration | iOS exception (Q3) | Android: the channel has vibration off. iOS: whatever the system does (no SDK option). | Manual. |
| PAR-09 | Alarm rules | Match | Next occurrence, DST gap (first valid minute) and overlap (earlier instant), time-zone change keeps clock time, same-minute rule, 50-alarm limit, one-time alarms turn off after ringing. | `AlarmRulesTest` on both apps, same cases; Spike 0 Q7. |
| PAR-10 | Store encoding | Match | Decoding then re-encoding `golden/alarm_store_v1.json` gives identical bytes (rules below). | `AlarmStoreTest` on both apps. |
| PAR-11 | Import pipeline (v1.1) | Match | The 12 steps in the design, in order, with the numbers from the spec. | Every case in `golden/import_cases/` on both apps. |
| PAR-12 | Import rejections (v1.1) | Match | One `ImportRejection` code per failure, with the messages below. | Golden import cases; UI test for the message text. |
| PAR-13 | Missing-file rule (G6) | Match | No sound plays; the alarm becomes `blocked` with the reason; the error names the alarm and the sound. | Reconciler tests; Android `AlarmServiceTest`; manual. |
| PAR-14 | Missing file while closed (v1.1) | iOS exception (Q2) | Android checks at ring time. iOS finds it on the next app open (decision D2); what AlarmKit plays is Q2. | Spike 0 Q2. |
| PAR-15 | Accepted import formats (v1.1) | Match | MP3, AAC/M4A, WAV, AIFF, FLAC. | Golden import cases. |

## Store encoding rules (PAR-10)

These are the exact bytes `alarms.json` must have. Both apps hand-write their encoders.

*   UTF-8, no byte-order mark, LF line endings, one trailing newline.
*   Two-space indentation. `"key": value` with one space after the colon.
*   Top-level keys in this order: `schemaVersion`, `alarms`, `sounds`.
*   Alarm keys in this order: `id`, `hour`, `minute`, `repeatDays`, `label`, `soundId`, `state`, `blockedReason`, `blockedSoundName`, `nextFireAt`, `createdAt`, `updatedAt`. Every key is always present; absent values are `null`.
*   Sound keys in this order: `id`, `displayName`, `fileName`, `durationMs`, `createdAt`.
*   `repeatDays` is written on one line: `["mon", "tue"]`, with one space after each comma, `[]` when empty, days in order `mon` … `sun`.
*   Every other array and object is written one element per line. Empty `alarms` or `sounds` is `[]`.
*   Strings: escape only `"`, `\` and control characters (`\n`, `\t`, others as `\u00XX`). Non-ASCII is written as UTF-8, not `\u` escapes. `/` is not escaped.
*   UUIDs in lower case. Timestamps as `YYYY-MM-DDTHH:MM:SSZ` in UTC, no fractional seconds.
*   Alarms and sounds keep their stored order (creation order).

## Messages (exact text)

| Where | Text |
| :-- | :-- |
| Alarm list, no AlarmKit permission (iOS) | Alarms can't ring: allow alarms for MellowClock in Settings |
| Alarm list, scheduling failed | `<label>` alarm could not be set. MellowClock will try again. |
| Alarm card, blocked, absent or invalid | Off: sound '`<name>`' can't be found. |
| Alarm card, blocked, deleted | Off: sound '`<name>`' was deleted. |
| Banner, blocked, absent or invalid | `<label>` alarm is off: its sound '`<name>`' can't be found. Choose another sound. |
| Banner, blocked, deleted | `<label>` alarm is off: its sound '`<name>`' was deleted. Choose another sound. |
| Prompt, sound back | Sound available again. Turn alarm on? |
| Delete sound confirmation | This sound is used by `<n>` alarms. They will be turned off. |
| Alarm limit | You can have up to 50 alarms. |
| Android, saving without notification permission | MellowClock needs notifications to show the alarm and its Dismiss button |
| Android ringing screen | Stops by itself at `<time>` |
| iOS permission prompt | MellowClock uses alarms to wake you at the time you set. |
| `tooLarge` | This file is larger than 50 MB. Choose a shorter file. |
| `capReached` | Your sounds use 200 MB. Delete a sound to import another. |
| `unreadable` | This file can't be read. Try an MP3, M4A, WAV, AIFF or FLAC file. |
| `drm` | This file is copy-protected and can't be used. |
| `silent` | This file is silent. |
| `tooShort` | This file has less than 3 seconds of sound. |
| `verifyFailed` | This file couldn't be converted. Try another file. |

When an alarm has no label, `<label>` is "Alarm".

## Manual device checklist

| ID | Device | OS | Date | Result |
| :-- | :-- | :-- | :-- | :-- |
| PAR-02 | | | | |
| PAR-03 (Android recording) | | | | |
| PAR-04 | | | | |
| PAR-06 | | | | |
| PAR-07 | | | | |
| PAR-08 | | | | |
| PAR-13 | | | | |
