# Releasing

Only the maintainer releases. A tag starts everything, and [`release.yml`](../.github/workflows/release.yml) does the rest.

## Once: the signing key

```bash
bun run release:key
```

It asks for a password, creates the key, and stores it in the `release` environment on GitHub. That environment only opens for tags that start with `v`.

Copy the key file to a place outside the computer and keep the password with it. **Android only updates an app signed with the same key**, so losing it means that everyone has to uninstall and start over.

## Each version

1. In a pull request, set `frostnap.versionName` in `gradle.properties` and give the version its own section in `CHANGELOG.md`.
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

## Checking a download

```bash
gh attestation verify frostnap-0.1.0.apk --repo apollodaniel/frostnap
```

It confirms that GitHub Actions built that exact file from this repository.
