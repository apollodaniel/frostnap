# Frequently asked questions

## What does it mean to freeze an app?

Android stops the app from running and from showing notifications until you unfreeze it. Its data stays. There are two modes: **suspend**, the default, keeps the icon in gray; **disable** takes the app out of the launcher.

## What is Doze?

It is Android's own deep sleep: with the phone still and the screen off, apps lose network access and wait for short maintenance moments. Android takes a long time to get there. Frostnap asks for it as soon as the screen turns off.

## Will I miss messages?

A frozen app shows nothing until it is unfrozen, so do not freeze messengers you count on. During Doze, high priority messages still arrive, because Android lets them through.

## Do alarms still ring?

Yes. The alarms of the clock app work in Doze. Do not freeze the clock app.

## Why does it need Shizuku?

Freezing other apps and forcing Doze are reserved for the system. Shizuku gives Frostnap the same access a computer has through ADB, without root and only after you allow it.

## Shizuku stopped after a restart. Is that a bug?

No. Without root, Android stops it. See [the install guide](install.md#1-install-and-start-shizuku) for how to make it start again by itself.

## Can Frostnap update my apps for me?

Not entirely. Google Play has no public way for another app to say "update everything". What is planned is a daily notification: one tap unfreezes your apps and opens the store, and when the installations end everything freezes again.

## Can I use it together with Hail or EnforceDoze?

It is better not to. Without root, Android sees all of them as the same source, so one can undo what the other did.

## I uninstalled Frostnap and an app is still frozen

See [Uninstall](install.md#uninstall).

## Why is it not on Google Play?

It is not planned. The releases page comes first, and F-Droid later.
