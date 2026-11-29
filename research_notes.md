# MellowClock: Research Notes

* **Date:** 2026-11-28
* **Purpose:** Background for the `/egm-brainstorm` session. Covers competing apps, wake-up science, and platform limits on iOS and Android.

## 1. Competing apps

Gradual volume ("fade-in", "crescendo") is a common feature, not a gap in the market.

| App | Platform | What it does | Notes |
| :-- | :-- | :-- | :-- |
| Android stock Clock | Android | Has a "gradually increase volume" setting | Free, built in. The main thing you compete with on Android. |
| iOS Clock (Sleep/Bedtime wake-up sounds) | iOS | The Sleep schedule's wake-up sounds start quiet | Built in, but no custom sounds and no control over ramp length. |
| Wonderwake | iOS | Nature sounds that fade in; user sets start and end volume; plays a louder backup melody if you do not wake up | Most-promoted iOS option. Subscription with 7-day trial. Its "best of" coverage is sponsored. |
| Peter's Gentle Alarm | iOS 17+ | Fade from silent to full over 1–60 minutes; brown-noise sleep mode; loud failsafe; Live Activities | Free. |
| Alarmax | iOS 26 | Gradual volume plus haptics; back-to-back alerts for deep sleepers | Built on AlarmKit. |
| Rising Tunes | iOS | Fade-in for your own downloaded songs; start volume, ramp length, max volume | Covers your "user adds own sounds" idea. |
| Clock – Wake Up Gently | iOS | Gradual volume or screen brightness | $1.49/week to $29.99/year subscription. |
| Risely, Gentle Rise, PureWake, Alora Wake, Easy Wake | iOS | Variations: start a few minutes early and ramp up | Many small new entrants in 2025–2026. The category is crowded. |
| Sleep as Android | Android | Gradual volume, sleep tracking, smart wake window, many dismissal challenges | Long-standing leader on Android. |
| Gentle Alarm, Alarm Clock Xtreme, NFC Alarm Clock, Warmly | Android | Per-alarm fade-in, pre-alarm, profiles, screen brightness | Several already do per-alarm ramp settings. |
| Sleep Cycle | Both | "Smart alarm" wakes you in light sleep within a 30-minute window | Wake-window accuracy is not well supported by independent evidence (see 2.3). |
| Alarmy | Both | The opposite approach: forces you awake with tasks (math, photo, shaking) | Shows a large market of people who fear oversleeping. |

**What the screenshots show (the app you shared):** a sleep app with a large time picker, a "wake up window" mode, ambience sounds (ocean, rain, brook, wind, brown/pink noise) mostly behind a paywall, and guided breathing content. This is a broad sleep app, not an alarm specialist.

## 2. Wake-up science

### 2.1 Sleep inertia

Grogginess after waking ("sleep inertia") usually lasts 15–30 minutes and can last longer. It is strongest when you wake from deep (slow-wave) sleep. How long and how regularly you slept, and your body clock, matter more than the alarm sound.

### 2.2 Melodic vs. harsh alarm sounds

A 2020 RMIT study (McFarlane et al., PLoS ONE) found that people who woke to sounds they rated as "melodic" reported less grogginess. Limits: one survey of 50 people, self-reported, and no measured difference in performance. It supports "pleasant sounds feel better," not "pleasant sounds make you more alert."

### 2.3 Smart wake windows (waking in light sleep)

Phones and watches estimate total sleep time reasonably well but are inconsistent at classifying sleep stages. Reviews of consumer smart alarms say they often cannot tell light sleep from deeper sleep reliably. The idea is sound in theory, but the product claim is weakly supported.

### 2.4 Light (dawn simulation)

Several studies found that light rising before wake time improves mood and self-reported alertness, and one 2020 study found some reduction in sleep inertia under sleep restriction. A 2024 study of a multi-sense alarm (light, temperature, sound) found no measured performance difference vs. a normal alarm. Evidence is modest and mostly subjective.

### 2.5 What this means for the product

- "Gentle" is supported mainly as a **feeling** (less stress and less jolt), not as a proven performance gain. Marketing should not claim more than that.
- The bigger lever for feeling good in the morning is **consistent wake times and enough sleep**, which an alarm app can encourage but not cause.
- A gentle alarm has a real failure mode: **oversleeping**. Every serious competitor adds a backup (louder sound, extra alerts). Users will judge the app on "did it ever fail to wake me," before "was it pleasant."

## 3. Platform limits (the biggest risk)

### 3.1 iOS

- Before iOS 26, third-party apps could not ring like the Clock app. They used either a notification sound (max 30 seconds, no volume control, silent in silent mode) or kept the app alive in the background playing audio all night. The second trick breaks if the user force-quits the app or iOS ends it.
- **AlarmKit (iOS 26+)** lets third-party alarms break through silent mode and Focus, like the Clock app.
- AlarmKit plays at the **device ringer volume**. Developer reports say an app cannot set or ramp the volume itself. A fade-in therefore has to be **built into the audio file** (quiet at the start, louder at the end), and the loudest point is capped by the user's ringer volume.
- Custom AlarmKit sounds must be in the app bundle or `Library/Sounds`, in `.caf`/`.aiff`/`.wav`. Developers report conflicting playback limits: some say about 30 seconds then loop, one says files up to 10 minutes play fully. Looping a 30-second clip would restart the fade each time, which would break a long ramp.
- Developer forums report AlarmKit bugs in 26.x: silent alarms when two alarms fire in the same minute, late alarms when many are scheduled, and a regression in 26.2 betas. None is confirmed by Apple.

**Implication:** On iOS, a 5–20 minute smooth ramp of any sound the user picks is not a simple setting. It needs either (a) pre-rendered sound files with the ramp built in, if long files play fully, or (b) the background-audio approach, which is less reliable. This must be tested on real devices before the product promise is fixed.

### 3.2 Android

- Alarm clock apps may declare `USE_EXACT_ALARM`, granted at install, under Google Play's alarm/clock app policy. Other apps must ask the user for `SCHEDULE_EXACT_ALARM`.
- The app controls its own audio stream (alarm stream), so a smooth in-app volume ramp of any file is straightforward.
- Known problems: phone makers (Samsung, Xiaomi, OnePlus) kill background apps aggressively; full-screen alarm screens on the lock screen need the full-screen intent permission, which Play restricts to alarm and calling apps.

## Sources

- [Wonderwake (App Store)](https://apps.apple.com/us/app/-/id6475820849)
- [Peter's Gentle Alarm (App Store)](https://apps.apple.com/us/app/-/id6765786578)
- [Alarmax (App Store)](https://apps.apple.com/us/app/-/id6748564313)
- [Rising Tunes (App Store)](https://apps.apple.com/us/app/-/id6758870943)
- [Clock – Wake Up Gently (App Store)](https://apps.apple.com/us/app/-/id6636471837)
- [Risely (App Store)](https://apps.apple.com/us/app/-/id6761637664)
- [Gentle Rise (App Store)](https://apps.apple.com/us/app/id6759465881)
- [Apple World Today gentle alarm roundup (sponsored)](https://appleworld.today/2026/08/best-gentle-alarm-app-for-iphone-to-wake-up-gradually-2026/)
- [RMIT: melodic alarms and grogginess](https://www.rmit.edu.au/news/all-news/2020/feb/melodic-alarms)
- [PLoS ONE paper via PMC](https://pmc.ncbi.nlm.nih.gov/articles/PMC6986749)
- [ScienceDaily summary](https://www.sciencedaily.com/releases/2020/02/200203104505.htm)
- [2024 multimodal smart alarm study (PMC)](https://pmc.ncbi.nlm.nih.gov/articles/PMC10969141)
- [Dawn simulation and cognition under sleep restriction (PubMed)](https://pubmed.ncbi.nlm.nih.gov/25549858/)
- [Gabel et al. 2013, dawn light (PubMed)](https://pubmed.ncbi.nlm.nih.gov/23841684/)
- [Sleep Cycle: how it works](https://www.sleepcycle.com/how-it-works)
- [Rise Science on smart alarms](https://www.risescience.com/blog/smart-alarm)
- [MacRumors: iOS 26 makes third-party alarm apps better](https://www.macrumors.com/2025/06/11/ios-26-third-party-alarm-apps/)
- [Apple AlarmKit documentation](https://developer.apple.com/documentation/alarmkit.md)
- [WWDC25: Wake up to the AlarmKit API](https://developer.apple.com/wwdc25/230)
- [Apple forums: AlarmKit volume control](https://developer.apple.com/forums/thread/838438)
- [Apple forums: AlarmKit custom sound plays once](https://developer.apple.com/forums/thread/797172)
- [Apple forums: same-minute alarms silent](https://developer.apple.com/forums/thread/855535)
- [Apple forums: alarms fire late on locked device](https://developer.apple.com/forums/thread/825427)
- [customsoundalarm PR (long-file playback test)](https://github.com/tkys/customsoundalarm/pull/89)
- [Android: exact alarm changes](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms)
- [Sleep as Android review (Softpedia)](https://mobile.softpedia.com/android/Sleep-as-Android-Android-Review-1142.html)
- [NFC Alarm Clock (Play Store)](https://play.google.com/store/apps/details?id=com.nfcalarmclock)
