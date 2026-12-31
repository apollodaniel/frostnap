// bun tools/ci/changes.ts: writes the output "code" of the workflow step.
// It is "false" only when the commit being tested changes nothing but documentation.
// It needs the commit and its first parent: for a pull request, that parent is the base branch.
import { appendFileSync } from 'node:fs';
import { isOnlyDocumentation } from '../lib/changes';

function git(...args: string[]): string {
  const r = Bun.spawnSync(['git', ...args]);
  if (r.exitCode !== 0) throw new Error(`git ${args[0]} failed: ${r.stderr.toString()}`);
  return r.stdout.toString();
}

function changedFiles(): string[] {
  const event = process.env.GITHUB_EVENT_NAME;
  if (event !== 'pull_request' && event !== 'push') return [];
  // A push of several commits at once: the first parent is not where the branch was.
  if (event === 'push' && git('rev-parse', 'HEAD^1').trim() !== process.env.BEFORE) return [];
  return git('diff', '--name-only', '--no-renames', '-z', 'HEAD^1', 'HEAD').split('\0').filter(Boolean);
}

const files = changedFiles();
const code = !isOnlyDocumentation(files);
console.log(files.join('\n'));
console.log(code ? 'The app is built and tested.' : 'Only documentation changed. The app is not built.');
if (process.env.GITHUB_OUTPUT) appendFileSync(process.env.GITHUB_OUTPUT, `code=${code}\n`);
