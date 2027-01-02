# Decisions

Why Frostnap works the way it does. [architecture.md](architecture.md) shows where each part lives, and [roadmap.md](roadmap.md) what is still to come.

## Access

**Shizuku comes first.** It gives the access of ADB on a phone without root, which is what most people have. Root is the other choice, behind the same interface. The device owner, which is also what Dhizuku shares, can only freeze, but has nothing to start after a restart. The person chooses: Frostnap suggests one, but never changes it by itself, because a phone that quietly lost an access is a phone with apps that nobody can unfreeze.

**As the device owner, Frostnap unfreezes before it leaves.** Nobody else can undo what an owner froze, so there is no way to skip it. The same happens before a change between the owner and Shizuku or root.

**Dhizuku only gives a scope.** Its library can also run code in the process of the owner. Asking Android once for the scope to freeze is less access, and it goes on working when Dhizuku is closed.

**Privileged work runs in a user service.** Shizuku can also start loose commands with `newProcess`, but plans to remove it. A service has typed calls, and each call returns an answer that the app checks.

**One privileged call at a time.** They wait in one queue. Freezing and Doze depend on order, and two threads could undo each other's work. The exception is giving back the radios and the sensors, which do not depend on each other and have to return fast.

**System calls before shell text.** When there is no equivalent call, a package name is checked in `:core` before it goes into a command.

## Freezing

**Suspend is the default mode.** The app keeps its place and its data, and only turns grey. Disabling makes it disappear from the launcher, which surprises people. The mode belongs to the profile, so both can be in use.

**Only what Frostnap froze is unfrozen.** One record says which app was frozen, how and when. Other tools suspend apps through the same shell user, so the state of the system alone does not say who did it.

**An app leaves a profile unfrozen.** Hail has a report of apps that could not be suspended again after they were taken off its list ([Hail#412](https://github.com/aistra0528/Hail/issues/412)).

**Some apps can never be frozen:** Frostnap, Shizuku, the launcher, the keyboard, the phone app and essential system packages. Without them, the phone may have no way to undo it. The same goes for the accessibility services in use, because someone may need one to reach the button, and for the apps that administer the device.

**Android's exemption from suspension is respected until the person says otherwise.** Some apps have a mark that makes Android refuse to suspend them. Frostnap did not put it there, so it explains what is going on and offers a button that clears the mark.

**Hiding needs root or a device owner.** The shell user cannot hide apps, so the choice only shows up where the access allows it.

**An app can be open only for now.** It freezes again 30 seconds after the person leaves it, which is enough to copy something from another app and come back. Audio keeps it open, and the screen turning off counts as leaving. To find out, Frostnap asks every 5 seconds which app is open, because Android has no notice for it. It only asks while there is such an app.

**An icon of Frostnap opens a frozen app.** The home screen takes away the icon of an app that is disabled or hidden, and no other app can put it back. A shortcut of Frostnap stays, because it belongs to an app that is never frozen.

## Screen off and Doze

**Freeze, then Doze.** Android holds background work during Doze, so freezing has to finish before it starts. This is the main reason to have both functions in one app.

**A foreground service runs the sequence.** A scheduled job would wait for Doze to end.

**Doze is never left forced.** Frostnap forces it and lets go at once. The phone stays in Doze, and Android itself ends it when the screen turns on, so a crash of Frostnap cannot leave the phone asleep. The price is that there is no Doze while the phone charges, when it matters less.

**When in doubt, do not freeze.** If the system does not say which app is in use or playing audio, the screen turning off freezes nothing, and the history says so.

**A call always holds the sequence.** It is the one exception that is not a choice. The others are off at first, and then only the app that plays is left alone.

**Exceptions wait for a notice of Android.** Asking every few seconds would keep the phone awake, which is what Frostnap is there to avoid.

**The Doze state is read by whole words.** `IDLE_MAINTENANCE` contains `IDLE`, but the phone is awake in it.

**Write first, change after.** Before Frostnap changes something in the system, the old value goes to disk. If the app is closed in the middle, it still knows what to give back.

## Starting a profile

**One profile is chosen at a time.** Choosing another one changes only what is different: the apps that both have are not touched. Buttons to freeze and unfreeze each profile left the person to work out what two of them together would do. "None" is in the list with the others, and unfreezes what the profile froze. An app frozen by hand stays frozen.

**With the screen off, profiles are added.** The ones that wait for the screen come on top of the chosen one, and leave when it turns on, so the phone is again as the person left it. The charger, the battery and other apps choose a profile, as a tap does.

**Each change of the charger or the battery counts once.** What was last seen goes to the disk before anything is frozen. If the change cannot be answered, it is lost: an app frozen late, when nobody expects it, is worse.

**Only a tap may close the app in use.** The charger and the battery leave it alone, as the screen does. The app, the tile and the shortcut freeze everything, because the person has just asked for it.

**Other apps come in through a provider or an activity, and not through a broadcast.** A receiver cannot tell who sent a broadcast: only since Android 14, and only if the sender agrees. For a provider, Android gives the user identifier of the caller, and for an activity it checks the package that started it, on every version from 12 on. Tasker and Automate can use the first, and MacroDroid the second.

**An allowed app is its packages and its signature.** Apps that share a user identifier look the same to Android, so they are allowed together or not at all. A secret word in the request was left out, because whoever reads it once can use it.

**The radios do not depend on Doze.** They turn off with the screen also while the phone charges, or with Doze not chosen. Each one is off by default.

**A profile can also ask for Doze and the radios.** It adds to what is chosen for all, and never takes anything away, so the order and the way back are the same. What it turned off returns with the screen even if its apps stay frozen. Doze comes with the sensors off, which is the strongest one, and no app is chosen for the person.

**What is off is noted until it is back.** Without Shizuku, as after a restart, the radios stay off until it starts, or until someone turns them on by hand. Shizuku without root needs Wi-Fi to start, so the person may have to turn it on first.

**Silent in Doze means hidden, and not blocked.** Blocking loses the notifications that come in the meantime, and needs a permission of the app to be taken away. Android can hide them and show them later, and that is one number to give back.

**The list of apps that escape Doze is the one of Android.** A second list could disagree with it. What came with the phone is not changed, because Android may need it awake.

**A night counts for the day it ends on.** The statistics are by day, and the battery used in one time with the screen off cannot be split between two.

## Updates

**The update window needs one tap.** The notification unfreezes the apps and opens the store. When the installations end, the window closes by itself.

## Distribution

**One APK for every source.** The releases page, F-Droid and IzzyOnDroid give the same file, with the same signature. With a key for each store, changing from one to another would mean uninstalling the app and losing what it knows about the frozen apps.

## Data and privacy

**One JSON file and no database.** The app has few settings, and a file with a version number is easy to migrate, export and read.

**An import shows everything first, and takes nothing away.** What another app has and Frostnap does not is on the list, by name. Profiles are added, or changed when the copy is of Frostnap itself. One that is active stays as it is, so that importing never freezes or unfreezes an app.

**A file with one wrong value is refused.** To bring only a part of it would leave the person without knowing which one.

**No internet permission.** The app cannot send data anywhere, and anyone can check it in the manifest. For the same reason there are no trackers, and proprietary libraries are not accepted.

**The use of the apps is read once and not kept.** It only serves to put the apps that are rarely used first in the first profile. None of them is chosen for the person: an app can be opened little and still matter, like one that receives codes.

**Android 12 is the oldest version.** It is the first with dynamic colors, and every supported version is tested on each change to the app.

## Interface

- The state comes first. When the app opens, it shows if everything works and, if not, the one step that is missing.
- Colors come from the system and show state. They are not decoration.
- Each screen has one main action, within reach of the thumb.
- Texts say the effect before the technical name: "Restricts the app in the background", with the name of the permission in the details.
- Freezing offers an undo. An action that cannot be undone asks first.
- Screen readers, text at 200%, wide screens and right-to-left languages work on every screen.
- No invented percentages, red alarms, ads, requests for a rating, or notifications to say that all is well.
