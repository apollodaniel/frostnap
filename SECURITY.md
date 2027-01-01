# Security policy

Frostnap runs commands with elevated access through Shizuku or root, so security reports are taken seriously.

## Report a problem

**Do not open a public issue.** Use [private vulnerability reporting](https://github.com/apollodaniel/frostnap/security/advisories/new): only the maintainers can read it.

Please include:

- the Frostnap version and the Android version;
- what an attacker needs, for example another app installed on the same phone;
- the steps, or a small example that shows the problem;
- what can happen as a result.

You will get a first answer within 7 days. Once there is a fix, it goes out in a release and the report becomes public, with credit to you if you want it.

## Supported versions

Only the latest release gets security fixes.

## Check a download

Official APKs are only on the [releases page](https://github.com/apollodaniel/frostnap/releases). Each one comes with a SHA-256 file and a proof of where it was built, which you can check with the GitHub CLI:

```bash
gh attestation verify frostnap-*.apk --repo apollodaniel/frostnap
```

APKs from pull requests are for testing. They use a public test key and install as a separate app, "Frostnap Preview".
