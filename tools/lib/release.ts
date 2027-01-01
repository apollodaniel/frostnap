// The rules a release has to follow, and its notes.

/** Reads frostnap.versionName from gradle.properties. */
export function versionOf(properties: string): string {
  const version = /^frostnap\.versionName=(\d+\.\d+\.\d+)$/m.exec(properties)?.[1];
  if (!version) throw new Error('gradle.properties has no valid frostnap.versionName.');
  return version;
}

/** Reads frostnap.versionCode from gradle.properties. The build checks that it fits the name. */
export function versionCodeOf(properties: string): number {
  const code = /^frostnap\.versionCode=([1-9]\d*)$/m.exec(properties)?.[1];
  if (!code) throw new Error('gradle.properties has no valid frostnap.versionCode.');
  return Number(code);
}

/** The text of one version in CHANGELOG.md, without its title. Null when it is missing or empty. */
export function changelogEntry(changelog: string, version: string): string | null {
  const lines = changelog.split(/\r?\n/);
  const start = lines.findIndex((l) => l.startsWith(`## [${version}]`));
  if (start < 0) return null;
  const rest = lines.slice(start + 1);
  const end = rest.findIndex((l) => /^## /.test(l) || /^\[[^\]]+\]: /.test(l));
  return (end < 0 ? rest : rest.slice(0, end)).join('\n').trim() || null;
}

export interface ReleaseFacts {
  tag: string;
  version: string;
  changelog: string;
  onMain: boolean;
  /** The conclusion of the "gate" check of the commit, or null when it did not run. */
  gate: string | null;
}

/** Everything that stops a release. An empty list means it can go on. */
export function releaseProblems({ tag, version, changelog, onMain, gate }: ReleaseFacts): string[] {
  const out: string[] = [];
  if (tag !== `v${version}`) out.push(`The tag is ${tag}, and the version of the app is ${version}.`);
  if (!changelogEntry(changelog, version)) out.push(`CHANGELOG.md has no text for ${version}.`);
  if (!onMain) out.push('The commit of the tag is not on the main branch.');
  if (gate !== 'success') out.push(`The "gate" check of this commit is ${gate ?? 'missing'}.`);
  return out;
}

export function releaseNotes(entry: string, repo: string, apk: string, certificate: string): string {
  return `${entry}

## Check the download

The APK was built and signed by GitHub Actions from this tag. To confirm where it came from:

\`\`\`sh
gh attestation verify ${apk} --repo ${repo}
\`\`\`

The SHA-256 of each file is in \`SHA256SUMS\`. The signing certificate is always this one:

\`\`\`
${certificate}
\`\`\`
`;
}
