// The results the CI jobs write, and the pull request comment made from them.
// The files come from a pull request run, so everything in them is checked before use.

export const SUITES = ['access', 'lifecycle', 'ui', 'upgrade', 'coexist', 'stress', 'touches', 'freeze', 'screen', 'switches', 'root', 'root-restart'] as const;
export type Suite = (typeof SUITES)[number];

export interface DeviceResult {
  schema: 1;
  kind: 'device';
  suite: Suite;
  /** For example "api-31", "phone" or "tablet". */
  device: string;
  status: 'passed' | 'failed';
  /** How many tests passed, the unstable ones included. */
  passed: number;
  failed: string[];
  /** Tests that failed and then passed when repeated. */
  flaky: string[];
  seconds: number;
}

export interface BuildResult {
  schema: 1;
  kind: 'build';
  /** Size of the APK of the main branch, or null when there is none to compare with. */
  baselineBytes: number | null;
}

export type Result = DeviceResult | BuildResult;

export interface Apk {
  name: string;
  url: string;
  bytes: number;
  sha256: string;
}

export interface Report {
  conclusion: string;
  sha: string;
  runUrl: string;
  apk: Apk | null;
  results: Result[];
  failedJobs: { name: string; url: string }[];
}

/** Goes into the comment so the next run finds and replaces it. */
export const MARKER = '<!-- frostnap-ci -->';

const ANDROID: Record<string, string> = {
  'api-31': 'Android 12',
  'api-32': 'Android 12L',
  'api-33': 'Android 13',
  'api-34': 'Android 14',
  'api-35': 'Android 15',
  'api-36': 'Android 16',
  'api-37': 'Android 17',
};
const MAX_LISTED = 30;

const isCount = (v: unknown): v is number => typeof v === 'number' && Number.isInteger(v) && v >= 0 && v < 1e10;
const testNames = (v: unknown): string[] | null =>
  Array.isArray(v) && v.length <= 5000 && v.every((x) => typeof x === 'string') ? v.map((x: string) => x.replace(/[^\w.#[\] -]/g, '').slice(0, 160)) : null;

/** Reads one result file. Returns null for anything that is not exactly what the jobs write. */
export function parseResult(text: string): Result | null {
  let raw: unknown;
  try {
    raw = JSON.parse(text);
  } catch {
    return null;
  }
  if (!raw || typeof raw !== 'object') return null;
  const r = raw as Record<string, unknown>;
  if (r.schema !== 1) return null;
  if (r.kind === 'build') {
    if (r.baselineBytes !== null && !isCount(r.baselineBytes)) return null;
    return { schema: 1, kind: 'build', baselineBytes: r.baselineBytes };
  }
  if (r.kind !== 'device') return null;
  const failed = testNames(r.failed);
  const flaky = testNames(r.flaky);
  if (!SUITES.includes(r.suite as Suite) || typeof r.device !== 'string' || !/^[a-z0-9.-]{1,30}$/.test(r.device)) return null;
  if ((r.status !== 'passed' && r.status !== 'failed') || !isCount(r.passed) || !isCount(r.seconds) || !failed || !flaky) return null;
  return { schema: 1, kind: 'device', suite: r.suite as Suite, device: r.device, status: r.status, passed: r.passed, failed, flaky, seconds: r.seconds };
}

export function formatBytes(bytes: number): string {
  if (Math.abs(bytes) < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`;
}

const escape = (s: string) => s.replace(/[\\`*_{}[\]<>()#|!~@]/g, (c) => `\\${c}`).replace(/\s+/g, ' ');

function cell(r: DeviceResult | undefined): string {
  if (!r) return '– no result';
  const icon = r.status === 'failed' ? '❌' : r.flaky.length ? '⚠️' : '✅';
  const extra = [r.failed.length && `${r.failed.length} failed`, r.flaky.length && `${r.flaky.length} unstable`].filter(Boolean);
  return `${icon} ${r.passed} passed${extra.length ? `, ${extra.join(', ')}` : ''}`;
}

/** One line per test, with every device where it happened. */
function testList(title: string, devices: DeviceResult[], pick: (r: DeviceResult) => string[]): string[] {
  const where = new Map<string, string[]>();
  for (const r of devices) for (const t of pick(r)) where.set(t, [...(where.get(t) ?? []), escape(r.device)]);
  if (!where.size) return [];
  const items = [...where].sort(([a], [b]) => a.localeCompare(b)).map(([t, names]) => `- \`${t}\` on ${[...new Set(names)].sort().join(', ')}`);
  const more = items.length > MAX_LISTED ? [`- and ${items.length - MAX_LISTED} more, in the run`] : [];
  return ['', `**${title}**`, '', ...items.slice(0, MAX_LISTED), ...more];
}

/** The whole comment, in Markdown. */
export function renderComment(report: Report): string {
  const devices = report.results.filter((r): r is DeviceResult => r.kind === 'device');
  const build = report.results.find((r): r is BuildResult => r.kind === 'build');
  const find = (suite: Suite, device: string) => devices.find((r) => r.suite === suite && r.device === device);
  const ok = report.conclusion === 'success';
  const out = [MARKER, ok ? '### ✅ Every check passed' : report.conclusion === 'cancelled' ? '### ⏹️ The checks were cancelled' : '### ❌ Some checks failed', ''];

  if (report.apk) {
    const { name, url, bytes, sha256 } = report.apk;
    const diff = build?.baselineBytes ? bytes - build.baselineBytes : null;
    const size = `${formatBytes(bytes)}${diff === null ? '' : `, ${diff > 0 ? '+' : ''}${formatBytes(diff)} against main`}`;
    out.push(`**[Download ${escape(name)}](${url})** (${size})`, '');
    out.push('It installs as a separate app, "Frostnap Preview". GitHub asks you to sign in to download.', '', `SHA-256: \`${sha256}\``, '');
  } else out.push(ok ? 'Only documentation changed, so the app was not built.' : 'There is no APK for this commit.', '');

  if (devices.length) {
    out.push('| Android | Shizuku access | App lifecycle |', '|---|---|---|');
    for (const [api, name] of Object.entries(ANDROID)) out.push(`| ${name} (API ${api.slice(4)}) | ${cell(find('access', api))} | ${cell(find('lifecycle', api))} |`);
    const rest = devices.filter((r) => r.suite === 'ui' || r.suite === 'upgrade').sort((a, b) => a.suite.localeCompare(b.suite) || a.device.localeCompare(b.device));
    if (rest.length) {
      out.push('', '| Other checks | Result |', '|---|---|');
      for (const r of rest) out.push(`| ${r.suite === 'ui' ? `Interface, ${escape(r.device)}` : 'Update over the main version'} | ${cell(r)} |`);
    }
  }
  out.push(...testList('Failed tests', devices, (r) => r.failed));
  out.push(...testList('Unstable tests: failed once, then passed', devices, (r) => r.flaky));
  // The table already shows the devices that sent a result.
  const shown = new Set(devices.map((r) => `devices / ${r.suite}, ${r.device}`));
  const jobs = report.failedJobs.filter((j) => !shown.has(j.name));
  if (jobs.length) out.push('', '**Failed jobs**', '', ...jobs.slice(0, MAX_LISTED).map((j) => `- [${escape(j.name)}](${j.url})`));
  out.push('', `Commit ${report.sha.slice(0, 7)} · [full run](${report.runUrl})`);
  return out.join('\n') + '\n';
}
