# AGENTS.md

Notes for coding tools. People should start with [CONTRIBUTING.md](CONTRIBUTING.md), and the rules there apply here too.

Frostnap is an Android app in Kotlin and Compose that freezes apps by profile and forces Doze, through Shizuku.

## Where things are

- `core/`: the rules, in plain Kotlin, without Android classes. Every rule has a unit test.
- `app/`: screens, settings, notifications and the privileged service.
- `e2e/`: end-to-end tests that drive the installed app.
- `sleeper/`: the app that the end-to-end tests freeze.
- `tools/`: scripts in TypeScript, run with Bun. `tools/lib/` has the logic and its tests, and `tools/ci/` is what the workflows call.
- `fastlane/` and `fdroid/`: the texts and pictures for the stores, and the recipe of F-Droid.
- `docs/`: [architecture](docs/architecture.md), [decisions](docs/decisions.md), [roadmap](docs/roadmap.md), [testing](docs/testing.md), [releasing](docs/releasing.md), [origin of the code](docs/origin.md).

## Commands

| Command | What it does |
|---|---|
| `bun install` and `bun run hooks:install` | Once in each clone |
| `./gradlew :core:check :app:testDebugUnitTest` | Unit tests |
| `./gradlew ktlintCheck :app:lintRelease` | Format and lint. `ktlintFormat` fixes the format |
| `./gradlew :app:assemblePreview :e2e:assemblePreview` | The minified app and its end-to-end tests |
| `bun run e2e:local freeze.FreezeTest` | End-to-end tests on local emulators, on Linux. Options in [testing](docs/testing.md) |
| `bun test` and `bun run typecheck` | The project scripts |
| `bun run store:check` | The texts and pictures for the stores, and the recipe of F-Droid |
| `bun run secrets:check` | Looks for secrets in every file git would version |

## Before a pull request

- A bug fix starts with a test that fails.
- A new feature comes with end-to-end tests in `ci.yml` and, when it can wear out, an endurance test in `nightly.yml`.
- A test that fails once and then passes has a cause. Find it before raising a time limit.
- Privileged code never builds shell text from outside input.
- Code taken from another project goes into `docs/origin.md`, with its credit in `NOTICE`.
- The repository is public: no secrets, personal data or paths of a computer. A security problem in another project is reported to its authors in private.
- Merges, tags and releases are made by the maintainer.
