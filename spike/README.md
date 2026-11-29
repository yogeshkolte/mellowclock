# Spike 0: device test

Spike 0 is the go/no-go test that runs before any MellowClock app code. Two throwaway apps check what the design assumes about iOS AlarmKit and Android alarms. Write every result in [RESULTS.md](RESULTS.md). The questions Q1–Q8 are defined in [the design doc](../docs/designs/mellowclock.md) (Open Questions and the Spike 0 section).

## What you need

*   **iPhone** on iOS 26.1 or later, with an Apple developer account for signing. A second iPhone is needed for the restore test (Q6). The iOS Simulator is not enough: it reports AlarmKit authorization as `denied`.
*   **Android phones** on Android 13 or later: a Pixel, a Samsung, and a Xiaomi or OnePlus. At least one should be on Android 14 or later, for Q8.
*   A second phone or a laptop to record audio for the loop-seam and volume checks. Any voice-recorder app works.

## Contents

| Path | What it is |
| :-- | :-- |
| `tools/make_test_sounds.py` | Makes the test clips. Run `python3 -I spike/tools/make_test_sounds.py`. Needs numpy; CAF output needs macOS. |
| `sounds/` | Test clips. `fade_*` are iOS clips with the fade built in (29, 29.5, 30, 31 and 180 s; WAV and CAF). `flat_29_5s.wav` is the Android clip, with no fade in the file. Every clip starts with a short click, so each loop restart is audible. |
| `ios/AlarmKitSpike/` | iOS test app (SwiftUI, AlarmKit). |
| `android/AlarmSpike/` | Android test app (Kotlin, plain Views). |

## Build and install

**iOS**

```bash
cd spike/ios/AlarmKitSpike && xcodegen generate && open AlarmKitSpike.xcodeproj
```

In Xcode, select the AlarmKitSpike target, choose your team under Signing & Capabilities, pick your iPhone and press Run. In the app, tap **Request authorization** and allow alarms.

**Android**

```bash
cd spike/android/AlarmSpike && ./gradlew installDebug
```

This needs `local.properties` with `sdk.dir=...`, or `ANDROID_HOME` set. Allow notifications when the app asks.

## iOS tests

The log at the bottom of the app records times and AlarmKit state changes. It is also saved to `Documents/spike_log.txt`; share it with **Share log file**. Before each test, put the phone on silent and turn Focus on: the alarm must ring anyway.

| Q | Steps | What to record |
| :-- | :-- | :-- |
| Q1 | Choose `fade_29_5s.wav`, Copy = Bundle root, tap **Ring at next minute**, lock the phone. Let it ring for 2 minutes. | Does it loop? A click every 29.5 s means yes. Does it stop after one play? Does the fade restart on each loop? |
| Q5 | Repeat Q1 with `fade_29s`, `fade_30s` and `fade_31s` (WAV), then the `.caf` files. | Which lengths and formats play in full, which get cut short, which fall back to the default sound. |
| Q5 (optional) | Repeat Q1 with `fade_180s.wav`. | Does it play all 180 s without looping early? |
| Location | Choose Copy = Library/Sounds and ring. Library copies are named `lib_<file>` and exist nowhere else. | Does AlarmKit play a sound from Library/Sounds? Imported sounds depend on this. |
| Q2 | Copy = Library/Sounds. Before each alarm, apply one of **Delete**, **Make empty**, **Corrupt** or **Replace with fade_29s** to the chosen file. Tap **Reset all Library/Sounds copies** between runs. | For each: silence, the system default sound, or the old sound? Replace should play the 29 s clip. |
| Q3 | Already answered from the SDK; see RESULTS.md. Confirm on the device: let an alarm ring past 3 minutes, and feel for vibration. | Does it stop by itself? Does it vibrate, and can that be turned off? |
| Q4 | Set protection to `completeUntilFirstUserAuthentication`. Schedule an alarm 3 minutes ahead at **Schedule at this time**, using a Library/Sounds file. Restart the phone and **do not unlock it**. Then repeat with protection `none`. | Does it ring before first unlock? With which sound? |
| Q6 | Schedule a weekly alarm. (a) Rebuild and Run from Xcode over the installed app (an update). (b) Settings → General → iPhone Storage → AlarmKit Spike → Offload App, then reinstall. (c) Back up, then restore to a second iPhone. After each, open the app and look at the Scheduled list. | Is the alarm still listed and does it still ring? |
| Q7 time zone | Schedule a one-time alarm 5 minutes ahead. Settings → General → Date & Time → turn off Set Automatically, then change the time zone. | Does it ring at the same clock time in the new zone? |
| Q7 DST gap | Set the time zone to New York and the date to the second Sunday of March, 01:55. Schedule an alarm at 02:30, which doesn't exist that night. | The time it rings (expected 03:00, the first valid minute after the gap). |
| Q7 DST overlap | Set the date to the first Sunday of November, 00:55, New York. Schedule an alarm at 01:30, which happens twice that night. | Does it ring at the first 01:30 (expected), the second, or both? |

## Android tests

The status lines at the top show notification, full-screen intent and Do Not Disturb permissions. The log is saved in device-protected storage, so it survives a reboot; share it with **Share log**. Fire times are logged as "late by N ms".

| Test | Steps | What to record |
| :-- | :-- | :-- |
| Q8 | On Android 14+: **Ring in 1 minute** with FGS type `systemExempted`. Then **Toggle FGS type** and repeat with `mediaPlayback`. | The log line `Q8: startForeground type=... OK` or `FAILED`. Whether Play accepts the type is checked when the real app is uploaded. |
| Fade and volume | **Ring in 1 minute** and record the phone's sound at alarm volume step 1, step 4 and max. | Does the level rise smoothly over 24 s from quiet? Keep the recordings for the parity check. |
| Loop seam | Let an alarm ring past 30 s and record the moment it loops. **Toggle player** to ExoPlayer and repeat. | Silence at the loop point in each player. A gap over 20 ms means switching to ExoPlayer. |
| Before first unlock | **Ring in 3 minutes**, restart the phone right away, and don't unlock it. | Does it ring and show the alarm screen over the lock screen? |
| Full-screen intent | **Full-screen intent settings** → turn it off, then ring with the phone locked. Turn it back on. | With it off: is the notification with its Dismiss button enough? |
| Notifications denied | **Notification settings** → turn them off, then ring. | Does it play? Is there any way to dismiss it? |
| Missing sound | **Delete sound file**, then ring. Then **Restore sound file**. | No sound should play; the log should say "sound missing". |
| Doze | **Ring in 8 hours** at night. Leave the phone still, unplugged, screen off. Do this on the Pixel, the Samsung and the Xiaomi or OnePlus. | "late by N ms" in the log. Over 1 s late on Xiaomi or OnePlus means adding a battery warning (Risks row 6). |
| Auto-stop | Let any alarm ring without dismissing it. | The log should say "auto-stopped" 3 minutes after the scheduled time. |
