<div align="center">

# Frostnap

**Freeze the apps you don't use. Put the phone to sleep when the screen turns off.**

[![CI](https://github.com/apollodaniel/frostnap/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/apollodaniel/frostnap/actions/workflows/ci.yml)
[![License: GPL-3.0](https://img.shields.io/github/license/apollodaniel/frostnap?color=blue)](LICENSE)
[![Android 12+](https://img.shields.io/badge/Android-12%2B-3ddc84)](docs/install.md)

[Português](README.pt-BR.md) · [Install](docs/install.md) · [FAQ](docs/faq.md) · [Report a problem](https://github.com/apollodaniel/frostnap/issues/new/choose)

</div>

Frostnap is a free Android app that brings two jobs into one place: freezing apps by profile, as [Hail](https://github.com/aistra0528/Hail) does, and forcing Doze, as [EnforceDoze](https://github.com/Akylas/EnforceDoze) does. Because one app does both, they happen in the right order and neither undoes the other. It works without root, through [Shizuku](https://shizuku.rikka.app/).

> [!IMPORTANT]
> Frostnap 0.1.0 is the first version. Keep a copy of your settings, and [report](https://github.com/apollodaniel/frostnap/issues/new/choose) what goes wrong.

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_home.png" width="220" alt="Home screen: None and three profiles, with one of them chosen and its four apps frozen">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_profile.png" width="220" alt="A profile with its four suspended apps, and a button to open each one for now">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_settings.png" width="220" alt="Settings in the dark theme: Doze, the wait before it, and what turns off with the screen">
</p>

## Features

| Feature | Status |
|---|---|
| Connection to Shizuku, with a check that shows what is missing | Done |
| Freeze and unfreeze one app | Done |
| Profiles: choose which group of apps is frozen, each one with its own mode, and change only what differs | Done |
| Screen off: freeze, then enter deep Doze | Done |
| Apps that escape Doze or stay silent in it, and statistics | Done |
| Daily update window: one tap unfreezes and opens the store, then everything freezes again | Done |
| A profile that saves battery: freezes, enters Doze and turns off radios with the screen | Done |
| Open a frozen app only for now, and have it freeze again after you leave it | Done |
| Quick tile, home screen shortcuts, charger and battery triggers | Done |
| Turn off radios and sensors with the screen, and restore exactly what was on | Done |
| Import from Hail and EnforceDoze | Done |
| Start a profile from [Tasker, MacroDroid and Automate](docs/automation.md), only from the apps you allow | Done |
| Root, as another choice next to Shizuku, and hiding apps with it | Done |
| Dhizuku, or Frostnap as the device owner: freeze apps with nothing to start after a restart | Done |

The [roadmap](docs/roadmap.md) has the details of each one.

## How it compares

|  | Frostnap (goal) | Hail | EnforceDoze |
|---|---|---|---|
| Freeze apps | Yes, with a mode per profile | Yes, with one mode for the whole app | A list suspended during Doze |
| Force Doze | Yes | No | Yes |
| Update window for frozen apps | Yes | No | No |
| Works without root | Yes, with Shizuku, Dhizuku or as the device owner | Yes, with Shizuku or Dhizuku | Partly, with Shizuku or ADB |
| Oldest Android | 12 | 6 | 6 |
| Mature and in use today | Not yet | Yes | Yes |

If you need something now, both are good projects. [docs/origin.md](docs/origin.md) says what Frostnap takes from each one.

## Privacy

Frostnap has no internet permission, so it cannot send anything anywhere. It has no ads, no trackers and no accounts. Your profiles stay on the phone.

## How it is built and tested

Every change is tested on 18 emulators, from Android 12 to 17, on phone, tablet and foldable, with the same minified APK people install. Longer tests run every night. Releases are built and signed by GitHub Actions, with a proof of origin anyone can check.

[Architecture](docs/architecture.md) · [Decisions](docs/decisions.md) · [Testing](docs/testing.md) · [Releasing](docs/releasing.md)

## Help and feedback

- Questions and ideas: [Discussions](https://github.com/apollodaniel/frostnap/discussions)
- Something is broken: [open an issue](https://github.com/apollodaniel/frostnap/issues/new/choose)
- Security problems: [report in private](SECURITY.md)

The project has one maintainer and does not take code from others for now. [CONTRIBUTING.md](CONTRIBUTING.md) says how to help.

## License and credits

Frostnap is licensed under the [GPL-3.0](LICENSE). It stands on the work of the people behind Hail, EnforceDoze, ForceDoze and Shizuku; the details are in [NOTICE](NOTICE).

Created by [Apollo Daniel](https://github.com/apollodaniel).
