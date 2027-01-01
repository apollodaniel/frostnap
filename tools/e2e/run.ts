// Runs one suite of end-to-end tests on one device that is already on.
//
//   bun tools/e2e/run.ts --suite access --device api-36 --app app.apk --tests e2e.apk \
//     --shizuku shizuku.apk --target io.github.apollodaniel.frostnap.preview --out out \
//     [--baseline old.apk] [--others hail.apk,enforcedoze.apk] [--only freeze.FreezeTest,ui.LookTest#name]
//
// A test that fails runs once more. If it passes then, it is reported as unstable, never hidden.
// The result goes to <out>/result-<suite>-<device>.json, and the evidence to <out>/evidence.
import { existsSync, mkdirSync, rmSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { parseArgs } from 'node:util';
import { Adb } from '../lib/adb';
import { type DeviceResult, type Suite, SUITES } from '../lib/ci-report';
import { parseInstrumentation, restOf, type TestCase } from '../lib/instrument';
import { partOf } from '../lib/matrix';
import { PACKAGE, STEPS, type Step } from './suites';

const text = { type: 'string' } as const;
const { values: opt } = parseArgs({
  options: { suite: text, device: text, app: text, tests: text, shizuku: text, target: text, out: text, baseline: text, others: text, serial: text, only: text, rounds: text },
});
function need(name: keyof typeof opt): string {
  const value = opt[name];
  if (!value) throw new Error(`--${name} is missing.`);
  return value;
}
function existing(file: string): string {
  const path = resolve(file);
  if (!existsSync(path)) throw new Error(`${path} does not exist.`);
  return path;
}

const suite = need('suite') as Suite;
if (!SUITES.includes(suite)) throw new Error(`Unknown suite: ${suite}`);
const device = need('device');
const target = need('target');
if (!/^[\w.]+$/.test(target)) throw new Error(`Invalid package: ${target}`);
const files = {
  app: existing(need('app')),
  tests: existing(need('tests')),
  shizuku: existing(need('shizuku')),
  baseline: opt.baseline ? existing(opt.baseline) : null,
  others: (opt.others ?? '').split(',').filter(Boolean).map(existing),
};
/** With --only, these tests take the place of the steps of the suite. */
const steps: Step[] = opt.only ? [{ do: 'test', tests: opt.only.split(',') }] : STEPS[suite];
const out = resolve(need('out'));
const evidence = join(out, 'evidence');
mkdirSync(evidence, { recursive: true });
// The workflow starts the emulator again only when this file is not there.
await Bun.write(join(out, 'started.txt'), new Date().toISOString());

const adb = new Adb(opt.serial ?? process.env.ANDROID_SERIAL ?? 'emulator-5554');
const started = Date.now();
const passed = new Set<string>();
const failed = new Set<string>();
const flaky = new Set<string>();
const log = (message: string) => console.log(`[${((Date.now() - started) / 1000).toFixed(0).padStart(4)} s] ${message}`);

async function prepare() {
  await adb.waitForBoot();
  // The screen stays on and unlocked, and nothing covers the app.
  for (const command of ['svc power stayon true', 'settings put system screen_off_timeout 1800000', 'locksettings set-disabled true', 'input keyevent KEYCODE_WAKEUP', 'wm dismiss-keyguard'])
    await adb.try(['shell', command]);
  // The voicemail of the Android dialer sends text messages until Android covers the screen with a warning.
  if (suite === 'stress' || suite === 'touches') for (const dialer of ['com.android.dialer', 'com.google.android.dialer']) await adb.try(['shell', `pm disable-user --user 0 ${dialer}`]);
}

const packages = async () => (await adb.shell('pm list packages -3')).split(/\r?\n/).map((l) => l.replace('package:', '')).filter((p) => /^[\w.]+$/.test(p));
const install = (path: string) => adb.run(['install', '-r', '-t', path], 180_000);

/** Longer than all the tests of a suite at their own limits, so that a slow test does not cut the next one. */
const INSTRUMENT_LIMIT_MS = (opt.only ? 50 : ({ stress: 47, screen: 132, switches: 45, ui: 65 }[suite as string] ?? 25)) * 60_000;

async function instrument(tests: string[], extra: string[] = []): Promise<{ tests: TestCase[]; missing: number }> {
  const classes = tests.map((t) => `${PACKAGE}.${t}`).join(',');
  const part = partOf(suite, device);
  const args = ['-e', 'class', classes, '-e', 'target', target, ...(opt.rounds ? ['-e', 'rounds', opt.rounds] : []), ...(part ? ['-e', 'part', part] : []), ...extra].map((a) => `'${a.replaceAll("'", '')}'`).join(' ');
  const { out: raw } = await adb.try(['shell', `am instrument -r -w ${args} ${PACKAGE}/androidx.test.runner.AndroidJUnitRunner`], INSTRUMENT_LIMIT_MS);
  const result = parseInstrumentation(raw);
  if (result.crash) {
    log(`The test process stopped: ${result.crash}`);
    if (!result.tests.some((t) => t.status === 'failed')) result.tests.push({ name: `${tests[0]}#run`, status: 'failed', stack: `${result.crash}\n${raw.slice(-2000)}` });
  }
  return result;
}

function report(test: TestCase) {
  log(`${test.status === 'passed' ? 'ok    ' : test.status === 'skipped' ? 'skip  ' : 'FAILED'} ${test.name}`);
  if (test.stack) console.log(test.stack.split('\n').slice(0, 12).join('\n'));
}

/** Runs the tests, and once more the ones that failed. When the run stops in the middle, the ones after that also run. */
async function runTests(tests: string[], rest = false) {
  const { tests: first, missing } = await instrument(tests);
  first.forEach(report);
  for (const t of first) if (t.status === 'passed') passed.add(t.name);
  const again = first.filter((t) => t.status === 'failed');
  await repeat(tests, again);
  if (!missing) return;
  log(`${missing} tests did not start.`);
  // Only once. A test that never runs is a failure, and not something to leave out of the result.
  if (rest) failed.add('Suite#run');
  else await runTests(restOf(tests, first.at(-1)?.name), true);
}

async function repeat(tests: string[], again: TestCase[]) {
  if (!again.length) return;

  await collect('first-failure');
  for (const t of again) {
    log(`Again: ${t.name}`);
    const [name = '', method = 'run'] = t.name.split('#');
    const full = tests.map((x) => x.split('#')[0]!).find((x) => x.endsWith(`.${name}`)) ?? tests[0]!.split('#')[0]!;
    const { tests: second } = await instrument([method === 'run' ? full : `${full}#${method}`]);
    second.forEach(report);
    if (second.length && second.every((x) => x.status !== 'failed')) {
      flaky.add(t.name);
      passed.add(t.name);
    } else failed.add(t.name);
  }
}

async function collect(name: string) {
  const folder = join(evidence, name);
  mkdirSync(folder, { recursive: true });
  for (const [file, command] of Object.entries({
    'activities.txt': 'dumpsys activity activities',
    'package.txt': `dumpsys package ${target}`,
    'processes.txt': 'ps -A -o USER,PID,NAME',
    'deviceidle.txt': 'dumpsys deviceidle',
  }))
    await Bun.write(join(folder, file), (await adb.try(['shell', command])).out);
}

/** The recorder of Android stops after 3 minutes, so it is started again until the end. */
function record() {
  const state = { stop: false, part: 0 };
  const loop = (async () => {
    while (!state.stop) {
      const file = `/sdcard/frostnap-${String(state.part++).padStart(2, '0')}.mp4`;
      const { code } = await adb.try(['shell', `screenrecord --time-limit 170 --bit-rate 2000000 --size 540x960 ${file}`], 180_000);
      if (code !== 0) await Bun.sleep(3_000);
    }
  })();
  return async () => {
    state.stop = true;
    await adb.try(['shell', 'pkill -INT screenrecord']);
    await loop;
  };
}

const logcat = adb.follow(['logcat', '-v', 'threadtime'], join(evidence, 'logcat-0.txt'));
const logcats = [logcat];
let problem: string | null = null;
let stopRecording: (() => Promise<void>) | null = null;
try {
  await prepare();
  stopRecording = record();
  log(`Installing. Suite ${suite} on ${device}.`);
  // A device that ran tests before still has the permissions that were given, and Shizuku running.
  await adb.try(['shell', `pkill -9 -f shizuku_server; pm uninstall moe.shizuku.privileged.api; pm uninstall ${target}`]);
  // They are inside the APK of the tests, which only installs the ones that are missing.
  await adb.try(['shell', 'for app in $(pm list packages io.github.apollodaniel.frostnap.sleeper); do pm uninstall ${app#package:}; done']);
  await install(files.tests);
  await adb.run(['push', files.shizuku, '/data/local/tmp/shizuku.apk'], 120_000);
  if (suite !== 'upgrade') await install(files.app);

  for (const step of steps) {
    if (step.do === 'test') await runTests(step.tests);
    else if (step.do === 'mustFail') {
      const { tests } = await instrument([step.test], ['-e', 'canary', 'true']);
      const name = `Canary#${step.test.split('#')[1]}`;
      if (tests.length && tests.every((t) => t.status === 'failed')) {
        log(`ok     ${step.test} fails without Shizuku, as it should`);
        passed.add(name);
      } else {
        log(`FAILED ${step.test} did not fail without Shizuku`);
        failed.add(name);
      }
    } else if (step.do === 'reboot') {
      log('Restarting the device.');
      await stopRecording();
      await adb.reboot();
      await prepare();
      logcats.push(adb.follow(['logcat', '-v', 'threadtime'], join(evidence, `logcat-${logcats.length}.txt`)));
      stopRecording = record();
    } else if (step.do === 'installOthers') {
      if (!files.others.length) throw new Error('--others is missing.');
      const before = await packages();
      for (const file of files.others) await install(file);
      for (const name of (await packages()).filter((p) => !before.includes(p))) {
        log(`Opening ${name}.`);
        await adb.shell(`monkey -p ${name} -c android.intent.category.LAUNCHER 1`);
        await Bun.sleep(3_000);
      }
    } else if (step.do === 'installBaseline') {
      log(files.baseline ? 'Installing the older version.' : 'There is no older version. The same APK is installed twice, to exercise the update.');
      await install(files.baseline ?? files.app);
    } else {
      log('Installing the new version over it.');
      await install(files.app);
    }
  }
} catch (e) {
  problem = e instanceof Error ? e.message : String(e);
  log(`The suite stopped: ${problem}`);
  failed.add('Suite#run');
  await collect('stopped');
}

await stopRecording?.();
await adb.try(['pull', `/sdcard/Android/data/${PACKAGE}/files/.`, out], 120_000);
for (const process of logcats) process.kill();
if (failed.size || flaky.size) await adb.try(['shell', 'ls /sdcard/frostnap-*.mp4']).then(async ({ out: list }) => {
  for (const file of list.split(/\s+/).filter((f) => f.endsWith('.mp4'))) await adb.try(['pull', file, evidence], 120_000);
});
else rmSync(evidence, { recursive: true, force: true });

const clean = (names: Set<string>) => [...names].sort();
const result: DeviceResult = {
  schema: 1,
  kind: 'device',
  suite,
  device,
  status: failed.size || !passed.size ? 'failed' : 'passed',
  passed: passed.size,
  failed: clean(failed),
  flaky: clean(flaky),
  seconds: Math.round((Date.now() - started) / 1000),
};
await Bun.write(join(out, `result-${suite}-${device}.json`), JSON.stringify(result, null, 2) + '\n');
log(`${result.status}: ${result.passed} passed, ${result.failed.length} failed, ${result.flaky.length} unstable.`);
process.exit(result.status === 'passed' ? 0 : 1);
