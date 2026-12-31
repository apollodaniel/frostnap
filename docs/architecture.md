# Architecture

Frostnap is written in Kotlin with Jetpack Compose. It has three modules.

| Module | What it holds | Depends on Android |
|---|---|---|
| `:core` | The rules: states, decisions, conversions, the format of the settings | No. Plain Kotlin, tested on the computer |
| `:app` | Screens, settings on disk, the connection to Shizuku | Yes |
| `:e2e` | End-to-end tests that drive the installed app from outside | Yes, only in tests |

A rule never lives in a screen. If it can be decided without asking Android, it goes to `:core` and has a unit test there. The build fails when tests cover less than 90% of the lines of that module.

## Access through Shizuku

Freezing apps and forcing Doze need more access than Android gives to a normal app. [Shizuku](https://shizuku.rikka.app/) runs with the access of ADB (or root) and can start a small part of Frostnap with that same access.

```text
Frostnap (normal app)                     Privileged process (ADB or root)
┌───────────────────────┐    typed calls  ┌──────────────────────────────┐
│ ShizukuAccess         │ ──────────────► │ PrivilegedService            │
│ IPrivilegedService    │ ◄────────────── │ started by Shizuku, by name  │
└───────────────────────┘     answers     └──────────────────────────────┘
```

- `IPrivilegedService.aidl` is the whole contract between the two. Every call returns an answer, and the app waits for it.
- `PrivilegedService` ends when the app does. Nothing privileged keeps running alone.
- `ShizukuAccess` follows Shizuku and connects again by itself when the process dies or Shizuku restarts. It waits longer after each failure and stops after a few, with a button to try again.
- `ConnectionRequest` asks Shizuku for its connection when the app comes back to the screen. On Android 17, Shizuku 13.6.0 does not tell the apps that are already open that it started ([RikkaApps/Shizuku#1988](https://github.com/RikkaApps/Shizuku/issues/1988)).
- `AccessSnapshot.toState()`, in `:core`, turns what is known about Shizuku into the one state the home screen shows.

## Settings

They are in one JSON file, written with Jetpack DataStore. `SettingsCodec`, in `:core`, reads and writes it. Fields it does not know are ignored, so an older version of the app can read a newer file. If the file is damaged, the app goes back to the defaults instead of failing to open.

## What the app does not have

No internet permission, no trackers, no ads and no proprietary libraries. A test reads the installed package and fails if the internet permission appears.
