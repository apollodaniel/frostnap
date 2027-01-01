// Runs end-to-end tests on emulators of this computer. It builds, starts the emulators that are missing, and shows what failed.
//
//   bun run e2e:local freeze.FreezeTest#undo_unfreezes --on api-31,api-37
//   bun run e2e:local lifecycle --on api-34 [--no-build]
//   bun run e2e:local stress.SwitchCyclesTest --on api-34 --rounds 5
//   bun run e2e:local --stop [api-34]
//
// The emulators stay on for the next run, and close by themselves after an hour. Their disks are in the temporary
// folder of the system, apart from every other emulator, and are deleted when they close with --stop.
import { chmodSync, existsSync, lstatSync, mkdirSync, openSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { parseArgs } from 'node:util';
import { AVD_CONFIG, avdOf, devicesNamed, freePort, imageOf, planRun, withConfig } from '../lib/local';
import type { DeviceJob } from '../lib/matrix';

const LIFE = '60m';
/** One older than this could close in the middle of a run, so it is started again first. */
const TOO_OLD_MS = 40 * 60_000;
const HOME = join(tmpdir(), 'frostnap-emulators');
const TARGET = 'io.github.apollodaniel.frostnap.preview';
const SHIZUKU = 'shizuku-13.6.0';

const sdk = process.env.ANDROID_HOME;
if (!sdk) throw new Error('ANDROID_HOME is missing.');
const env = { ...process.env, ANDROID_AVD_HOME: HOME };
// Anyone on this computer can write to the temporary folder, so this one has to be ours and closed to the others.
const PRIVATE = 0o600;
mkdirSync(HOME, { recursive: true, mode: 0o700 });
const home = lstatSync(HOME);
if (!home.isDirectory() || home.uid !== process.getuid!()) throw new Error(`${HOME} belongs to someone else.`);
chmodSync(HOME, 0o700);

interface Running {
  pid: number;
  port: number;
  since: number;
}

const stateFile = (avd: string) => join(HOME, `${avd}.json`);

function commandOf(pid: number): string {
  try {
    return readFileSync(`/proc/${pid}/cmdline`, 'utf8').replaceAll('\0', ' ');
  } catch {
    return '';
  }
}

/** The emulator with this name, only if it is still the one that was started here. */
function running(avd: string): Running | null {
  if (!existsSync(stateFile(avd))) return null;
  const state = JSON.parse(readFileSync(stateFile(avd), 'utf8')) as Running;
  return commandOf(state.pid).includes(`-avd ${avd} `) ? state : null;
}

const known = () => readdirSync(HOME).filter((f) => /^frostnap-.*\.json$/.test(f)).map((f) => f.replace('.json', ''));

async function stop(avd: string) {
  const state = running(avd);
  if (state) {
    process.kill(state.pid, 'SIGTERM');
    for (let i = 0; i < 40 && commandOf(state.pid); i++) await Bun.sleep(500);
    if (commandOf(state.pid)) throw new Error(`${avd} did not close. Its process is ${state.pid}.`);
  }
  for (const end of ['.avd', '.ini', '.json', '.log', '.lock']) rmSync(join(HOME, avd + end), { recursive: true, force: true });
  console.log(`${avd}: closed.`);
}

async function start(device: DeviceJob): Promise<string> {
  const avd = avdOf(device);
  const on = running(avd);
  const inUse = existsSync(join(HOME, `${avd}.lock`));
  if (on && (inUse || Date.now() - on.since < TOO_OLD_MS)) return `emulator-${on.port}`;
  if (on) await stop(avd);

  const image = imageOf(device);
  if (!existsSync(join(sdk!, ...image.split(';')))) throw new Error(`${device.device} needs an image that is not installed: ${image}`);
  const port = freePort(known().flatMap((name) => running(name)?.port ?? []));
  for (const end of ['.avd', '.ini']) rmSync(join(HOME, avd + end), { recursive: true, force: true });
  const manager = join(sdk!, 'cmdline-tools', 'latest', 'bin', 'avdmanager');
  const made = Bun.spawnSync([manager, 'create', 'avd', '--force', '-n', avd, '--package', image, '--device', device.profile], { env, stdin: Buffer.from('no\n'), timeout: 60_000 });
  if (made.exitCode !== 0) throw new Error(`${avd} was not created: ${made.stderr}`);
  const config = join(HOME, `${avd}.avd`, 'config.ini');
  writeFileSync(config, withConfig(readFileSync(config, 'utf8'), AVD_CONFIG), { mode: PRIVATE });

  const log = openSync(join(HOME, `${avd}.log`), 'w', PRIVATE);
  // The same options as in the workflows. "timeout" closes the emulator even if this command is gone.
  const options = '-no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim -camera-back none -camera-front none'.split(' ');
  const process = Bun.spawn(['timeout', '-k', '30', LIFE, join(sdk!, 'emulator', 'emulator'), '-avd', avd, '-port', String(port), ...options], {
    env,
    detached: true,
    stdio: ['ignore', log, log],
  });
  process.unref();
  writeFileSync(stateFile(avd), JSON.stringify({ pid: process.pid, port, since: Date.now() } satisfies Running), { mode: PRIVATE });
  console.log(`${avd}: starting. It closes by itself in ${LIFE}.`);
  return `emulator-${port}`;
}

/** One run at a time on each emulator. A lock left by a run that is gone does not count. */
async function locked<T>(avd: string, action: () => Promise<T>): Promise<T> {
  const lock = join(HOME, `${avd}.lock`);
  for (let told = false; ; told = true) {
    try {
      writeFileSync(lock, String(process.pid), { flag: 'wx', mode: PRIVATE });
      break;
    } catch {
      const owner = existsSync(lock) ? Number(readFileSync(lock, 'utf8')) : 0;
      if (owner && !commandOf(owner)) rmSync(lock, { force: true });
      else {
        if (!told) console.log(`${avd}: waiting for another run to end.`);
        await Bun.sleep(1_000);
      }
    }
  }
  try {
    return await action();
  } finally {
    rmSync(lock, { force: true });
  }
}

async function must(command: string[]) {
  const code = await Bun.spawn(command, { stdio: ['ignore', 'inherit', 'inherit'] }).exited;
  if (code !== 0) process.exit(code);
}

const { values: opt, positionals } = parseArgs({
  allowPositionals: true,
  options: { on: { type: 'string', default: 'api-31,api-34,api-36' }, stop: { type: 'boolean' }, 'no-build': { type: 'boolean' }, rounds: { type: 'string' } },
});
if (opt.stop) {
  for (const avd of positionals.length ? devicesNamed(positionals.join(',')).map(avdOf) : known()) await stop(avd);
  process.exit(0);
}

const run = planRun(positionals, opt.on);
const begin = Date.now();
const seconds = () => Math.round((Date.now() - begin) / 1000);
// One after the other, so that two of them never choose the same port.
const serials: string[] = [];
for (const device of run.devices) serials.push(await start(device));
if (!opt['no-build']) await must(['./gradlew', ':app:assemblePreview', ':e2e:assemblePreview', '-q', '--console=plain']);
const shizuku = `cache/${SHIZUKU}.apk`;
if (!existsSync(shizuku)) await must(['bun', 'tools/ci/fetch.ts', SHIZUKU, shizuku]);
console.log(`[${seconds()} s] Built. Running on ${run.devices.map((d) => d.device).join(', ')}. The progress is in out/local/<device>/run.log.`);

// Each run has a process group of its own, so that stopping this command stops the ADB commands under it too.
const groups = new Set<number>();
for (const signal of ['SIGINT', 'SIGTERM'] as const)
  process.on(signal, () => {
    for (const group of groups) process.kill(-group, 'SIGTERM');
    process.exit(1);
  });

const codes = await Promise.all(
  run.devices.map((device, i) =>
    locked(avdOf(device), async () => {
      const out = `out/local/${device.device}`;
      rmSync(out, { recursive: true, force: true });
      mkdirSync(out, { recursive: true });
      const what = run.suite ? ['--suite', run.suite] : ['--suite', 'access', '--only', run.tests.join(',')];
      const files = ['--app', 'app/build/outputs/apk/preview/app-preview.apk', '--tests', 'e2e/build/outputs/apk/preview/e2e-preview.apk', '--shizuku', shizuku];
      const log = join(out, 'run.log');
      const file = openSync(log, 'w');
      const test = Bun.spawn(['bun', 'tools/e2e/run.ts', ...what, '--device', device.device, '--serial', serials[i]!, ...files, '--target', TARGET, '--out', out, ...(opt.rounds ? ['--rounds', opt.rounds] : [])], { detached: true, stdio: ['ignore', file, file] });
      groups.add(test.pid);
      const code = await test.exited;
      groups.delete(test.pid);
      // Only what failed, and the last line. The rest is in the file.
      const lines = (await Bun.file(log).text()).trimEnd().split('\n');
      const shown = lines.filter((line, n) => n === lines.length - 1 || !/^\[ *\d+ s\] (ok|skip) /.test(line));
      console.log(`\n== ${device.device}, ${log}\n${shown.join('\n')}`);
      return code;
    }),
  ),
);
console.log(`\n[${seconds()} s] ${codes.every((c) => c === 0) ? 'Passed.' : 'Failed.'}`);
process.exit(codes.every((c) => c === 0) ? 0 : 1);
