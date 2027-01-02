# Frequently asked questions

## What does it mean to freeze an app?

Android stops the app from running and from showing notifications until you unfreeze it. Its data stays. There are three modes: **suspend**, the default, keeps the icon in gray; **disable** takes the app out of the launcher; **hide**, with root or as the device owner, does the same and the app looks as if it were not installed. The device owner cannot disable.

## An icon is gone from my home screen after unfreezing. Where is it?

In the list of all apps, from where you can put it back. When an app is disabled or hidden, the home screen takes its icon away for good, and no other app can put it back. Suspend keeps the icon where it is, so prefer it for what you have on the home screen. The details of each app in Frostnap can also put an icon there that stays, and opens the app while it is frozen.

## Why can some apps not be frozen?

Without the launcher, the keyboard, the phone app, Shizuku or parts of Android, the phone could be left with no way to undo it. The list says the reason for each one.

## What does "Frozen by something else" mean?

Another app, a computer or Android itself froze it. Frostnap only unfreezes what it froze, so use what froze it, or the commands in [Uninstall](install.md#uninstall). It also happens after the data of Frostnap is cleared, because the record of what it froze goes with it.

## Android does not let an app be suspended. Why?

Since Android 14 an app can have a mark that exempts it from suspension. The details of the app in Frostnap have a button that removes the mark. You can also disable the app instead.

## What is Doze?

It is Android's own deep sleep: with the phone still and the screen off, apps lose network access and wait for short maintenance moments. Android takes a long time to get there. Frostnap asks for it as soon as the screen turns off.

Frostnap does not do it while the phone is charging. Picking up the phone can also end it. Frostnap then asks for it again a few times, with more time between them, until the screen turns on.

## Will I miss messages?

A frozen app shows nothing until it is unfrozen, so do not freeze messengers you count on. During Doze, high priority messages still arrive, because Android lets them through.

## Do alarms still ring?

Yes. The alarms of the clock app work in Doze. Do not freeze the clock app.

## Why does it need Shizuku?

Freezing other apps and forcing Doze are reserved for the system. Shizuku gives Frostnap the same access a computer has through ADB, without root and only after you allow it.

## Can it work without Shizuku?

To freeze apps, yes: as the device owner, or through Dhizuku. Both go on working after a restart. Becoming the device owner needs a computer once and a phone with no accounts for a moment. Settings, Access, Device owner has the steps and the limits. Forcing Doze still needs Shizuku or root.

## Shizuku stopped after a restart. Is that a bug?

No. Without root, Android stops it. See [the install guide](install.md#1-install-and-start-shizuku) for how to make it start again by itself.

## Shizuku stops when the screen turns off. What can I do?

Some phones change the USB mode when the screen locks, which restarts ADB and ends Shizuku. In the developer options of Android, set the default USB configuration to no data transfer.

If something starts Shizuku again, as some versions of it do by themselves, Frostnap goes on from where it stopped, and the history says that it waited for the access. If Shizuku only comes back after you unlock the phone, nothing can be done with the screen off.

## Can Frostnap update my apps for me?

Not entirely. Google Play has no public way for another app to say "update everything". What Frostnap has is a daily notification, if you want it: one tap unfreezes your apps and opens the store, and 5 minutes after the last installation everything freezes again.

## I restarted the phone and the Wi-Fi is off

If you chose to turn it off with the screen and the phone restarted in the middle, Frostnap gives it back as soon as Shizuku runs. To start Shizuku through wireless debugging, turn the Wi-Fi on first. Frostnap leaves it on.

## Can I use it together with Hail or EnforceDoze?

It is better not to. Without root, Android sees all of them as the same source, so one can undo what the other did.

## How do I bring my apps and settings from them?

In **Settings → Backup and import**. You see what comes in, and what has no equivalent, before anything changes.

- **EnforceDoze:** save a backup in its advanced settings, and choose that file. Its list of apps becomes a profile that freezes while the screen is off.
- **Hail:** it has no backup file, but it copies a list of apps. Open a tag, choose **Export visible** in the menu, and paste the list in Frostnap. Each list becomes a profile, which you can rename. With root, you can choose its `apps.json` and `tags.json` together instead, and each tag becomes a profile with its name.

Then unfreeze your apps in the other app and turn it off.

## I uninstalled Frostnap and an app is still frozen

See [Uninstall](install.md#uninstall).

## Why is it not on Google Play?

It is not planned. The app comes from the releases page. The project is being made ready for F-Droid, but there is no date for it.
