# Spike 0 results

One row per Spike 0 table row in [the design doc](../docs/designs/mellowclock.md#spike-0-go-no-go-before-app-code). Fill in device, OS, result and action as each test is run. The test steps are in [README.md](README.md).

Status key: **Open** = not run yet. **Partial** = some evidence, device run still needed. **Done** = answered.

## Found before device runs (2026-11-29)

These come from the iOS 27.2 SDK interface for AlarmKit and from running the Android spike on an API 36 emulator. A real device run still has to confirm each one.

| Item | Evidence | Finding | Action |
| :-- | :-- | :-- | :-- |
| Q3 (iOS auto-stop, vibration) | `AlarmManager.AlarmConfiguration` init and `.alarm(...)` in the SDK | No parameter for an auto-stop time or for vibration. On iOS 26.1+ `Alert(title:secondaryButton:secondaryButtonBehavior:)` replaces the `stopButton` initializer, which is deprecated: the system draws Stop itself. | Expect known iOS exceptions for G3: no 3-minute auto-stop, and vibration as the system sets it (Risks row 4). Confirm on device. Update file 30 (`AlarmScheduler`): the alert uses the 26.1 initializer with no stop button. |
| iOS Simulator | AlarmKitSpike in the iPhone 18 Pro simulator (iOS 27.2) | `requestAuthorization()` returns `denied` straight away. | AlarmKit can only be tested on a real iPhone. The design's CI and unit tests must use the `AlarmScheduling` fake (file 30), which the design already plans. |
| Android `VolumeShaper` points | API 36 emulator crash: `IllegalArgumentException: array length must be no larger than 16` | `VolumeShaper.Configuration` accepts at most 16 curve points. The design's 49-point table can't be passed to it directly. | Android uses 16 points, one every 1.6 s, each exact in dB, with linear interpolation between them (within 0.1 dB of the curve). Design change: `FadeShaper` (Android) samples the Fade Spec curve at 16 points; the 49-point `table` stays for iOS rendering and tests. |
| Q8 (`systemExempted`) | API 36 emulator, app holding `USE_EXACT_ALARM` | `startForeground(..., FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)` succeeded. The service ran as foreground type `0x400`. | Partial: confirm on an Android 14+ phone. Whether Play accepts it is only known at upload. |
| Android ring path | API 36 emulator | `setAlarmClock` → receiver fired 14–15 ms after the scheduled time → foreground service → looping `MediaPlayer` with `USAGE_ALARM` and `VolumeShaper` playing. | The basic path works. Device rows below are still open. |

## iOS (needs an iPhone on 26.1+)

| Row | Device / iOS | Result | Action | Status |
| :-- | :-- | :-- | :-- | :-- |
| Q1 loops a 29.5 s file until dismissed | | | | Open |
| Q2 missing file: delete | | | | Open |
| Q2 empty file | | | | Open |
| Q2 corrupt file | | | | Open |
| Q2 replaced file | | | | Open |
| Q3 auto-stop / vibration (device check) | | | | Partial |
| Q4 before first unlock, `completeUntilFirstUserAuthentication` | | | | Open |
| Q4 before first unlock, `none` | | | | Open |
| Q5 29 s / 29.5 s / 30 s / 31 s, WAV | | | | Open |
| Q5 same lengths, CAF | | | | Open |
| Sound from Library/Sounds plays | | | | Open |
| Q6 survives app update | | | | Open |
| Q6 survives offload and reinstall | | | | Open |
| Q6 survives restore to a new iPhone | | | | Open |
| Q7 time-zone change, one-time alarm | | | | Open |
| Q7 DST gap (02:30 on spring-forward night) | | | | Open |
| Q7 DST overlap (01:30 on fall-back night) | | | | Open |
| Optional: 180 s file plays fully | | | | Open |

## Android (needs phones on 13+)

| Row | Device / Android | Result | Action | Status |
| :-- | :-- | :-- | :-- | :-- |
| Q8 `systemExempted` on 14+ | | | | Partial |
| Q8 `mediaPlayback` fallback works | | | | Open |
| Fade recorded at volume steps 1, 4, max | | | | Open |
| Loop seam: `MediaPlayer` | | | | Open |
| Loop seam: ExoPlayer | | | | Open |
| Fires before first unlock | | | | Open |
| Full-screen intent revoked | | | | Open |
| Notifications denied | | | | Open |
| Missing sound plays nothing | | | | Open |
| Auto-stop at scheduled + 3 min | | | | Open |
| Doze 8 h: Pixel | | | | Open |
| Doze 8 h: Samsung | | | | Open |
| Doze 8 h: Xiaomi or OnePlus | | | | Open |

## Decision

| Date | Go / no-go | By | Notes |
| :-- | :-- | :-- | :-- |
| | | | |
