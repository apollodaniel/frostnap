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
- `ConnectionRequest` asks Shizuku for its connection when Shizuku stops, when the app comes back to the screen, and, while `ScreenService` runs, each time the screen turns on or off. It asks a few times, for about half a minute. On Android 17, Shizuku 13.6.0 does not tell the apps that are already open that it started ([RikkaApps/Shizuku#1988](https://github.com/RikkaApps/Shizuku/issues/1988)).
- `AccessSnapshot.toState()`, in `:core`, turns what is known about Shizuku into the one state the home screen shows.

## Access through root

`ChosenAccess` holds the access that the settings name, and the rest of the app talks only to it. `AccessKind`, in `:core`, says what each one can do, and the screens ask for the ability and not for the name. When the access fails, the home screen says so, and nothing else takes its place.

```text
RootAccess ─► su ─► app_process ─► RootMain ─► PrivilegedService
     ▲                                │
     └───────── RootProvider ◄────────┘  the connection, taken only from root
```

- `RootAccess` starts `su` and writes one command into it. `RootCommand`, in `:core`, builds it from the path of the APK and the name of the app, and refuses anything that a shell could understand. The command first says who the shell runs as, which tells a refusal from a service that did not start.
- `RootMain` does what Shizuku does for its services: it makes the same `PrivilegedService`, with the same calls, and hands it over. It ends when the app does.
- `RootProvider` can be reached from outside, so it checks the user that Android gives for the caller. It takes a service only from the user 0, and only while root is the chosen access.
- After a refusal, `RootAccess` waits for the button to try again, because each `su` may open a window. It asks once more when the app starts, which is how it comes back after a restart.
- Android changes the apps in the name of the shell for both Shizuku and root, so each one can unfreeze what the other froze. Of the two, only root can hide an app and bring it back. `Freezer.changeAccess` unfreezes what the new access could not, in the same turn in which it writes the choice. If some app stays frozen, the access does not change, and the person decides.

## Access as the device owner

The device owner is the one app that Android lets manage the phone. Frostnap can be it, or get the scope to freeze apps from Dhizuku. Android keeps both after a restart, so there is nothing to start.

- `OwnerService` answers the same `IPrivilegedService`, but inside the process of the app, with `DevicePolicyManager`. An owner can suspend and hide apps, and cannot disable, restrict or close them. `FreezeMode.with`, in `:core`, hides what a profile asks to disable.
- It cannot force Doze. `Ability` says so, the settings show why in the place of the switch, and `ScreenOff` does not try.
- `DhizukuAccess` talks to Dhizuku only to ask for permission and for the scope. From then on Android obeys Frostnap directly.
- `AppsInUse` finds the open app with the usage access of Android, which the person has to allow. Without it, or while something plays audio, the screen turning off freezes nothing.
- `OwnerActions` is the only way out. It unfreezes everything, `OwnerService.leave` looks for anything that is still held, and only then Frostnap stops being the owner.

## Freezing an app

```text
tap ─► FreezeActions ─► Freezer ─► RecordStore: what the app was like, on the disk
                           └─────► PrivilegedService: checks again, then freezes
```

- `Freezer` makes one change at a time, and a whole profile is one change. It writes the record **before** it asks the service to freeze, and removes the entry of each app that the service refuses.
- All the apps of a change go in one call, and each one has its own answer. If Android refuses the call because of one app, the service tries them one by one.
- `PrivilegedService` trusts nothing it receives. It checks the package name, reads again who is protected, and confirms the result with the system. If a step fails, it gives back what it had changed.
- To suspend, it restricts the apps in the background, suspends all of them in one call, and then closes them, which is the slow part. To disable, it closes the app and changes its enabled state. To hide, which the shell cannot, it closes the app and marks it as hidden.
- `RoleReader` finds the launcher, the keyboards, the phone app and the others that are never frozen, and `ProtectedApps`, in `:core`, says why. When it cannot tell which keyboards are in use, it protects all of them.
- When the app opens, or when any package changes, `Freezer.refresh` compares the record with the system. An app unfrozen by something else gets back its background setting, and leaves the record.
- `SystemCalls` has every call that is not public. They are found by name, and the arguments of the suspend call are filled by type, because their number changed in Android 15.

The record is `frozen.json`, separate from the settings. If it is damaged, a copy stays next to it as `frozen.json.damaged`.

## Profiles

A profile is a name, a color, a mode and a list of apps, and lives in the settings. Whether it is active is in the record, next to what it froze, so both are always written together.

- The person chooses one profile, or none. `Freezer.choose` compares it with what is frozen: it gives back what only the one before asked for, and freezes what is missing. An app that both freeze in the same way is not touched.
- The ones that wait for the screen are added to it. `byScreen`, in the record, says which ones leave when the screen turns on. The charger, the battery and other apps may choose a profile with the screen off, and then those stay until it turns on.
- While something that a profile froze cannot be unfrozen, the profile stays active, so it can be asked again.
- Each entry of the record says if the app was frozen by hand or by a profile. `heldOnlyBy`, in `:core`, finds the apps that only one profile keeps frozen: those are the ones it gives back.
- Changing an active profile unfreezes what leaves it and freezes what comes in. A new mode freezes the apps again. An app that two active profiles ask for keeps the mode it was first frozen with.
- An app that cannot be unfrozen stays in the profile, and the profile cannot be deleted until it is free.
- An app unfrozen on its own stays free until its active profile freezes again, and then it goes back to it.
- With `onScreenOff`, a profile can also ask for Doze and for the radios. `Settings.forcesDoze` and `Settings.turnsOff` add that to what is chosen for all, and the rest of the app only reads those two.

## Opening an app only for now

```text
tap ─► Freezer.open: note on the disk ─► unfreeze ─► OpenedService ─► the app opens
OpenedService ─► every 5 seconds: who is in use ─► left for 30 seconds ─► Freezer.closeOpened
```

- The note is `opened`, in the record, with the mode and the reason that the app had. It leaves when the system says that the app is frozen, when the person chooses to keep it free, or when the profile that froze it is not active any more. So the app is not forgotten when something stops in the middle.
- `OpenedService` is a foreground service that only lives while there is a note. It starts again with the phone and with the app, and without access it waits.
- `LastUse`, in `:core`, counts the time of each app. With the screen off, only the ones that play audio count as in use.
- A device owner only knows which app is open with the usage access. Without it, the app freezes after the screen turns off.
- The update window takes these apps too, and freezes them when it closes.
- `ProfileShortcuts` also makes the icon of an app. `SwitchActivity` gets the tap, and `AppOpening` decides if the app has to be unfrozen first.

## When the screen turns off

```text
screen off ─► ScreenService ─► ScreenOff: wait ─► who is in use ─► Freezer ─► Doze
screen on  ─►       └────────► ScreenOff: end Doze ─► unfreeze the profiles that ask for it
```

- `ScreenService` is a foreground service, because Android only tells about the screen to an app that is running. It runs while Doze or a profile needs the screen or the power, and starts again after a restart or an update. It hands the events to `ScreenOff` one at a time.
- `ScreenOff` has the order and the reasons, and knows nothing about Android, so unit tests can turn the screen on between any two steps. Before each step it checks if the screen is still off.
- `DeviceIdle`, in the privileged process, forces Doze and lets go of it in the same call. With the screen off and no charger, the phone stays in Doze, and from then on Android ends it by itself when the screen turns on, even if Frostnap is gone.
- With the charger connected, Android would wake up at once, so Doze is not asked for.
- On some phones Shizuku stops with the screen, and something starts it again seconds later. When the access is lost in the middle, `ScreenOff` keeps what was done, and goes on in the same line of the history when it is back. `ScreenService` keeps the phone awake for up to 35 seconds for that, only if the access was there a moment before. After the fourth loss it stops trying until the next time, because the work itself may be what ends Shizuku, as when that needs the Wi-Fi. The same goes for unfreezing when the screen turns on.
- When the phone moves, Doze ends. `ScreenService` hears about it and asks again after 1, 5, 15, 30 and 30 minutes, and then no more until the screen turns on, so that a phone in a pocket does not spend its battery on trying. It leaves the maintenance moments of Android alone.
- A profile that is unfrozen with the screen is only unfrozen if the screen froze it. One that the person chose stays, also when they chose it in the meantime.
- The app on the screen and the ones that play audio are not frozen. If the system does not say which ones they are, nothing is frozen.
- `HistoryStore` keeps the last 100 times in `history.json`. Each one is written before Doze is asked for, so if the app is closed in that instant, it knows that there may be a Doze to end. The time in Doze counts only what Frostnap saw.

### Exceptions

- `holdFor`, in `:core`, says what the sequence waits for: a call, always, and the music, the shared connection and the charger when they are chosen. The sequence looks before it freezes, before it enters Doze, and each time it would enter it again.
- `UseReader` reads all of it without a permission and without Shizuku: the audio mode tells about calls, also the ones made through the internet, and a notice that Android keeps tells about the shared connection.
- While it waits, nothing runs. Android tells `ScreenService` when something changes, and the sequence goes on after 10 seconds without a reason to wait, so that the silence between two songs is not taken for the end. It goes on from where it stopped, in the same line of the history.
- `switchesToKeep`, in `:core`, names the radios that have to stay on while the connection is shared or an app plays.

### Radios, sensors and battery saver

```text
screen off ─► profiles are frozen ─► Switches: note on the disk ─► change ─► read it back ─► Doze
screen on  ─► Switches: the last one first ─► change ─► read it back ─► remove the note ─► end Doze
```

- `Switches` keeps what it changed in `switches.json`. Something that was already off never enters that file, so it stays off. One that Android does not change is given back at once, and the history says so.
- A note leaves the file only after the system says that the switch is back. Without Shizuku it waits, and `ScreenService` runs for as long as a note is there, even if nothing is chosen any more. It starts with the phone and with the app.
- To give back, `Switches` asks for all of them at once and waits later, so a slow Bluetooth does not hold the Wi-Fi.
- If someone turns a switch on by hand in the meantime, that choice stays.
- `SwitchCommands`, in the privileged process, has the command of each one. The sensors have no command, and use the call behind the "Sensors off" tile of the developer options.
- With the charger connected, the battery saver is left alone, because Android refuses it. `Switches.turnOff` receives what to leave alone, and when to stop.


## Apps in Doze, and what it did

- `Exemptions` shows the list of Android (`deviceidle whitelist`) and keeps no copy. Every change reads the list again. The apps that Android marks as `system` are shown and cannot be changed. The ones marked only as `system-excidle` still sleep in deep Doze, so they are not in the list.
- `Silence` hides the notifications of the chosen apps with the restriction that Android has for apps that distract (`setDistractingPackageRestrictions`). Android keeps the notifications, without a sound, and shows them when the restriction ends. The app is not closed and keeps its permission.
- The restriction outlives a restart, so the number of each app is in `silence.json` before it changes, and leaves the file only when Android says that it was given back. That happens when Doze ends, when the screen turns on, and when access returns with the screen on, also if nothing else needs Frostnap by then.
- `DozeWork` is what `ScreenOff` calls right before Doze and when it ends. Anything that is changed only during Doze can be one.
- `StatsWatcher` measures by what Android tells to every app, also when Frostnap did not ask for that Doze, and lives as long as `ScreenService`. `DozeStats`, in `:core`, adds it up by day and keeps 30 days in `doze-stats.json`. Maintenance windows are counted apart and are not time in Doze, as in the battery report of Android. If the process ends with the screen off, only what was seen until then counts.
- The history is saved as text where the person chooses, in the window of Android for that. `toText`, in `:core`, writes package names, times and results, always in English, and leaves out the names of the profiles.

## Updating the apps

A store cannot update an app that is frozen, and deep Doze stops its downloads. So the apps are free for a while, and that while is the update window.

- `UpdateReminder` sets one exact alarm for the next day, which also arrives in Doze. `UpdateReceiver` shows the notification, and sets the alarm again after a restart or when the clock changes. The time of the next reminder is on the disk, so one that was missed with the phone off comes when it starts.
- `UpdateActivity` is what a tap opens. It starts `UpdateService`, waits for Shizuku, opens the window, and only then opens the store. Without access, nothing changes and it says why.
- The window is in the record of `Freezer`, with every app that was frozen and how. It is on the disk before the first app is unfrozen, so a restart at any moment still ends with the apps frozen. The profiles stay active.
- `UpdateService` runs while the window is open. It hears about every installation, also of other stores, and closes the window 5 minutes after the last one, with the screen off. An installation that stops in the middle keeps it open for 30 minutes at most. An app that plays audio gets 5 more minutes. An alarm every 15 minutes brings the service back if Android closes it.
- While the window is open, `ScreenOff` does nothing, and a profile that is changed only freezes its new apps when the window closes. When it closes with the screen off, `ScreenOff` has its turn.
- `Store` knows the page of each store that lists the updates. Neither is documented, so without it the main page opens, and a store that is not installed is not offered.

## Starting a profile without opening the app

```text
charger, battery ─► ScreenService ─► PowerWatch ─► PowerTriggers ─► PowerStore, and then Freezer
tile ─► SwitchTile ─────────┐
shortcut ─► SwitchActivity ─┴► ProfileSwitch: wait for the access ─► FreezeActions ─► Freezer
```

- `PowerMemory`, in `:core`, compares each reading of the power with the last one and says which profiles start. When there are several, the first of the list is chosen. The battery fires when it crosses the limit of a profile, and again only after it was above that limit.
- The last reading is in `power.json`, and is written **before** anything is frozen. A restart of the app or of the phone does not repeat a change, and a change that came without access is lost instead of arriving late. When no profile waits for the power, the reading is forgotten, so the next one is where it starts.
- `PowerWatch` only listens to `ACTION_BATTERY_CHANGED`, which has the charger and the level together. It is registered only while a profile needs it.
- As with the screen, the app that is open and the ones that play audio are left alone, and nothing is frozen if the system does not say which ones they are.
- A tap on the tile or on a shortcut may be what starts the process, and Shizuku needs a moment to hand its connection over. `ShizukuAccess.await` waits up to a few seconds, and then says what is missing.
- Without access, the tile says it under the name of the profile, and a tap opens the app. The shortcut says it in a short message and opens the app too. For the charger and the battery, the notification of the service does.
- `SwitchActivity` shows nothing and is not exported: Android opens a shortcut as the app that made it. It is in a task of its own, so that it does not close the screens of the app.
- `ProfileShortcuts` follows the profiles. A new name or color changes the shortcut, and the one of a deleted profile stays in gray, because Android does not let an app remove it.

## The first use

Three steps, in `ui/start`: choose the access, see that it works, and make the first profile. They can be skipped.

- `firstUse`, in the settings, is on only in a phone without a settings file and without a record of frozen apps. An older file does not have the field, so an update never brings the steps up. Having a profile ends them for good.
- `accessChoices` is the list of the first step. Another way of access is another entry. The second step shows the same card as the home screen.
- `UsageCalls`, in the privileged process, asks Android when each app was last used. The ADB user may read it, so the person has no permission to give. An app that works in the background with a notification, like one that plays music, counts as used.
- `rarelyUsed`, in `:core`, suggests what was not used for 30 days, the longest first, and at most 10 apps. Android forgets the use when it is reset, so it only counts the days it remembers, and a new phone gets no suggestions. What is protected or part of the system never comes up. Nothing of it is kept.

## Requests from automation apps

```text
provider call or query ─► AutomationProvider ─► user identifier of the caller ─┐
intent ─► AutomationActivity ─► package that started it ───────────────────────┴► Automation ─► FreezeActions ─► Freezer
```

- Both are exported, and both only carry a request to `Automation`, which answers `refused` before it looks at anything else. What an app that is not allowed gets does not depend on what it asked. [automation.md](automation.md) has the names and the answers.
- `Callers` asks Android for the packages behind a user identifier and for the SHA-256 of their certificates. `AutomationSettings`, in `:core`, compares them with what the person allowed. The shell, the system and other people on the phone are always refused.
- `AutomationActivity` never reads the extras of the intent. The referrer that Android hands over is the package that it checked, but the caller can write another one in the extras, so the intent is replaced before the referrer is read.
- Only one change runs at a time, and the others get `busy`. The permission is checked again after the wait for Shizuku.
- The apps in use are left alone, as with the charger.

## Backup and import

```text
file or copied list ─► BackupReader: whose is it, is every value right ─► Backup ─► plan: what would change ─► screen ─► apply
```

- `BackupReader`, in `:core`, accepts three kinds of file and refuses anything else with a reason. The files come from outside: they have a limit of 1 MiB and of 32 levels, and one wrong value refuses all of it.
- `OwnFile` writes the settings as they are, inside a file with the name of the app and the number of the format. A new option goes along by itself, but one with a range needs its line in `isValid`, and a name in `ChangedOption` to be shown.
- `EnforceDozeFile` has one table with every option of EnforceDoze: what it becomes, or what is lost without it. When Frostnap gets that option, only its line changes.
- `HailFiles` reads the list that Hail copies, which has no tags, and its own `apps.json` and `tags.json`, which only root can reach. Hail saves no backup file.
- `Backup.plan` compares it with the phone. Nothing that the person has is deleted, and an active profile does not change, so importing never freezes or unfreezes. `Backups` works it out again when the person confirms, in the turn of `Freezer`, because a profile may have become active since.
- The test files follow what the code of the last three versions of each app writes.

## Behavior of Android and Shizuku to know about

- **A hidden app is missing from every normal list**, also for the privileged process. It is only in the list that includes removed packages, where it still counts as installed.
- **Only some exceptions cross from the privileged process to the app.** With any other, the app gets an empty answer, as if the call had worked. `PrivilegedService` turns them into one that crosses.
- **The Shizuku library forgets its listeners** right after it reports that the service died. A new connection asked for inside that notice is lost, so `ShizukuAccess` waits for the next turn of the main thread.
- **A service that dies while it is starting** stays registered in Shizuku for 30 seconds. Connecting again can take that long.
- **A coroutine on the main thread can start before `launch` returns.** `PendingStep` keeps each step before starting it, so an old time limit cannot end a new connection.
- **Minifying removes fields that nobody reads.** A reference that only has to stay alive must be read somewhere, as in `ShizukuAccess.refresh`.
- **Android 12 to 14 can take 10 seconds to save a new permission.** The tests wait before they restart the device.
- **Opening an app in the instant Shizuku starts** can leave `am start -W` waiting forever. The tests wait 3 seconds after starting Shizuku.

- **An app can carry a mark that exempts it from suspension**, since Android 14 (`SYSTEM_EXEMPT_FROM_SUSPENSION`). Android then refuses to suspend it, without an error.
- **Android suspends a whole list of apps in one call.** It continues when it refuses one of them, and answers with the names it refused, including those that are not installed. Closing the apps takes much longer than suspending them.
- **A forced Doze does not end when the screen turns on, but it does when the phone moves.** The first needs `unforce`. After the second, the phone is awake and Android still says that it is forced, so the state to read is the one of deep Doze.
- **On the lock screen, Android can wait for the phone to be unlocked** before it ends a Doze that is not forced. Ending a forced one does not wait.
- **Android 12 and 12L do not tell the ADB user which app plays audio** in the call for it. The report of `dumpsys audio` does.
- **A tile that is unavailable takes no taps.** That is why the tile of Frostnap is only off when something is missing.
- **Android gives up on a tile whose app dies several times in a row**, until the panel rests for a while. The tests of the tile close the app as few times as they can.
- **Android repeats the last `ACTION_BATTERY_CHANGED`** to whoever registers for it, and only what was saved tells if it is a change.
- **Each access has its own lock on an app.** What the device owner suspended or hid stays so for the ADB user, and the other way around, without an error. An owner that leaves does not take its locks away: an app that it suspended stays suspended, and on Android 12 a hidden one stays hidden.
- **A suspended app is not closed.** As the ADB user, Frostnap closes it. A device owner cannot, so an app that was running ends when Android wants.
- **The battery saver comes back after the charger.** Android turns it off while the phone charges and remembers to turn it on again (`low_power_sticky`). Meanwhile, the command to turn it off does nothing, so that memory has to be cleared too.
- **Mobile data has a setting for each SIM card**, and its name changes with them. The phone service knows which one is in use.
- **Android 12 and 12L have no `cmd bluetooth_manager`.** There, `svc bluetooth` does the same.
- **The mode `POST_NOTIFICATION` of the app operations does not stop a notification**, neither on Android 12 nor on 16. Hiding it with the restriction for apps that distract works on both.
- **Android takes a while to write the state of the packages to the storage.** The tests wait before they restart the device.

## Settings

They are in one JSON file, written with Jetpack DataStore. `SettingsCodec`, in `:core`, reads and writes it. Fields it does not know are ignored, so an older version of the app can read a newer file. If the file is damaged, the app goes back to the defaults instead of failing to open, and a copy stays as `settings.json.damaged`.

## What the app does not have

No internet permission, no trackers, no ads and no proprietary libraries. A test reads the installed package and fails if the internet permission appears.

It does ask for `QUERY_ALL_PACKAGES`, because the list has to show every app that can be frozen. Packages without code, such as the ones that only change how the system looks, stay out of it: they never run.
