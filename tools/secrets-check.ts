// bun run secrets:check
// Looks for secrets and personal paths in every file git will version: the tracked ones
// and the new ones that .gitignore does not hide. Exits with an error if it finds any.
import { existsSync, readFileSync, statSync } from 'node:fs';
import { join } from 'node:path';
import { collectSecrets, findPatterns, findSecrets, mask } from './lib/secrets';

const ROOT = join(import.meta.dirname, '..');
const CONFIG = join(ROOT, 'config.local.json');
const NEVER_VERSIONED = ['config.local.json', 'AGENTS.local.md', 'CLAUDE.local.md'];

function gitFiles(): string[] {
  const r = Bun.spawnSync(['git', 'ls-files', '-co', '--exclude-standard', '-z'], { cwd: ROOT });
  if (r.exitCode !== 0) {
    console.error('git ls-files failed: ' + r.stderr.toString());
    process.exit(1);
  }
  return r.stdout.toString().split('\0').filter(Boolean);
}

const secrets = existsSync(CONFIG) ? collectSecrets(JSON.parse(readFileSync(CONFIG, 'utf8'))) : [];
const files = gitFiles();
let found = 0;
for (const f of files) {
  const abs = join(ROOT, f);
  if (!existsSync(abs) || !statSync(abs).isFile()) continue; // deleted on disk, still in the index
  if (NEVER_VERSIONED.some((name) => f.endsWith(name))) {
    console.error(`  ${f}: this file must stay out of git. Check .gitignore.`);
    found++;
    continue;
  }
  const text = readFileSync(abs, 'utf8');
  for (const hit of [...findSecrets(text, secrets).map(mask), ...findPatterns(text)]) {
    console.error(`  ${f}: contains ${hit}`);
    found++;
  }
}

if (found) {
  console.error(`\nsecrets:check: ${found} problem(s) in files git would version. Nothing was committed.`);
  process.exit(1);
}
console.log(`secrets:check: ok (${files.length} files).`);
