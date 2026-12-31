// bun tools/ci/release-notes.ts <file>: writes the notes of the release from the changelog.
import { changelogEntry, releaseNotes, versionOf } from '../lib/release';

const file = process.argv[2];
const { GITHUB_REPOSITORY: repo, CERTIFICATE_SHA256: certificate } = process.env;
if (!file || !repo || !certificate) throw new Error('Usage: release-notes <file>, with GITHUB_REPOSITORY and CERTIFICATE_SHA256.');
const version = versionOf(await Bun.file('gradle.properties').text());
const entry = changelogEntry(await Bun.file('CHANGELOG.md').text(), version);
if (!entry) throw new Error(`CHANGELOG.md has no text for ${version}.`);
await Bun.write(file, releaseNotes(entry, repo, `frostnap-${version}.apk`, certificate));
