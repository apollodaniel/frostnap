// bun tools/ci/baseline.ts <file>
// Gets the last APK built from the main branch, to compare sizes and to test the update from it.
// Also writes result-build.json, and the output "found" of the workflow step.
import { appendFileSync } from 'node:fs';
import type { BuildResult } from '../lib/ci-report';
import { type Artifact, GitHub } from '../lib/github';

const NAME = 'frostnap-main.apk';
const file = process.argv[2];
if (!file) throw new Error('Usage: baseline <file>');

interface RunArtifact extends Artifact {
  created_at: string;
  workflow_run: { head_branch: string; repository_id: number; head_repository_id: number } | null;
}

const gh = GitHub.fromEnv();
const candidates = (await gh.all<RunArtifact>(`/actions/artifacts?name=${NAME}`, 'artifacts'))
  // A fork can have a branch called main too. Only this repository counts.
  .filter((a) => !a.expired && a.workflow_run?.head_branch === 'main' && a.workflow_run.head_repository_id === a.workflow_run.repository_id)
  .sort((a, b) => b.created_at.localeCompare(a.created_at));

let baselineBytes: number | null = null;
const last = candidates[0];
if (last) {
  const bytes = await gh.bytes(`/actions/artifacts/${last.id}/zip`);
  const hash = `sha256:${new Bun.CryptoHasher('sha256').update(bytes).digest('hex')}`;
  if (last.digest && last.digest !== hash) throw new Error(`The APK of main has the hash ${hash}, and ${last.digest} was expected.`);
  await Bun.write(file, bytes);
  baselineBytes = bytes.byteLength;
  console.log(`APK of main: ${baselineBytes} bytes, from ${last.created_at}.`);
} else console.log('There is no APK of main yet.');

const result: BuildResult = { schema: 1, kind: 'build', baselineBytes };
await Bun.write('result-build.json', JSON.stringify(result) + '\n');
if (process.env.GITHUB_OUTPUT) appendFileSync(process.env.GITHUB_OUTPUT, `found=${last ? 'true' : 'false'}\n`);
