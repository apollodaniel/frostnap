// bun run release:key
// Creates the key that signs the releases and sends it to the "release" environment on GitHub.
// Run it once. The key cannot be replaced: Android only updates an app signed with the same one.
import { existsSync } from 'node:fs';
import { homedir } from 'node:os';
import { join, resolve } from 'node:path';

const REPO = 'apollodaniel/frostnap';
const ALIAS = 'frostnap';
const file = resolve(process.argv[2] ?? join(homedir(), 'frostnap-release.jks'));

function stop(message: string): never {
  console.error(`\n${message}`);
  process.exit(1);
}

function run(command: string[], options: { stdin?: string; env?: Record<string, string> } = {}): string {
  const p = Bun.spawnSync(command, { stdin: options.stdin === undefined ? 'ignore' : Buffer.from(options.stdin), env: { ...process.env, ...options.env } });
  if (p.exitCode !== 0) stop(`${command[0]} ${command[1]}: ${(p.stderr.toString() || p.stdout.toString()).trim()}`);
  return p.stdout.toString();
}

/** Reads a line without showing it. */
async function askHidden(question: string): Promise<string> {
  process.stdout.write(question);
  Bun.spawnSync(['stty', '-echo'], { stdin: 'inherit' });
  try {
    for await (const line of console) return line;
    return '';
  } finally {
    Bun.spawnSync(['stty', 'echo'], { stdin: 'inherit' });
    process.stdout.write('\n');
  }
}

if (!process.stdin.isTTY) stop('Run it in a terminal: it asks for a password.');
if (existsSync(file)) stop(`${file} already exists. Nothing was changed.`);
run(['gh', 'auth', 'status']);
const existing = JSON.parse(run(['gh', 'secret', 'list', '--env', 'release', '--repo', REPO, '--json', 'name'])) as { name: string }[];
if (existing.some((s) => s.name === 'KEYSTORE_BASE64')) stop('GitHub already has a key. A new one would stop everyone from updating the app.');

const password = await askHidden('Choose a password for the key (12 characters or more): ');
if (password.length < 12) stop('Too short. Nothing was created.');
if (password !== (await askHidden('Type it again: '))) stop('They are different. Nothing was created.');

const env = { KEY_PASSWORD: password };
run(
  ['keytool', '-genkeypair', '-keystore', file, '-storetype', 'PKCS12', '-alias', ALIAS, '-keyalg', 'RSA', '-keysize', '4096', '-validity', '18250', '-dname', 'CN=Frostnap', '-storepass:env', 'KEY_PASSWORD'],
  { env },
);
run(['chmod', '600', file]);
const listing = run(['keytool', '-list', '-v', '-keystore', file, '-alias', ALIAS, '-storepass:env', 'KEY_PASSWORD'], { env });
const certificate = /SHA-?256: ([0-9A-F:]{95})/.exec(listing)?.[1] ?? stop('keytool did not show the certificate.');

const base64 = Buffer.from(await Bun.file(file).arrayBuffer()).toString('base64');
run(['gh', 'secret', 'set', 'KEYSTORE_BASE64', '--env', 'release', '--repo', REPO], { stdin: base64 });
run(['gh', 'secret', 'set', 'KEY_PASSWORD', '--env', 'release', '--repo', REPO], { stdin: password });
// Not a secret: the workflow and the release notes show it, so anyone can compare.
run(['gh', 'variable', 'set', 'CERTIFICATE_SHA256', '--repo', REPO, '--body', certificate]);

console.log(`
The key is in ${file} and in the "release" environment on GitHub.
Certificate SHA-256: ${certificate}

Now copy that file to a place outside this computer, and keep the password with it.
Without them, nobody who installed Frostnap can receive updates.`);
