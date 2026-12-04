# Sourcing the bundled sounds

> **Current state (2026-12-04):** the real sounds are 7 ElevenLabs music files (Music box, Cello and harp, Ambient calm, Kalimba, Soft keys, Strings and marimba, Guitar and ocarina), each with its fade-in built in (the apps no longer fade), kept private in the author's Google Drive and listed in `spec/release_sounds.json`; `tools/release/release_build.py` swaps them in for store builds. The repo holds placeholders only. The guidance below still applies to any new sound.

Stage 1 is finished once the four stems exist: `birds`, `ocean`, `water`, `chimes`. This file says what each recording must be, where to get one, and how to record its licence. Nothing has been downloaded or chosen yet.

## What each recording must be

*   **At least 60 s of source audio**, so you can pick the best 29.5 s and form a clean loop.
*   **Steady character.** The loop repeats every 29.5 s, and on iOS the fade restarts each loop. Avoid one-off events, such as a single loud bird call, a wave crash at 20 s or a dog bark: they will repeat noticeably.
*   **Pleasant at low volume.** The first seconds play at −24 dB, so the sound needs content in the mid frequencies (about 500 Hz to 4 kHz). A deep ocean rumble alone is nearly inaudible at −24 dB on a phone speaker.
*   **Clean.** No hum, wind noise, traffic, voices or obvious digital artefacts.
*   **Original format 44.1 or 48 kHz, 16- or 24-bit WAV or FLAC.** The stem is made from it; avoid MP3 sources.
*   **A licence that allows bundling in a free app** whose files a user could extract from the app package. See below.

## Licence options, safest first

| Option | Allows bundling? | Catch |
| :-- | :-- | :-- |
| **Record it yourself** | Yes, you own it. | Needs a quiet spot and a decent recorder. A phone works for chimes indoors. Birds need a dawn recording away from roads. |
| **CC0 on Freesound** (freesound.org, filter License = "Creative Commons 0") | Yes. CC0 waives all rights: no credit needed, no limit on redistribution. | Freesound files carry different licences (CC0, CC BY, CC BY-NC, older Sampling+). Check each file's own page. **Do not use CC BY-NC** (it rules out a future ad-supported version) **or Sampling+**. CC BY needs a credit, and the app has no credits screen, so avoid it. |
| **Sonniss GDC bundle** (free yearly game-audio bundle) | Royalty-free for commercial use in a product. | Each year's licence differs. Some versions forbid republishing the sounds unchanged, and our Android stem is close to unchanged. Read the licence PDF that came with that year's download before using it. |
| **Pixabay sound effects** | Using them inside an app is listed as allowed. | Its licence bans distributing content on a standalone basis, i.e. substantially unchanged. A WAV inside an app package can be extracted, so whether that counts is a grey area. Use only if you also edit the sound (excerpt, loop, fade). Second choice. |
| BBC Sound Effects, YouTube Audio Library, most "free for personal use" sites | No. | Non-commercial or platform-only licences. Don't use. |

**Recommendation:** use CC0 from Freesound, or your own recordings, for all four. Both avoid any later licence question. Chimes are the easiest to record yourself.

## Steps for each sound

1. Find a candidate (search Freesound with the CC0 filter: "dawn chorus", "birdsong forest", "gentle waves shore", "stream brook", "wind chimes"). Listen at low volume on a phone speaker.
2. Save the page URL and take a screenshot of its licence line. Websites change.
3. Download it. Downloading is your call: I won't download files without your OK.
4. Make the stem in an audio editor (Audacity is fine):
    *   choose the best 29.5 s plus 150 ms;
    *   convert to mono, 24 kHz, 16-bit;
    *   crossfade the last 150 ms into the start so it loops without a click;
    *   normalise loudness to about −16 LUFS (Audacity: Effect → Volume and Compression → Loudness Normalization).

    Save it as `spec/stems/<id>_v1.wav`, exactly 29.5 s long.

    Once a source file is in the repo, I can make the stem for you with FadeKit's own excerpt, loop and normalise steps, so you don't need the editor.
5. Fill in the catalog entry in `spec/sound_catalog.json`:
    *   `source`: the URL and the author's name, e.g. `"https://freesound.org/s/12345/ by somebody"`;
    *   `licence`: e.g. `"CC0 1.0"`, or the full licence name and version;
    *   `stemSha256`: the output of `shasum -a 256 spec/stems/<id>_v1.wav`.
6. Run `python3 -I tools/golden/make_golden.py`, then `mellow-render`, then `swift test --package-path tools/renderer`.
7. The app has no licences screen, so only use sounds that need no credit. A CC BY sound would need a credit screen added back first.

## Status

| ID | Candidate | Licence | Stem made | Catalog filled |
| :-- | :-- | :-- | :-- | :-- |
| birds | | | | |
| ocean | | | | |
| water | | | | |
| chimes | | | | |

Sources consulted on 2026-11-30: [Pixabay FAQ](https://pixabay.com/service/faq/), [Pixabay content licence](https://pixabay.com/service/terms/), [Freesound FAQ](https://www.freesound.org/help/faq), [Freesound on Wikipedia](https://en.wikipedia.org/wiki/Freesound), [Sonniss GDC 2026 bundle coverage](https://rekkerd.org/sonniss-releases-gdc-2026-game-audio-bundle/), [GameFromScratch on the Sonniss licence](https://gamefromscratch.com/?p=28664).
