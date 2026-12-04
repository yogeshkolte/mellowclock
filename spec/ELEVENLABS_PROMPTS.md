# ElevenLabs prompts for the alarm sounds

Prompts for the 7 bundled sounds, with the fade-in built into each file. The apps add no fade
of their own (see "The app no longer fades" below), so the fade in the file is the only fade.
Every prompt asks for a slow, even rise, clean audio with no hiss, and a calm, happy sound.

The current files (2026-12-04) are listed in `spec/release_sounds.json`.

## Settings

| Setting | Value | Why |
| :-- | :-- | :-- |
| Tool | Music (or the Sound Effects tool) | Music gives fuller, steadier tracks for these instrument prompts. |
| Length | 30 s | The app plays a 29.5 s clip. |
| Loop | Off | A looping sound has to start and end at the same level, which rules out a fade-in. |
| Prompt influence | High (about 0.7 to 0.8), where offered | Makes the model follow the fade and "no noise" instructions more closely. |
| Variations | Generate several and keep the best | The fade and the ending differ a lot between takes. |

## Checking each take

Listen on the phone speaker at low volume, and with headphones at high volume, before you keep a take.

- The first 2 to 3 seconds are almost silent, but not dead air.
- The sound rises evenly for about 24 seconds. There should be no jumps: no instrument should
  enter suddenly much louder than what came before.
- It stays at an even level to the end. A short fade in the last 1 to 2 seconds is fine; a long
  fade-out leaves a quiet gap every time the clip repeats.
- Turn the volume right up in the quiet first seconds. You should hear no hiss, hum or crackle.
- Save each take under its own name and check it isn't a copy of another one
  (`shasum -a 256 *.mp3` shows identical files).

## The prompts

Every prompt uses the same fade wording and ends with the same clean-audio line.

### 1. Music box (`melody`)

```
A gentle, happy wake-up melody on soft music box and warm piano, slow tempo, simple sweet tune in a major key. Starts almost silent, then rises slowly and evenly over the first 24 seconds, then keeps playing at a steady, even level to the end with no fade-out and no long final note. Uplifting and calm. Clean studio audio: no hiss, no hum, no crackle, no drums, no vocals.
```

### 2. Cello and harp (`strings`)

```
Meditative ambient music: warm cello drones and soft string pads, with gentle harp arpeggios and an airy flute melody, in a happy major key, very slow. Starts almost silent, then rises slowly and evenly over the first 24 seconds, then stays at a steady, even level to the end with no fade-out. Serene and uplifting. Clean studio audio: no hiss, no hum, no drums, no vocals.
```

### 3. Ambient calm (`ambient`)

```
Meditative ambient music: warm, soft, slowly swelling pad tones in a happy major key, with a few gentle, airy bell notes drifting over it, very slow and spacious. Starts almost silent, then rises slowly and evenly over the first 24 seconds, then stays at a steady, even level to the end with no fade-out. Serene and uplifting. Clean studio audio: no hiss, no hum, no drums, no vocals.
```

### 4. Kalimba (`kalimba`)

```
Meditative ambient music: a soft harmonium and warm synth drone, with gentle kalimba notes and soft guitar harmonics, in a happy major key, very slow. Starts almost silent, then rises slowly and evenly over the first 24 seconds, then stays at a steady, even level to the end with no fade-out. Peaceful and bright. Clean studio audio: no hiss, no hum, no drums, no vocals.
```

### 5. Soft keys (`keys`)

```
Calm wake-up music: soft electric piano chords and a gentle wordless choir pad, with light vibraphone notes and celesta twinkles, in a happy major key, slow. Starts almost silent, then rises slowly and evenly over the first 24 seconds, with every instrument entering softly, then stays at a steady, even level to the end with no fade-out. Warm and uplifting. Clean studio audio: no hiss, no hum, no drums, no sudden loud entries.
```

### 6. Strings and marimba (`marimba`)

```
Calm wake-up music: soft bowed violin and viola pads with gentle marimba notes and delicate glockenspiel chimes, in a happy major key, slow. Starts almost silent, then rises slowly and evenly over the first 24 seconds, then stays at a steady, even level to the end with no fade-out. Bright and peaceful. Clean studio audio: no hiss, no hum, no drums, no vocals.
```

### 7. Guitar and ocarina (`guitar`)

```
Calm wake-up music: slow fingerpicked acoustic guitar and a warm organ pad, with a soft ocarina melody and gentle handpan tones, in a happy major key. Starts almost silent, then rises slowly and evenly over the first 24 seconds, then stays at a steady, even level to the end with no fade-out. Warm and hopeful. Clean studio audio: no hiss, no hum, no drums, no vocals.
```

## The app no longer fades

Both apps play the bundled file as it is:

- **iOS:** `spec/fade_spec_v1.json` has `floorDb` 0, so the release build bakes no ramp into the
  iOS files (only a 10 ms start fade, to avoid a click).
- **Android:** the alarm plays at full player volume from the start.
- The apps say "full volume after 24 seconds", which is why the prompts ask for a 24-second rise.

The release build (`mellow-render stem --built-in-fade`) keeps the file's quiet start, sets the
loudness, and fades the last second to silence. When the alarm rings longer than the clip, it
starts again from the quiet beginning, so the sound drops back to near silence about every 30 s.

To replace a sound, put the new file in the Drive folder and update its `sourceFile` and
`sourceSha256` in `spec/release_sounds.json`. A source with no fade-in of its own can get one
from the build with `"addFadeFromDb": -24`.

## Limits to expect

- **The fade will be rough.** The model follows words such as "rises slowly over 24 seconds" only
  approximately. Expect some takes to jump up early, stay too quiet or fade out at the end. Keep
  the take whose rise sounds even.
- **Files are MP3.** MP3 is fine for this, but pick WAV if your plan offers it.
