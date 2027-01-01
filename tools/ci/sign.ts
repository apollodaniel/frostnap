// bun tools/ci/sign.ts <unsigned.apk> <signed.apk>
// Signs an APK and checks the result. The key comes in KEYSTORE_FILE, KEY_ALIAS and KEY_PASSWORD.
// With CERTIFICATE_SHA256, it refuses a key that is not the expected one. The password is never printed.
import { join } from 'node:path';
import { signingChanges } from '../lib/apk';

const [input, output] = process.argv.slice(2);
const { KEYSTORE_FILE: keystore, KEY_ALIAS: alias, KEY_PASSWORD: password, CERTIFICATE_SHA256: expected, ANDROID_HOME: sdk } = process.env;
if (!input || !output) throw new Error('Usage: sign <unsigned.apk> <signed.apk>');
if (!keystore || !alias || !password || !sdk) throw new Error('KEYSTORE_FILE, KEY_ALIAS, KEY_PASSWORD or ANDROID_HOME is missing.');

const tools = join(sdk, 'build-tools', '36.0.0');
function run(tool: string, ...args: string[]): string {
  const p = Bun.spawnSync([join(tools, tool), ...args], { timeout: 120_000 });
  if (p.exitCode !== 0) throw new Error(`${tool} ended with ${p.exitCode}: ${p.stderr.toString().slice(0, 1000)}`);
  return p.stdout.toString();
}

// The build already aligns the files. By default, apksigner would align them again in its own way, and F-Droid could not repeat it.
run('zipalign', '-c', '-P', '16', '4', input);
run('apksigner', 'sign', '--ks', keystore, '--ks-key-alias', alias, '--ks-pass', 'env:KEY_PASSWORD', '--key-pass', 'env:KEY_PASSWORD', '--v4-signing-enabled', 'false', '--alignment-preserved', 'true', '--out', output, input);

run('zipalign', '-c', '-P', '16', '4', output);
const report = run('apksigner', 'verify', '--print-certs', '--min-sdk-version', '31', output);
const found = /certificate SHA-256 digest: ([0-9a-f]{64})/.exec(report)?.[1];
if (!found) throw new Error('The signed APK has no certificate.');
const changes = signingChanges(await Bun.file(input).bytes(), await Bun.file(output).bytes());
if (changes.length) throw new Error(`Signing changed more than the signature:\n${changes.join('\n')}`);
const wanted = expected?.replaceAll(':', '').trim().toLowerCase();
if (wanted && wanted !== found) throw new Error(`The certificate is ${found}, and ${wanted} was expected.`);
console.log(`Signed. Certificate SHA-256: ${found}`);
