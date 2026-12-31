// bun run hooks:install: installs the git hooks of this repository. Run it once in every clone.
import { chmodSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const HOOKS: Record<string, string> = {
  'pre-commit': 'exec bun tools/secrets-check.ts',
  'commit-msg': 'exec bun tools/commit-lint.ts --file "$1"',
  'pre-push': 'bun tools/push-guard.ts || exit 1\nexec bun tools/secrets-check.ts',
};

const r = Bun.spawnSync(['git', 'rev-parse', '--path-format=absolute', '--git-path', 'hooks'], { cwd: import.meta.dirname });
if (r.exitCode !== 0) {
  console.error('This is not a git repository.');
  process.exit(1);
}
const dir = r.stdout.toString().trim();
for (const [name, command] of Object.entries(HOOKS)) {
  const path = join(dir, name);
  writeFileSync(path, `#!/bin/sh\n# installed by: bun run hooks:install\n${command}\n`);
  chmodSync(path, 0o755);
}
console.log(`Hooks installed: ${Object.keys(HOOKS).join(', ')}.`);
