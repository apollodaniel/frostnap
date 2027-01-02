# Testing

Every pull request builds the app, tests it on 18 emulators and gets one comment with the APK and the results. Nothing reaches `main` while the `gate` check is not green.

That check is all a merge needs. The nightly tests come later, on `main`, and open an issue when something fails.

## On your computer

You need Java 21, the Android SDK and [Bun](https://bun.sh/).

| Command | What it does |
|---|---|
| `./gradlew :core:check` | Tests of the rules, with the 90% coverage limit |
| `./gradlew :app:testDebugUnitTest` | Tests of the app that need no device |
| `./gradlew ktlintCheck :app:lintRelease` | Code format and Android lint. `ktlintFormat` fixes the format |
| `bun test` and `bun run typecheck` | Tests and types of the project scripts |
| `bun run store:check` | The texts and pictures for the stores, and the recipe of F-Droid |

### End-to-end tests on emulators

On Linux, one command builds, starts the emulators and shows what failed. It runs one test in less than a minute, so a test can be right before it reaches a pull request:

```bash
bun run e2e:local freeze.FreezeTest#undo_unfreezes
bun run e2e:local lifecycle --on api-34,tablet
bun run e2e:local --stop
```

`stress.SwitchCyclesTest` has 100 rounds, and `--rounds 5` makes it short.

It takes a suite, or any number of tests, and up to 3 devices of [`matrix.ts`](../tools/lib/matrix.ts). Without `--on`, it uses Android 12, 14 and 16. The system images have to be installed. The emulators stay on for the next run, live in the temporary folder, apart from your other emulators, and close by themselves after an hour.

On some computers, the emulator of Android 17 restarts by itself with a graphics error. The workflows cover that version.

To run a suite on an emulator or device that is already on:

```bash
./gradlew :app:assemblePreview :e2e:assemblePreview
bun tools/ci/fetch.ts shizuku-13.6.0 out/shizuku.apk
bun tools/e2e/run.ts --suite access --device local --serial emulator-5554 \
  --app app/build/outputs/apk/preview/app-preview.apk \
  --tests e2e/build/outputs/apk/preview/e2e-preview.apk \
  --shizuku out/shizuku.apk --target io.github.apollodaniel.frostnap.preview --out out
```

> [!WARNING]
> The tests remove and install Shizuku, clear the data of Frostnap Preview and change the theme, language and text size. Do not run them on the phone you use.

## In a pull request

The workflow is [`ci.yml`](../.github/workflows/ci.yml).

| Job | What it checks |
|---|---|
| `changes` | Finds out if the change is only documentation. If so, `unit`, `build` and `devices` are skipped |
| `static` | Secrets, commit messages, scripts, the texts for the stores, workflows, code format, Android lint |
| `unit` | Unit tests and coverage |
| `build` | Builds the APK and the tests, and compares the size with `main` |
| `devices / access` | Android 12 to 17: Shizuku missing, stopped, denied, allowed, taken away, killed and restarted. Freezing: both modes, undo, protected apps, apps frozen by something else. Profiles: one tap for all, changing from one to another that shares an app, one that fails, editing and deleting. The quick settings tile and the shortcuts, with the app closed and without Shizuku. The first use, from the installation to the first profile in 6 taps. Requests from another app: allowed, not allowed, taken back, signed by someone else, and many at once. Root: the same tests for freezing and profiles, and root refused, lost and changed for Shizuku. Frostnap as the device owner, and another app as the owner: the same tests for freezing and profiles |
| `devices / lifecycle` | Android 12 to 17: launch, settings, rotation, the system closing the app, restart of the device. A restart with an app frozen, and with the phone set to enter Doze. The charger and the battery starting a profile once for each change, also after a restart. The daily reminder in Doze, and the update window, with a small app in the place of a store. The screen turning off and on: the order, interruptions, apps in use, the charger, calls, music and the shared connection. The radios and the sensors turning off and returning, also when the screen turns on in the middle. A backup that comes in from a file and from a copied list |
| `devices / ui` | Phone, tablet and foldable: light and dark, both languages, right to left, text at 200%, accessibility |
| `devices / upgrade` | Updates from the last APK of `main` and checks that everything was kept |
| `gate` | Passes only when all of the above did, or were skipped for a change in documentation |

The tests use the minified APK, the same kind people install. Minifying can break the connection to Shizuku in ways a debug build does not show.

The APK of a pull request is called **Frostnap Preview**. It has a package name of its own, so it installs next to the real app. It is signed with a [public test key](../keys): never trust that signature for anything else.

## Every night

[`nightly.yml`](../.github/workflows/nightly.yml) runs what is too long or too unusual for a pull request:

- 500 times freezing and unfreezing the same app, with restarts in between, on every Android version, and a profile with 200 apps;
- an update from start to end, with the real 5 minutes, and a restart in the middle of another one;
- everything else that works with Shizuku, now with root: the screen turning off, the radios, the exceptions, the silent apps, the triggers, the updates and automation, each also with a restart when it has to survive one (the suites `root` and `root-restart`);
- 2 hours of the screen turning off and on, in the same process;
- 100 times ending the app while the radios, the sensors and the battery saver turn off or return, and a restart with all of them off;
- hundreds of forced failures and restarts, random touches, and the screen going off with Doze forced;
- system images with the Play Store, with 16 KB memory pages, and of newer and preview versions of Android;
- other versions of Shizuku, and Hail and EnforceDoze installed side by side;
- two builds on different machines, and one with the image and the tools of the F-Droid server, which must be identical byte by byte.

### Only one suite or one device

To repeat a test that failed, or to try a fix, there is no need to run everything:

```bash
gh workflow run nightly.yml --ref my-branch -f suite=access -f device=api-35
```

`-f suite=reproducible` only repeats the last item of the list, without devices.

It takes any suite and one or more devices from this page, as in `-f device=api-31,api-36`, including those of a pull request. Leave one of them out to run all of its kind. A run like this publishes nothing, opens no issue and does not count for `gate`. The names are in [`matrix.ts`](../tools/lib/matrix.ts).

### Results

When everything passes and there is something new, the APK goes to the [`nightly`](https://github.com/apollodaniel/frostnap/releases/tag/nightly) pre-release. When something fails, one issue is opened, or updated if it is already open.

## Rules that keep the tests honest

- **No silent retries.** A test that fails runs once more. If it passes then, the comment lists it as unstable.
- **The tests are tested.** Each run first tries the main connection test without Shizuku, where it must fail. If it passes, the suite is reported as broken.
- **Evidence.** A failure keeps a video, a screenshot, the system log and the state of the services, for 14 days, in the artifacts of the run.
- **The device owner always ends.** A test that makes one frees it at the end, also after a failure. Frostnap Preview has a receiver for it that only the shell can call, and the app that people install does not.
- **Dhizuku itself is not in the tests.** The app of the tests takes its place as the owner and gives Frostnap the same scope.
- **Pinned downloads.** Shizuku and the other apps come from their official releases, and each file must have the expected SHA-256.

## What emulators cannot tell

Phones change Android. Battery managers of some brands stop apps in the background, wireless debugging behaves in its own way on each phone, and the Play Store needs an account. The emulators have no root manager either: only the shell user may run their `su`, so the tests run there the command that Frostnap asked for. That part is tested by hand before each release, and [device reports](https://github.com/apollodaniel/frostnap/issues/new?template=2-device.yml) help a lot.
