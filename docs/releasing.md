# Releasing

Only the maintainer releases. A tag starts everything, and [`release.yml`](../.github/workflows/release.yml) does the rest.

## Once: the signing key

```bash
bun run release:key
```

It asks for a password, creates the key, and stores it in the `release` environment on GitHub. That environment only opens for tags that start with `v`.

Copy the key file to a place outside the computer and keep the password with it. **Android only updates an app signed with the same key**, so losing it means that everyone has to uninstall and start over.

## Each version

1. In a pull request:
   - set `frostnap.versionName` and `frostnap.versionCode` in `gradle.properties`;
   - give the version its own section in `CHANGELOG.md`;
   - write what is new, in up to 500 characters, in `fastlane/metadata/android/<language>/changelogs/<versionCode>.txt`, for both languages;
   - put the version in the [recipe of F-Droid](../fdroid/io.github.apollodaniel.frostnap.yml).

   `bun run store:check` says what is missing.
2. Merge it, and wait for the `gate` check on `main`.
3. Create the tag on that commit:

   ```bash
   git tag -a v0.1.0 -m "Frostnap 0.1.0"
   git push origin v0.1.0
   ```

The workflow then:

1. **checks** that the tag matches the version, is on `main`, has a changelog entry and passed the `gate`;
2. **builds** the APK in a job that has no access to the key;
3. **signs** it in another job, which does nothing else, and checks the certificate;
4. **tests** the signed file on the whole device matrix, including the update from the previous release;
5. **publishes** the APK, its SHA-256, the mapping file for crash reports, the notes, and a proof of origin.

If any step fails, nothing is published. Fix the problem in a pull request and release the next patch version. Tags cannot be moved or deleted.

## Rehearsal

**Actions → Release → Run workflow** does the same with a key that is thrown away, and publishes nothing. Use it after changing the workflow.

## Stores

F-Droid builds the app again from the source. If the result is the same as the APK of the releases page, it publishes that APK, with the signature of the project. So the same file is everywhere, and people can change from one source to another without uninstalling.

- **Texts and pictures** are in [`fastlane/`](../fastlane/metadata/android), and both F-Droid and IzzyOnDroid read them from there.
- **The recipe** is in [`fdroid/`](../fdroid/io.github.apollodaniel.frostnap.yml), in the format of [fdroiddata](https://gitlab.com/fdroid/fdroiddata). F-Droid uses its own copy, in `metadata/`, and finds new versions by the tags and by the two lines of `gradle.properties`.
- **Every night**, the job `fdroid` builds the app with this recipe, in the image of the F-Droid server, and the result has to be identical to the other builds. To run only that: `gh workflow run nightly.yml -f suite=reproducible`.
- **When signing**, [`sign.ts`](../tools/ci/sign.ts) stops the release if anything besides the signature changed. F-Droid copies the signature to the APK it built, and that only works when the rest is the same, byte by byte.

After the first release, the recipe gets two more fields. Until then there is no APK to compare with, and no certificate to check:

```yaml
# After Repo
Binaries: https://github.com/apollodaniel/frostnap/releases/download/v%v/frostnap-%v.apk

# After Builds. In lowercase and without colons
AllowedAPKSigningKeys: <SHA-256 of the certificate, from the notes of the release>
```

The recipe sent to F-Droid also has the full hash of the commit in the place of the tag.

F-Droid updates its image from time to time and may delete the old one. Then the job `fdroid` fails when it starts. Take the new digest of `buildserver-trixie` from the [list of images](https://gitlab.com/fdroid/fdroidserver/container_registry), and, for `FDROIDSERVER`, the commit in its label `org.opencontainers.image.revision`.

## Checking a download

```bash
gh attestation verify frostnap-0.1.0.apk --repo apollodaniel/frostnap
```

It confirms that GitHub Actions built that exact file from this repository.
