# Architecture

Frostnap is written in Kotlin with Jetpack Compose. It has four modules.

| Module | What it holds | Depends on Android |
|---|---|---|
| `:core` | The rules: states, decisions, conversions, the format of the settings | No. Plain Kotlin, tested on the computer |
| `:app` | Screens, settings on disk, the connection to Shizuku | Yes |
| `:e2e` | End-to-end tests that drive the installed app from outside | Yes, only in tests |
| `:sleeper` | A small app for the tests to freeze, built under several package names and packed inside `:e2e` | Yes, only in tests |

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

## Freezing an app

```text
tap ─► FreezeActions ─► Freezer ─► RecordStore: what the app was like, on the disk
                           └─────► PrivilegedService: checks again, then freezes
```

- `Freezer` makes one change at a time, and a whole profile is one change. It writes the record **before** it asks the service to freeze, and removes the entry of each app that the service refuses.
- All the apps of a change go in one call, and each one has its own answer. If Android refuses the call because of one app, the service tries them one by one.
- `PrivilegedService` trusts nothing it receives. It checks the package name, reads again who is protected, and confirms the result with the system. If a step fails, it gives back what it had changed.
- To suspend, it restricts the apps in the background, suspends all of them in one call, and then closes them, which is the slow part. To disable, it closes the app and changes its enabled state.
- `RoleReader` finds the launcher, the keyboards, the phone app and the others that are never frozen, and `ProtectedApps`, in `:core`, says why. When it cannot tell which keyboards are in use, it protects all of them.
- When the app opens, or when any package changes, `Freezer.refresh` compares the record with the system. An app unfrozen by something else gets back its background setting, and leaves the record.
- `SystemCalls` has every call that is not public. They are found by name, and the arguments of the suspend call are filled by type, because their number changed in Android 15.

The record is `frozen.json`, separate from the settings. If it is damaged, a copy stays next to it as `frozen.json.damaged`.

## Profiles

A profile is a name, a color, a mode and a list of apps, and lives in the settings. Whether it is active is in the record, next to what it froze, so both are always written together.

- Each entry of the record says if the app was frozen by hand or by a profile. `heldOnlyBy`, in `:core`, finds the apps that only one profile keeps frozen: those are the ones it gives back.
- Changing an active profile unfreezes what leaves it and freezes what comes in. A new mode freezes the apps again. An app that two active profiles ask for keeps the mode it was first frozen with.
- An app that cannot be unfrozen stays in the profile, and the profile cannot be deleted until it is free.
- An app opened from an active profile stays free until the profile freezes again, and then it goes back to it.

## Behavior of Android and Shizuku to know about

- **The Shizuku library forgets its listeners** right after it reports that the service died. A new connection asked for inside that notice is lost, so `ShizukuAccess` waits for the next turn of the main thread.
- **A service that dies while it is starting** stays registered in Shizuku for 30 seconds. Connecting again can take that long.
- **A coroutine on the main thread can start before `launch` returns.** `PendingStep` keeps each step before starting it, so an old time limit cannot end a new connection.
- **Minifying removes fields that nobody reads.** A reference that only has to stay alive must be read somewhere, as in `ShizukuAccess.refresh`.
- **Android 12 to 14 can take 10 seconds to save a new permission.** The tests wait before they restart the device.
- **Opening an app in the instant Shizuku starts** can leave `am start -W` waiting forever. The tests wait 3 seconds after starting Shizuku.

- **An app can carry a mark that exempts it from suspension**, since Android 14 (`SYSTEM_EXEMPT_FROM_SUSPENSION`). Android then refuses to suspend it, without an error.
- **Android suspends a whole list of apps in one call.** It continues when it refuses one of them, and answers with the names it refused, including those that are not installed. Closing the apps takes much longer than suspending them.
- **Android takes a while to write the state of the packages to the storage.** The tests wait before they restart the device.

## Settings

They are in one JSON file, written with Jetpack DataStore. `SettingsCodec`, in `:core`, reads and writes it. Fields it does not know are ignored, so an older version of the app can read a newer file. If the file is damaged, the app goes back to the defaults instead of failing to open, and a copy stays as `settings.json.damaged`.

## What the app does not have

No internet permission, no trackers, no ads and no proprietary libraries. A test reads the installed package and fails if the internet permission appears.

It does ask for `QUERY_ALL_PACKAGES`, because the list has to show every app that can be frozen. Packages without code, such as the ones that only change how the system looks, stay out of it: they never run.
