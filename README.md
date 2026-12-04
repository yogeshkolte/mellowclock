# MellowClock

A free alarm clock for iOS and Android that wakes you gently. At the alarm time the sound starts quiet (−24 dB) and rises to full volume over 24 seconds. Seven bundled music sounds: Music box, Cello and harp, Ambient calm, Kalimba, Soft keys, Strings and marimba, and Guitar and ocarina. Importing your own sounds comes in v1.1.

There are two native apps, SwiftUI on iOS 26.1+ and Kotlin with Jetpack Compose on Android 13+, built from one shared spec. The design is in [docs/designs/mellowclock.md](docs/designs/mellowclock.md).

## Status

| Stage | State |
| :-- | :-- |
| 0. Spike 0 (device test) | Done: Go. See [spike/RESULTS.md](spike/RESULTS.md). |
| 1. Shared spec and renderer | Built and tested. The bundled sounds are synthetic placeholders until the four source recordings arrive ([spec/SOUND_SOURCES.md](spec/SOUND_SOURCES.md)). |
| 2. Core alarm apps | Both apps built with unit tests; device testing and 5 real nights per platform still to do. |

## Layout

| Path | What it is |
| :-- | :-- |
| `docs/designs/` | The design document. |
| `spec/` | The shared contract both apps follow: `fade_spec_v1.json` (every fade and import number), `sound_catalog.json`, `PARITY.md`, `golden/` test data, `stems/` source audio. |
| `tools/golden/make_golden.py` | Computes `spec/golden/` from the formula alone. Python standard library only. |
| `tools/renderer/` | Swift package: `FadeKit` (fade, import processing, WAV I/O; the iOS app uses it from v1.1, with import) and `mellow-render` (turns stems into iOS alarm files). |
| `tools/check_shipped_sounds.sh` | CI check that no shipped sound file has been removed. |
| `tools/placeholder/` | Makes the placeholder stems used until the real recordings arrive. |
| `tools/icon/` | Draws the app icon. |
| `spike/` | Spike 0 test apps and results. Kept as a record. |
| `ios/` | The iOS app. `project.yml` generates `MellowClock.xcodeproj` with XcodeGen. |
| `android/` | The Android app. |

## Common tasks

Regenerate the golden test data after changing `spec/fade_spec_v1.json` or adding a stem:

```bash
python3 -I tools/golden/make_golden.py
```

Check the golden data is current (CI runs this):

```bash
python3 -I tools/golden/make_golden.py --check
```

Run the FadeKit tests. These include every golden import case on both platforms:

```bash
swift test --package-path tools/renderer
```

Render the bundled iOS sounds from `spec/stems/` (this also writes `iosSha256` into the catalog):

```bash
swift run -c release --package-path tools/renderer mellow-render --out ios/MellowClock/Resources/Sounds
```

Add `--check` to compare against the committed files without writing anything.

Build and test the iOS app (after editing `ios/project.yml`, run `xcodegen` in `ios/` first):

```bash
xcodebuild test -project ios/MellowClock.xcodeproj -scheme MellowClock -destination 'platform=iOS Simulator,name=iPhone 18 Pro'
```

Build, lint and test the Android app, with the 90% coverage gate:

```bash
cd android && ./gradlew assembleDebug lint testDebugUnitTest koverVerify
```

The Android alarm flow test needs an emulator or phone, and sets real alarms:

```bash
cd android && ./gradlew connectedDebugAndroidTest
```

## Adding a bundled sound

1. Prepare the stem: a 29.5 s, mono, 24 kHz, 16-bit WAV with no fade, loudness about −16 LUFS, and a crossfaded loop point. Save it as `spec/stems/<id>_v1.wav`.
2. Fill in its entry in `spec/sound_catalog.json`: `stemSha256`, `licence` and `source`.
3. Run `make_golden.py`, then `mellow-render`, then the tests. Commit the stem, the rendered file and the updated golden data together.
