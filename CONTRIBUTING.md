# Helping Frostnap

**Issues and discussions are welcome. Pull requests are closed for now.** One person maintains Frostnap, and the base of the app is still being built. This page will change if that does.

## How to help

- **Report a bug.** [Open an issue](https://github.com/apollodaniel/frostnap/issues/new/choose) and fill in the form. The Android version and the phone model matter a lot here.
- **Say how it runs on your phone.** The automatic tests use emulators, so a device report from a real phone covers what they cannot.
- **Ask or suggest something.** Use [Discussions](https://github.com/apollodaniel/frostnap/discussions). For an idea, describe the situation before the solution.

Look for an open issue or discussion about the same thing first, and add what you know there. You can write in English or Portuguese.

**Found a security problem?** Do not open an issue. See [SECURITY.md](SECURITY.md).

What is planned lives in the [milestones](https://github.com/apollodaniel/frostnap/milestones).

## Your own version

Frostnap is free software. Under the [GPL-3.0](LICENSE) you can change it and share your version, as long as it stays under the same license and has its own name and signing key.

You need Java 21, the Android SDK and [Bun](https://bun.sh/) for the project scripts.

```bash
git clone https://github.com/apollodaniel/frostnap.git
cd frostnap
bun install
bun run hooks:install
./gradlew :app:assembleDebug
```

[docs/architecture.md](docs/architecture.md) explains the code, and [docs/testing.md](docs/testing.md) how to test it.

## Rules of this repository

They apply to the maintainer and to the tools that help with the code. The working plans (`REVISAO-*.md`, `AGENTS.md`) are in Portuguese.

- Every change reaches `main` through a pull request with the `gate` check green.
- Rules and decisions live in `:core`, in plain Kotlin, with unit tests. `:app` holds what touches Android.
- Privileged calls go through the user service, one at a time, and the answer is checked.
- Frostnap only undoes what it did. It never unfreezes an app it did not freeze.
- No internet permission, no trackers, no proprietary libraries.
- Every text in the interface exists in English and in Brazilian Portuguese.

### Commits

[Conventional Commits](https://www.conventionalcommits.org/): `type: subject`, in English, up to 72 characters, starting with a lowercase letter and without a final period.

```text
feat: freeze a single app
fix: keep battery saver on after the screen turns on
```

Types: `feat`, `fix`, `perf`, `refactor`, `docs`, `test`, `build`, `ci`, `chore`, `style`, `revert`. A git hook and the CI check the format.
