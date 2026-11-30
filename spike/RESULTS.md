# Spike 0 results

**v1.0 scope (decision D3, 2026-11-30):** importing sounds is deferred to v1.1, so the rows that only matter for imported files are marked deferred.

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
| Q1 loops a 29.5 s file until dismissed | iPhone 16 Pro, iOS 27.2.1 | 2026-11-30: alarms went to `alerting` 9–132 ms after the set time. Listening for 2 minutes: the sound starts quiet and rises over about 24 s, a click marks each loop about every 30 s, the fade restarts from quiet each loop, and it keeps going until Stop. | None: the iOS design works as planned (decision R2-1). | Done |
| Q2 missing file: delete | | | Only needed for imported sounds. | Deferred to v1.1 (D3) |
| Q2 empty file | | | Only needed for imported sounds. | Deferred to v1.1 (D3) |
| Q2 corrupt file | | | Only needed for imported sounds. | Deferred to v1.1 (D3) |
| Q2 replaced file | | | Only needed for imported sounds. | Deferred to v1.1 (D3) |
| Q3 auto-stop / vibration (device check) | iPhone 16 Pro, iOS 27.2.1 | 2026-11-30: no auto-stop seen (still ringing after 2 minutes, stopped only by Stop) and the phone vibrates. Matches the SDK, which has no option for either. | Known iOS exceptions for G3: PARITY rows PAR-07 and PAR-08, Risks row 4. Optional: let one ring for 5+ minutes to see whether the system stops it by itself. | Done |
| Q4 before first unlock, `completeUntilFirstUserAuthentication` | | | Only needed for imported sounds. | Deferred to v1.1 (D3) |
| Q4 before first unlock, `none` | | | Only needed for imported sounds. | Deferred to v1.1 (D3) |
| Q4 v1.0: bundled-sound alarm rings before first unlock | iPhone 16 Pro, iOS 27.2.1 | 2026-11-30: one-time alarm for 17:24 with `fade_29_5s.wav` from the app bundle, set at 17:18; phone restarted and left locked; it rang before the first unlock. | None for v1.0: bundled sounds need no file-protection change. Note: the spike's "Schedule at this time" button left nothing in the log on two tries; a 6-minute button was added and the tap is now logged. Watch for the same in Stage 2 UI tests. | Done |
| Q5 29 s / 29.5 s / 30 s / 31 s, WAV | iPhone 16 Pro, iOS 27.2.1 | 29.5 s WAV plays in full and loops (see Q1). Other lengths not tried. | None: v1.0 ships 29.5 s WAV. Other lengths are optional. | Done for v1.0 |
| Q5 same lengths, CAF |  |  | Not needed: v1.0 ships WAV. | Optional |
| Sound from Library/Sounds plays | | | Only needed for imported sounds. | Deferred to v1.1 (D3) |
| Several alarms at the same minute | iPhone 16 Pro, iOS 27.2.1 | 2026-11-30: six one-time alarms set for the same minute all went to `alerting` within 0.12 s of each other. | None for the app: the same-minute rule prevents this. Noted only. | Done |
| Q6 survives app update | iPhone 16 Pro, iOS 27.2.1 | 2026-11-30: one-time alarm set for 17:31; app reinstalled over itself with `devicectl` at 17:25:55 and not opened; it rang at 17:31. | None: unlike Android, AlarmKit keeps alarms across an app update, so iOS needs no reschedule on update. | Done |
| Q6 survives offload and reinstall | iPhone 16 Pro, iOS 27.2.1 | 2026-11-30: 6-minute one-time alarm with `fade_29_5s.wav` from the bundle; app offloaded in Settings → iPhone Storage and not reopened; it rang at the set time with the fade sound (not a system sound). App reinstalled with `devicectl` afterwards. | None: offloading keeps both the alarm and its bundled sound. | Done |
| Q6 survives restore to a new iPhone | | | | Open |
| Q7 time-zone change, one-time alarm | iPhone 16 Pro, iOS 27.2.1 | 2026-11-30: 6-minute one-time alarm set in New York time; time zone switched by hand to Chicago (clock 1 h back); no ring after 7 min, so the alarm did not stay on the absolute instant. Not waited for the Chicago clock time (1 h later); zone set back to automatic. | None: matches the design (alarm keeps its clock time). The ring at the new local clock time was not observed, so cover it in the Stage 2 manual checklist. | Partial |
| Q7 DST gap (02:30 on spring-forward night) | | | | Open |
| Q7 DST overlap (01:30 on fall-back night) | | | | Open |
| Optional: 180 s file plays fully | | | | Open |

## Android (needs phones on 13+)

| Row | Device / Android | Result | Action | Status |
| :-- | :-- | :-- | :-- | :-- |
| Q8 `systemExempted` on 14+ | Galaxy F17 (SM-E176B), Android 17 / API 37 | 2026-11-30: `startForeground(..., SYSTEM_EXEMPTED)` OK; service ran as type `0x400`. Alarms fired 31–42 ms late. | Keep `systemExempted`. Play acceptance checked at upload. | Done |
| Q8 `mediaPlayback` fallback works | | | | Open |
| Fade recorded at volume steps 1, 4, max | Galaxy F17, Android 17 | 2026-11-30: by ear at the phone's current alarm volume, starts quiet and rises smoothly over about 24 s. Recordings at steps 1, 4 and max not made. | Recordings are for the parity check (PAR-03) before release. | Partial |
| Loop seam: `MediaPlayer` | Galaxy F17, Android 17 | 2026-11-30: loops; by ear there is a small gap at the loop point. | Switch to ExoPlayer. | Done |
| Loop seam: ExoPlayer | Galaxy F17, Android 17 | 2026-11-30: smoother than `MediaPlayer` by ear. | Design changed: Android plays with Media3 `ExoPlayer` and steps the volume every 50 ms (no `VolumeShaper`). | Done |
| Fires before first unlock | Galaxy F17, Android 17 | 2026-11-30: alarm set for 17:01:54, phone restarted at 16:58:56 and left locked; it rang before unlock. Log: `LOCKED_BOOT_COMPLETED` at 17:01:05 re-armed the alarm, it fired 28 ms late, played, and showed the alarm screen; auto-stop at 17:04:54. Samsung turns USB data off until first unlock. | None: the direct-boot plan works. Note for Stage 2: the spike's alarm screen stayed open after auto-stop; the real `AlarmActivity` must close when `AlarmService` stops. | Done |
| Alarm screen over the lock screen | Galaxy F17, Android 17 | 2026-11-30: screen off and locked; at the alarm time the phone woke and `AlarmActivity` showed over the lock screen 0.47 s after the alarm time, in silent mode. Dismiss stopped sound and service. | None. | Done |
| App update cancels pending alarms | Galaxy F17, Android 17 | 2026-11-30: an alarm set at 16:55:41 was gone after an app reinstall at 16:55:52. | Confirms the design's `MY_PACKAGE_REPLACED` reschedule is required. | Done |
| Full-screen intent revoked | Galaxy F17, Android 17 | 2026-11-30: `USE_FULL_SCREEN_INTENT` set to deny; alarm fired 396 ms late and played (fade normal). No alarm screen; the notification was flagged `FSI_REQUESTED_BUT_DENIED` and sat in the shade with no heads-up pop-up, so only the status-bar icon showed. Expanding it showed Dismiss, which stopped sound and service. | Matches the design (Dismiss in the notification; Settings warning when `canUseFullScreenIntent()` is false). The alarm is easy to miss visually, so the warning matters. | Done |
| Notifications denied | Galaxy F17, Android 17 | 2026-11-30: `POST_NOTIFICATIONS` revoked after the alarm was set; alarm fired 43 ms late, `startForeground` still OK and the sound played. Nothing on screen: no alarm screen, no notification, no Dismiss. The only ways to stop it were opening the app, force-stopping it, or waiting for the 3-minute auto-stop. | Design already blocks saving without the permission and warns in Settings, but the user can revoke it later. Stage 2: when `AlarmService` is playing, `MainActivity` must show a Dismiss button on open, and the alarm list should warn on every open while notifications are off. | Done |
| Missing sound plays nothing |  |  | Bundled sounds can't go missing in v1.0. | Deferred to v1.1 (D3) |
| Auto-stop at scheduled + 3 min | Galaxy F17, Android 17 | 2026-11-30: stopped at 16:50:00.001 for a 16:47:00 alarm. | None. | Done |
| Doze 8 h: Pixel | | | | Open |
| Doze 8 h: Samsung | Galaxy F17, Android 17 | 2026-11-30: forced deep Doze over adb (`dumpsys deviceidle force-idle`, battery unplugged, screen off); alarm set 60 s ahead fired 30 ms late, foreground service started and sound played. Real overnight run not done. | Forced Doze passes. A real 8 h overnight run (Samsung app standby and battery rules) is still worth one check before release. | Partial |
| Doze 8 h: Xiaomi or OnePlus | | | | Open |

## Decision

| Date | Go / no-go | By | Notes |
| :-- | :-- | :-- | :-- |
| 2026-11-30 | Go | Yogesh | iPhone 16 Pro (iOS 27.2.1) and Galaxy F17 (Android 17) passed every v1.0 blocker. Design changes from the spike: Android plays with ExoPlayer and steps the volume; the Android app shows Dismiss when opened while ringing. Open, not blocking: DST gap/overlap, restore to a new iPhone, `mediaPlayback` fallback, Doze on other brands, PAR-03 volume-step recordings before release. |
