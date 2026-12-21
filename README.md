# Fallow

Screen time tracking and app blocking for Android. Fallow shows where your phone time goes and enforces limits you set. It can block whole apps, websites, or only parts of apps such as YouTube Shorts.

All data stays on the phone. Fallow has no internet permission, no account and no ads.

## Features

**Tracking**
- Screen time, app opens, unlocks and notifications per app, hour, day, week and month
- History beyond Android's own 7 to 10 days: finished days are archived on the phone
- Time on websites (Chrome, Firefox, Brave, Edge, Samsung Internet, Opera, Vivaldi, DuckDuckGo) and in short-video feeds
- Categories, comparison with the previous period, plain-number insights, weekly report
- Home screen widgets: today, today with top apps, focus

**Rules** for apps, app groups, websites, in-app sections (YouTube Shorts incl. ReVanced/Morphe, Instagram Reels, Facebook Reels, Snapchat Spotlight) or every app except a few
- Daily limit (also per weekday), hourly limit, limit on opens, session limit with a forced break
- Fixed blocked hours, also across midnight
- Pause before opening: a countdown on every new session
- Warnings before a limit runs out; optional muting of notifications from blocked apps

**Strictness, per rule**
- Soft: wait a few seconds, then choose extra minutes
- Firm: type a sentence; extra time is capped per day
- Strict: no way around it until the block ends

**Focus and habits**
- Focus sessions with rounds and breaks, as block list or allow list, with Do Not Disturb
- Bedtime with greyscale and silenced notifications
- Goals for screen time, unlocks and focus time; streaks
- Earned time: finished focus time can be spent on rules that accept it

**Strict mode**: changes that loosen your setup wait for a cooldown (24 h by default). An optional PIN, settings guard and uninstall protection make it harder to get around. Emergency exits: [docs/strict-mode.md](docs/strict-mode.md).

**Term Launcher**: with [Term Launcher](https://github.com/leonard-roepcke/phone-launcher) installed, the commands `usage`, `limit`, `block`, `focus` and `streak` talk to Fallow. Both apps need to be signed with the same key, which holds for the release APKs of both repos.

Also: quick settings tile for focus, app shortcuts, backup export and import as JSON, CSV export, light and dark mode.

## Install

Download the APK from [Releases](https://github.com/leonard-roepcke/fallow/releases), or add this repository to [Obtainium](https://github.com/ImranR98/Obtainium) for automatic updates. Requires Android 10 or newer.

Setup asks for these permissions; only usage access is required:

| Permission | Used for |
|---|---|
| Usage access | Reading screen time |
| Display over other apps | Showing the block screen |
| Accessibility service | Instant blocking, websites, in-app sections, settings guard |
| Notifications | Warnings, focus timer, weekly report |
| Notification access | Counting and muting notifications |
| Do Not Disturb access | Silence during focus and bedtime |
| Device admin (optional) | Uninstall protection in strict mode |

On Android 13 and newer, sideloaded apps can't turn on accessibility or notification access until you allow it: open Fallow's app info, tap the three-dot menu and choose **Allow restricted settings**.

Greyscale needs a one-time grant over adb:

```sh
adb shell pm grant io.github.leonardroepcke.fallow android.permission.WRITE_SECURE_SETTINGS
```

## Build

```sh
mise install
./gradlew testDebugUnitTest assembleDebug lintKotlin
```

The rule engine and statistics (`app/src/main/java/.../core`) are pure Kotlin with unit tests. Android code lives in `android/`, the interface in `ui/`. The look follows the [Moss & Night](https://github.com/leonard-roepcke/website-style-library) style library. A tag `v*` builds a signed release on GitHub Actions.

## License

MIT. The Outfit font is under the SIL Open Font License ([OUTFIT-LICENSE.txt](OUTFIT-LICENSE.txt)).
