import { describe, expect, test } from 'bun:test';
import { type DeviceResult, MARKER, parseResult, renderComment, type Report } from './ci-report';

const device = (over: Partial<DeviceResult> = {}): DeviceResult => ({
  schema: 1,
  kind: 'device',
  suite: 'access',
  device: 'api-31',
  status: 'passed',
  passed: 8,
  failed: [],
  flaky: [],
  seconds: 90,
  ...over,
});
const report = (over: Partial<Report> = {}): Report => ({
  conclusion: 'success',
  sha: 'abcdef1234567890',
  runUrl: 'https://github.com/o/r/actions/runs/1',
  apk: { name: 'frostnap-pr-1-abcdef1.apk', url: 'https://github.com/o/r/actions/runs/1/artifacts/2', bytes: 2 * 1024 * 1024, sha256: 'f'.repeat(64) },
  results: [device()],
  failedJobs: [],
  ...over,
});

describe('parseResult', () => {
  test('reads what the jobs write', () => {
    expect(parseResult(JSON.stringify(device()))).toEqual(device());
    expect(parseResult('{"schema":1,"kind":"build","baselineBytes":null}')).toEqual({ schema: 1, kind: 'build', baselineBytes: null });
  });
  test.each([
    'not json',
    '[]',
    'null',
    JSON.stringify({ ...device(), schema: 2 }),
    JSON.stringify({ ...device(), suite: 'other' }),
    JSON.stringify({ ...device(), device: 'x](http://bad)' }),
    JSON.stringify({ ...device(), passed: -1 }),
    JSON.stringify({ ...device(), failed: 'all' }),
    '{"schema":1,"kind":"build","baselineBytes":"big"}',
  ])('refuses %j', (text) => {
    expect(parseResult(text)).toBeNull();
  });
  test('removes markup from test names', () => {
    const r = parseResult(JSON.stringify(device({ failed: ['a.B#c`](http://bad) @someone'] }))) as DeviceResult;
    expect(r.failed).toEqual(['a.B#c]httpbad someone']);
  });
});

describe('renderComment', () => {
  test('links the APK with size and hash', () => {
    const md = renderComment(report({ results: [device(), { schema: 1, kind: 'build', baselineBytes: 2 * 1024 * 1024 - 2048 }] }));
    expect(md.startsWith(MARKER)).toBe(true);
    expect(md).toContain('Every check passed');
    expect(md).toContain('/artifacts/2)** (2.00 MB, +2.0 KB against main)');
    expect(md).toContain('f'.repeat(64));
  });
  test('shows a version without a result', () => {
    const md = renderComment(report());
    expect(md).toContain('| Android 12 (API 31) | ✅ 8 passed | – no result |');
    expect(md).toContain('| Android 17 (API 37) | – no result | – no result |');
  });
  test('a test that failed in many places takes one line, and its job is not repeated', () => {
    const md = renderComment(
      report({
        conclusion: 'failure',
        results: [device({ status: 'failed', failed: ['A#x'], device: 'api-32' }), device({ status: 'failed', failed: ['A#x'] })],
        failedJobs: [
          { name: 'devices / access, api-31', url: 'https://github.com/o/r/job/1' },
          { name: 'static', url: 'https://github.com/o/r/job/2' },
        ],
      }),
    );
    expect(md).toContain('- `A#x` on api-31, api-32\n');
    expect(md).not.toContain('job/1');
    expect(md).toContain('[static](https://github.com/o/r/job/2)');
  });
  test('lists failed and unstable tests and jobs', () => {
    const md = renderComment(
      report({
        conclusion: 'failure',
        results: [device({ status: 'failed', failed: ['A#x'], flaky: ['A#y'] })],
        failedJobs: [{ name: 'e2e [x](y)', url: 'https://github.com/o/r/job/1' }],
      }),
    );
    expect(md).toContain('Some checks failed');
    expect(md).toContain('❌ 8 passed, 1 failed, 1 unstable');
    expect(md).toContain('- `A#x` on api-31');
    expect(md).toContain('- `A#y` on api-31');
    expect(md).toContain('- [e2e \\[x\\]\\(y\\)](https://github.com/o/r/job/1)');
  });
  test('says when only documentation changed', () => {
    const text = renderComment(report({ apk: null, results: [] }));
    expect(text).toContain('Every check passed');
    expect(text).toContain('Only documentation changed');
  });
  test('says when there is no APK', () => {
    expect(renderComment(report({ apk: null, results: [], conclusion: 'failure' }))).toContain('There is no APK');
  });
});
