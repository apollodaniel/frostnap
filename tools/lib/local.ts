// What the local end-to-end command understands, and the emulators it may start.
import { SUITES, type Suite } from './ci-report';
import { type DeviceJob, selectDevices } from './matrix';

/** More than this and a common computer gets slow enough to fail tests by itself. */
export const MOST_EMULATORS = 3;
const FIRST_PORT = 5580;

export interface LocalRun {
  /** A whole suite, or null for the tests in [tests]. */
  suite: Suite | null;
  /** Classes, or single tests written as Class#test. */
  tests: string[];
  devices: DeviceJob[];
}

/** Reads what to run: one suite, or any number of tests. */
export function planRun(what: string[], on: string): LocalRun {
  const suites = what.filter((w): w is Suite => SUITES.includes(w as Suite));
  if (!what.length) throw new Error('Say what to run: a suite, or tests such as freeze.FreezeTest#undo_unfreezes.');
  if (suites.length && what.length > 1) throw new Error('Run one suite at a time, or only tests.');
  for (const test of what) if (!suites.length && !/^[a-z]+\.\w+(#\w+)?$/.test(test)) throw new Error(`"${test}" is not a suite, nor a test such as freeze.FreezeTest#undo_unfreezes.`);
  return { suite: suites[0] ?? null, tests: suites.length ? [] : what, devices: devicesNamed(on) };
}

/** The devices with these names, the same as in the workflows. */
export function devicesNamed(names: string): DeviceJob[] {
  const wanted = [...new Set(names.split(',').filter(Boolean))];
  if (!wanted.length) throw new Error('Say on which devices, for example api-31,api-37.');
  if (wanted.length > MOST_EMULATORS) throw new Error(`At most ${MOST_EMULATORS} emulators run at the same time.`);
  return wanted.map((name) => selectDevices('', name)[0]!);
}

export const avdOf = (device: DeviceJob) => `frostnap-${device.device}`;
export const imageOf = (device: DeviceJob) => `system-images;android-${device.image};${device.target};x86_64`;

/** The first port that is not taken. An emulator uses two: the even one gives it its name in ADB. */
export function freePort(taken: number[]): number {
  for (let slot = 0; slot < MOST_EMULATORS; slot++) if (!taken.includes(FIRST_PORT + slot * 2)) return FIRST_PORT + slot * 2;
  throw new Error(`${MOST_EMULATORS} emulators are already on. Close one with: bun run e2e:local --stop <device>`);
}

/** The size and speed of the emulators of the workflows. */
export const AVD_CONFIG = { 'hw.cpu.ncore': '3', 'hw.ramSize': '4096M', 'disk.dataPartition.size': '6000M' };

/** Changes or adds each value of a config.ini. */
export function withConfig(ini: string, values: Record<string, string>): string {
  const kept = ini.split(/\r?\n/).filter((line) => line.trim() && !(line.split('=')[0]!.trim() in values));
  return [...kept, ...Object.entries(values).map(([key, value]) => `${key}=${value}`)].join('\n') + '\n';
}
