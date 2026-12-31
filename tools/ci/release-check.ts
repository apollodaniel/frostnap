// The first job of a release: refuses it when something is out of place.
// In a rehearsal there is no tag, so only the version is read.
import { appendFileSync } from 'node:fs';
import { GitHub } from '../lib/github';
import { releaseProblems, versionOf } from '../lib/release';

const version = versionOf(await Bun.file('gradle.properties').text());
const tag = process.env.TAG ?? '';
const sha = process.env.GITHUB_SHA ?? '';

if (tag) {
  const gh = GitHub.fromEnv();
  const onMain = Bun.spawnSync(['git', 'merge-base', '--is-ancestor', sha, 'origin/main']).exitCode === 0;
  const checks = await gh.all<{ name: string; conclusion: string | null; app: { slug: string }; started_at: string }>(`/commits/${sha}/check-runs?check_name=gate`, 'check_runs');
  const gate = checks.filter((c) => c.app.slug === 'github-actions').sort((a, b) => b.started_at.localeCompare(a.started_at))[0];
  const problems = releaseProblems({ tag, version, changelog: await Bun.file('CHANGELOG.md').text(), onMain, gate: gate?.conclusion ?? null });
  for (const p of problems) console.log(`::error::${p}`);
  if (problems.length) process.exit(1);
}
console.log(tag ? `Release ${tag}: every rule is met.` : `Rehearsal of ${version}.`);
if (process.env.GITHUB_OUTPUT) appendFileSync(process.env.GITHUB_OUTPUT, `version=${version}\napk=frostnap-${version}.apk\n`);
