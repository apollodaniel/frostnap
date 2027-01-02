# Changelog

What changes for people who use Frostnap. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.1] - 2027-01-02

### Fixed

- When Shizuku stops as the screen turns off and starts again by itself, Frostnap now finishes its work: it freezes the apps and enters Doze as soon as the access is back. Before, it could do nothing until the next time.
- When Shizuku stops as the screen turns on, the profiles that end with the screen are unfrozen as soon as it is back. Before, they could stay frozen.
- Frostnap no longer closes when Shizuku stops in the very moment in which it connects.
- A try at Doze that was waiting for its time is not forgotten when Shizuku starts again.
- The history has one line for each time the screen turned off, also when the access was lost in between, and says that it waited.

### Changed

- The history saved as text also says what was waited for.

## [0.1.0] - 2027-01-02

The first version.

### Added

- A profile can save battery by itself with the screen off: it enters Doze, with the sensors off too unless you say no, turns off the radios you choose and turns on the battery saver. Everything goes back to how it was when the screen turns on.
- Open a frozen app only for now. It freezes again 30 seconds after you leave it, or when its audio ends. The app can also have an icon on the home screen that stays there when the app is disabled.
- A guided first use, in three steps: the access, a check that it works, and the first profile, with the apps you have not used for a while on top. You can skip it.
- Exceptions with the screen off: nothing happens during a call, and it goes on when the call ends. You can have it wait also for the music, a shared connection or the charger, and have the open app frozen too. The history says what it waited for.
- Import from Hail and EnforceDoze. You see what comes in, what has no equivalent and what is not installed before anything changes, and importing freezes nothing. Hail only lets its list of apps out, without the tags, unless you have root.
- A copy of your profiles and settings in a file, to bring back later or on another phone.
- Root access, as another choice next to Shizuku. It starts by itself after a restart, and it can also hide apps. Your profiles and frozen apps stay when you change from one to the other.
- Frostnap as the device owner, or through Dhizuku: freezes apps with nothing to start after a restart. A guide has the steps and the limits. This access cannot force Doze.
- When the screen turns off: also turns off the ones you choose among Wi-Fi, mobile data, Bluetooth, location and the sensors, and turns on the battery saver. With the screen on, each one goes back to how it was, also if Frostnap was closed or the phone restarted in between.
- The apps that escape Doze, in the same list as in Android. The ones that came with the phone are marked and protected.
- Apps that stay silent in Doze: their notifications are hidden, and appear when the screen turns on or Doze ends.
- Statistics of the last 30 days: time in Doze, maintenance windows, and battery used with the screen off. They stay on the phone.
- The history can be saved as text, to go with a bug report. It has only package names, times and results.
- A daily reminder to update your apps. One tap unfreezes them and opens the Play Store or Droid-ify, and they freeze again by themselves 5 minutes after the last update.
- Tasker, MacroDroid, Automate and other apps can choose your profiles. It is off until you turn it on, and only the apps you allow are accepted.
- A quick settings tile that chooses a profile, or goes back to none, and shows its state.
- Shortcuts on the home screen, one for each profile you want there. They say when an app stays frozen because of something else.
- Profiles that are chosen when the charger is connected or disconnected, or when the battery falls below a percentage.
- When the screen turns off: freezes the profiles you choose, except the apps in use or playing audio, and then enters deep Doze. You choose how long to wait, and if a profile is unfrozen when the screen turns on.
- A history of what happened each time the screen turned off, with the reason for what was left alone.
- Profiles: groups of apps, each with its own color and mode. You choose one at a time, and only what is different from the one before is frozen or unfrozen. "None" brings everything back. An app can be in several, and a frozen one can be opened from there. A button makes a copy of a profile, to change only what differs.
- A list of your apps, with search. One tap suspends an app or brings it back, and the details of each app can disable it instead.
- Apps the phone cannot do without are protected, and apps frozen by something else are left alone.
- Connection to Shizuku. The home screen says what is missing and offers the one step that helps.
- Light and dark themes, with the colors of the wallpaper.
- English and Brazilian Portuguese.

[Unreleased]: https://github.com/apollodaniel/frostnap/compare/v0.1.1...main
[0.1.1]: https://github.com/apollodaniel/frostnap/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/apollodaniel/frostnap/releases/tag/v0.1.0
