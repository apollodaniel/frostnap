// Checks commit messages.
//   bun tools/commit-lint.ts --file <path>        one message (the commit-msg hook)
//   bun tools/commit-lint.ts --range <base>..<head>   every commit of a pull request (CI)
import { readFileSync } from 'node:fs';
import { commitProblems } from './lib/commit-msg';

const [mode, value] = process.argv.slice(2);
if (!value || (mode !== '--file' && mode !== '--range')) {
  console.error('Usage: commit-lint --file <path> | --range <base>..<head>');
  process.exit(2);
}

function rangeMessages(range: string): { id: string; message: string }[] {
  const r = Bun.spawnSync(['git', 'log', '--format=%h%x00%B%x01', '--end-of-options', range]);
  if (r.exitCode !== 0) {
    console.error(r.stderr.toString());
    process.exit(2);
  }
  return r.stdout
    .toString()
    .split('\x01')
    .map((c) => c.trim())
    .filter(Boolean)
    .map((c) => {
      const [id = '', message = ''] = c.split('\0');
      return { id, message };
    });
}

const commits = mode === '--file' ? [{ id: 'message', message: readFileSync(value, 'utf8') }] : rangeMessages(value);
let bad = 0;
for (const { id, message } of commits)
  for (const problem of commitProblems(message)) {
    console.error(`  ${id}: ${problem}`);
    bad++;
  }
if (bad) {
  console.error('\nSee "Commits" in CONTRIBUTING.md.');
  process.exit(1);
}
if (mode === '--range') console.log(`commits:check: ok (${commits.length} commits).`);
