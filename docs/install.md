# Install Frostnap

Frostnap needs Android 12 or newer and [Shizuku](https://shizuku.rikka.app/). Root is not needed. If your phone has it, see [With root](#with-root). To only freeze apps, Frostnap can also be [the device owner, or use Dhizuku](faq.md#can-it-work-without-shizuku).

> [!NOTE]
> There is no release yet. Until then, the only APKs are test ones: the [nightly](https://github.com/apollodaniel/frostnap/releases/tag/nightly) build of `main`, and the ones attached to [pull requests](https://github.com/apollodaniel/frostnap/pulls). They are called Frostnap Preview and signed with a key that anyone can use, so do not give them root or make them the device owner on the phone you use every day.

## 1. Install and start Shizuku

1. Install Shizuku from its [releases page](https://github.com/RikkaApps/Shizuku/releases), F-Droid based stores or Google Play.
2. Open it and follow **Start via Wireless debugging**. It needs Wi-Fi and the developer options.
3. Shizuku must say that it is running.

Without root, Android stops Shizuku when the phone restarts. Since Shizuku 13.6.0, on Android 13 or newer, it can start again by itself on a trusted Wi-Fi network. If you do not use that option, start it again after each restart.

## 2. Install Frostnap

1. Download the APK from the [releases page](https://github.com/apollodaniel/frostnap/releases).
2. Open it and allow the installation if Android asks.
3. Open Frostnap. The first screen says what is missing, one step at a time.
4. Tap **Allow access** and confirm in the Shizuku window.

### With root

Shizuku is not needed. Open **Settings → Access** in Frostnap, choose **Root**, and allow Frostnap when the app that manages root asks. If it does not ask, open it, allow Frostnap there, and tap **Try again**. From then on, Frostnap starts by itself after a restart.

## 3. Turn off Hail and EnforceDoze

If you use one of them, unfreeze your apps there and turn off its automatic features before you use Frostnap. Two apps changing the same things undo each other's work.

Frostnap can [bring your apps and settings](faq.md#how-do-i-bring-my-apps-and-settings-from-them) from both. Do it before you uninstall them.

## Updates

Install the new APK over the old one. Your settings stay. To get a notice of each version, use **Watch → Custom → Releases** on GitHub, or an app such as [Obtainium](https://github.com/ImranR98/Obtainium).

## Uninstall

If Frostnap is the device owner, open Settings, Access, Device owner in it and stop being the owner first. Android does not uninstall an owner.

Unfreeze everything in Frostnap **before** you uninstall it. An app that was frozen stays frozen without it.

If you already uninstalled it, these commands bring an app back, from a computer with ADB:

```bash
adb shell pm unsuspend com.example.app
```

```bash
adb shell pm enable com.example.app
```

An app that was hidden needs root:

```bash
adb shell su -c "pm unhide com.example.app"
```

This one lets a suspended app work in the background again:

```bash
adb shell cmd appops set com.example.app RUN_ANY_IN_BACKGROUND default
```

## Phones that need more attention

Some brands stop background apps on their own. If Frostnap stops working after a while, remove it from the battery restrictions of the phone. [Don't kill my app!](https://dontkillmyapp.com/) has the steps for each brand.
