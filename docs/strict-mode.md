# Strict mode

Strict mode delays every change that would loosen your setup by the cooldown you chose. Tightening always applies at once. A strict rule or strict focus that is running right now can't be loosened at all until it ends, whether or not strict mode is on.

## What the settings guard does

With the accessibility service on, Fallow closes these system pages while strict mode (with "guard settings") is on or a strict block is running:

- the app info, usage access, accessibility, device admin and similar pages *of Fallow*
- the dialog that uninstalls Fallow

It recognises them by the system app that shows them and by Fallow's name as the subject of the page. Lists that merely contain Fallow stay open, and so do all other settings, calls, emergency functions and updates of Fallow. When you grant a missing permission from inside Fallow, the guard lets you reach its page for 45 seconds; app info and the accessibility page stay closed.

Uninstall protection (device admin) is separate and optional. While it is on, Android itself refuses to uninstall Fallow.

## Emergency exit

These ways always work. They are deliberately less convenient than a tap.

With a computer (USB debugging on):

```sh
adb shell settings delete secure enabled_accessibility_services
adb shell am force-stop io.github.leonardroepcke.fallow
```

The first line also switches off every other accessibility service. The guard is now off: if uninstall protection is on, switch it off in Settings under Device admin apps, then uninstall Fallow or run `adb uninstall io.github.leonardroepcke.fallow`.

Without a computer, use safe mode:

1. Hold the power button, then hold "Power off" until Android offers safe mode, and confirm. On some phones you hold volume down while the phone starts.
2. Downloaded apps don't run in safe mode, so the guard is off. Open Settings, then Security, then Device admin apps, and switch off Fallow if it is on.
3. Open Settings, then Apps, then Fallow, and uninstall it.
4. Restart normally.

## What it can't stop

Strict mode helps you keep a decision; it is not a security boundary. adb, safe mode, a second user profile, a factory reset, and on Android 13 and later the "active apps" list in the quick settings all get around it. The guard needs the accessibility service: without it, only the cooldown and uninstall protection remain.

## Greyscale

Greyscale needs a permission that only adb can grant, once:

```sh
adb shell pm grant io.github.leonardroepcke.fallow android.permission.WRITE_SECURE_SETTINGS
```
