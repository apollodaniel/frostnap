# Where Frostnap comes from

Frostnap is a new app that grew out of two others. This page says what comes from each one and what is done in another way. The copyright notices are in [NOTICE](../NOTICE).

> [!NOTE]
> No code has been ported yet. When a part lands, its row says where it came from.

## Hail

[Hail](https://github.com/aistra0528/Hail) freezes apps in many ways and supports many kinds of access.

| What Frostnap uses | Origin | Status |
|---|---|---|
| The right system call for each Android version to suspend and disable apps | `utils/HShizuku.kt` | Planned |
| Restricting the background when an app is suspended | `app/AppManager.kt` | Planned |

What is different:

- The mode belongs to the profile, not to the whole app.
- A profile is frozen in one call for all its apps, instead of one call for each.
- Taking an app out of a profile unfreezes it first.
- Freezing after the screen turns off runs in a foreground service. Scheduled jobs wait while the phone is in Doze.

## EnforceDoze and ForceDoze

[EnforceDoze](https://github.com/Akylas/EnforceDoze) continues [ForceDoze](https://github.com/theblixguy/ForceDoze). It knows the details of Doze on each Android version.

| What Frostnap uses | Origin | Status |
|---|---|---|
| The commands that enter and leave Doze | `ForceDozeService.java` | Planned |
| Quick Doze on Android 15 and newer | `ForceDozeService.java` | Planned |
| The Doze time settings | `DozeTunableHandler.java` | Planned |

What is different:

- The Doze state is read by whole words, so a maintenance moment is not taken for deep sleep.
- Commands run in one queue, in order, and each answer is checked.
- What Frostnap changes in the system is written down first, with the old value. Only that is restored, even if the app was closed in between.

## Shizuku

Both apps use [Shizuku](https://github.com/RikkaApps/Shizuku-API) to run single commands. Frostnap uses its user service: a small part of the app that runs with the access of ADB and answers typed calls.
