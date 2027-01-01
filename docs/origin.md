# Where Frostnap comes from

Frostnap is a new app that grew out of two others. This page says what comes from each one and what is done in another way. The copyright notices are in [NOTICE](../NOTICE).

> [!NOTE]
> No file was copied. "Adapted" means that the code was written again for Frostnap, from what the original does.

## Hail

[Hail](https://github.com/aistra0528/Hail) freezes apps in many ways and supports many kinds of access.

| What Frostnap uses | Origin | Status |
|---|---|---|
| The right system call for each Android version to suspend and disable apps | `utils/HShizuku.kt` | Adapted in `SystemCalls.kt` |
| Restricting the background when an app is suspended | `utils/HShizuku.kt` | Adapted in `PrivilegedService.kt` |
| The format of the copied list and of its files | `HailData.kt`, `PagerFragment.kt` | Read by `HailFiles.kt`, written from scratch |

What is different:

- What an app had before is written down and given back. Hail always allows the background when it unfreezes.
- Only what Frostnap froze is unfrozen, and some apps are never frozen.
- The mode belongs to the profile, not to the whole app.
- A profile is frozen in one call for all its apps, instead of one call for each.
- Taking an app out of a profile unfreezes it first.
- Freezing after the screen turns off runs in a foreground service. Scheduled jobs wait while the phone is in Doze.

## EnforceDoze and ForceDoze

[EnforceDoze](https://github.com/Akylas/EnforceDoze) continues [ForceDoze](https://github.com/theblixguy/ForceDoze). It knows the details of Doze on each Android version.

| What Frostnap uses | Origin | Status |
|---|---|---|
| The commands that enter and leave Doze | `ForceDozeService.java` | Adapted in `DeviceIdle.kt` |
| The Doze time settings | `DozeTunableHandler.java` | Planned |
| The format of the backup, and the names and defaults of the options | `SettingsBackup.java`, `prefs.xml`, `prefs_doze_tunables.xml` | Read by `EnforceDozeFile.kt`, written from scratch |

What is different:

- The Doze state is read by whole words, so a maintenance moment is not taken for deep sleep.
- Doze is not kept forced. Frostnap enters it and lets go, and Android ends it when the screen turns on.
- Android 15 and newer need nothing special: the same command enters Doze at once on every version, without touching the Doze time settings.
- Commands run in one queue, in order, and each answer is checked.
- What Frostnap changes in the system is written down first, with the old value. Only that is restored, even if the app was closed in between.

## Shizuku

Both apps use [Shizuku](https://github.com/RikkaApps/Shizuku-API) to run single commands. Frostnap uses its user service: a small part of the app that runs with the access of ADB and answers typed calls.

## Dhizuku

Frostnap includes the [Dhizuku API](https://github.com/iamr0s/Dhizuku-API), a library under the MIT license, which fits the GPL-3.0. It uses it for one thing: to ask [Dhizuku](https://github.com/iamr0s/Dhizuku) for the scope of Android to freeze apps (`DELEGATION_PACKAGE_ACCESS`). Hiding and suspending as the device owner also exist in Hail, and the code of Frostnap follows the documentation of Android.
