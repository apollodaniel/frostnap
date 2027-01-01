// Which suites run on which devices. The workflows ask for a group by name.
import type { Suite } from './ci-report';

export interface DeviceJob {
  suite: Suite;
  /** The name in reports, for example "api-31" or "tablet". */
  device: string;
  /** The Android platform, as the SDK names it. */
  api: string;
  /** The version of the system image, when it is not the same as the platform. */
  image: string;
  /** The kind of system image. */
  target: string;
  /** The hardware profile of the emulator. */
  profile: string;
  /** The Shizuku to install: a name in tools/ci/downloads.json. */
  shizuku: string;
  /** A failure is shown but does not fail the run. Only for previews of Android. */
  optional: boolean;
}

export const GROUPS = ['pull-request', 'nightly', 'release'] as const;
export type Group = (typeof GROUPS)[number];

const VERSIONS = ['31', '32', '33', '34', '35', '36', '37'];
/** From Android 17 on, the SDK gives images a minor version too. */
const sdkName = (version: string) => (version === '37' ? '37.0' : version);

function job(suite: Suite, device: string, api: string, extra: Partial<DeviceJob> = {}): DeviceJob {
  return { suite, device, api, image: api, target: 'google_apis', profile: 'pixel_6', shizuku: 'shizuku-13.6.0', optional: false, ...extra };
}

const everyVersion = VERSIONS.flatMap((v) => (['access', 'lifecycle'] as const).map((suite) => job(suite, `api-${v}`, sdkName(v))));
/** The screens in two halves, as LookTest knows them. Each one is a job, because all of them take almost an hour. */
export const PARTS = ['en', 'pt'] as const;

/** The half that a device looks at, by the end of its name. Without one, it looks at everything. */
export const partOf = (suite: Suite, device: string) => (suite === 'ui' ? PARTS.find((part) => device.endsWith(`-${part}`)) : undefined);

const screens = [
  ...PARTS.map((part) => job('ui', `phone-${part}`, '36', { profile: 'pixel_7' })),
  ...PARTS.map((part) => job('ui', `foldable-${part}`, '36', { profile: 'pixel_fold' })),
  // In one piece, so that a pull request fits in the machines that run at the same time.
  job('ui', 'tablet', '36', { profile: 'pixel_tablet' }),
];
const full = [...everyVersion, ...screens, job('upgrade', 'api-36', '36')];

const nightly: DeviceJob[] = [
  // The longest ones come first, so they do not wait for a free machine.
  ...['31', '34', '36', '37'].map((v) => job('screen', `api-${v}`, sdkName(v))),
  ...['31', '34', '36', '37'].flatMap((v) => (['stress', 'touches'] as const).map((suite) => job(suite, `api-${v}`, sdkName(v)))),
  ...VERSIONS.map((v) => job('freeze', `api-${v}`, sdkName(v))),
  ...VERSIONS.map((v) => job('switches', `api-${v}`, sdkName(v))),
  ...VERSIONS.map((v) => job('root', `api-${v}`, sdkName(v))),
  ...VERSIONS.map((v) => job('root-restart', `api-${v}`, sdkName(v))),
  // The images with the Play Store are locked down like a real phone.
  ...['35', '36'].flatMap((v) => (['access', 'lifecycle'] as const).map((suite) => job(suite, `api-${v}-play`, v, { target: 'google_apis_playstore' }))),
  // New phones use memory pages of 16 KB.
  ...['35', '36', '37'].map((v) => job('access', `api-${v}-16k`, sdkName(v), { target: 'google_apis_ps16k' })),
  // The updates in the middle of the life of a version change the system too.
  ...['36.1', '37.2'].flatMap((v) => (['access', 'lifecycle'] as const).map((suite) => job(suite, `api-${v}`, v))),
  job('access', 'api-38-beta', '37.2', { image: '38.0-beta2', target: 'google_apis_ps16k', optional: true }),
  job('access', 'shizuku-13.5.4', '36', { shizuku: 'shizuku-13.5.4' }),
  job('access', 'shizuku-thedjchi', '36', { shizuku: 'shizuku-thedjchi-13.7.0' }),
  job('coexist', 'api-36', '36'),
];

export function devicesOf(group: Group): DeviceJob[] {
  return group === 'nightly' ? nightly : full;
}

/** The devices of any group with this suite and one of these names. An empty value, or "all", means any. */
export function selectDevices(suite: string, device: string): DeviceJob[] {
  const any = (value: string) => value === '' || value === 'all';
  const every = [...full, ...nightly];
  const found = every.filter((j) => (any(suite) || j.suite === suite) && (any(device) || device.split(',').includes(j.device)));
  // Without a job for each name, a typing mistake would pass as a test that ran.
  const missing = any(device) ? [] : device.split(',').filter((name) => !found.some((j) => j.device === name));
  if (!found.length || missing.length) throw new Error(`There is no "${suite}" on "${missing.join(',') || device}". These exist:\n${every.map((j) => `  ${j.suite} ${j.device}`).join('\n')}`);
  return found;
}
