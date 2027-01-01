// Reads the raw output of `am instrument -r`.

export interface TestCase {
  name: string;
  status: 'passed' | 'failed' | 'skipped';
  /** The error and its stack, for a failed test. */
  stack: string;
}

export interface Instrumentation {
  tests: TestCase[];
  /** Set when the run did not get to its end, for example because the process died. */
  crash: string | null;
  /** How many tests never started, because the run stopped before them. */
  missing: number;
}

const PASSED = 0;
const STARTED = 1;
const SKIPPED = [-3, -4];

export function parseInstrumentation(output: string): Instrumentation {
  const tests: TestCase[] = [];
  let values: Record<string, string> = {};
  let key = '';
  let running: string | null = null;
  let finished = false;
  let message = '';
  let expected = 0;

  const nameOf = (v: Record<string, string>) => (v.class && v.test ? `${v.class.split('.').pop()}#${v.test}` : null);

  for (const line of output.split(/\r?\n/)) {
    const status = /^INSTRUMENTATION_STATUS: ([^=]+)=(.*)$/.exec(line);
    const code = /^INSTRUMENTATION_STATUS_CODE: (-?\d+)/.exec(line);
    if (status) {
      key = status[1]!;
      values[key] = status[2]!;
    } else if (code) {
      const n = Number(code[1]);
      const name = nameOf(values);
      expected = Math.max(expected, Number(values.numtests ?? 0));
      if (name && n === STARTED) running = name;
      else if (name) {
        running = null;
        tests.push({ name, status: n === PASSED ? 'passed' : SKIPPED.includes(n) ? 'skipped' : 'failed', stack: n < 0 ? (values.stack ?? '') : '' });
      }
      values = {};
      key = '';
    } else if (/^INSTRUMENTATION_CODE: -1/.test(line)) finished = true;
    else if (/^INSTRUMENTATION_(RESULT|FAILED|ABORTED)/.test(line)) {
      key = '';
      const text = /(?:shortMsg|longMsg)=(.*)$/.exec(line)?.[1] ?? (line.startsWith('INSTRUMENTATION_RESULT') ? '' : line);
      if (text) message = text;
    } else if (key) values[key] += `\n${line}`;
  }

  if (running) tests.push({ name: running, status: 'failed', stack: `The test process ended in the middle of this test. ${message}`.trim() });
  const crash = finished && !message && !running ? null : message || 'The test run did not get to its end.';
  return { tests, crash, missing: Math.max(0, expected - tests.length) };
}

/** What to run after a run that stopped at the test [last]: its class, which may have more tests, and the ones after it. */
export function restOf(tests: string[], last: string | undefined): string[] {
  const from = tests.findIndex((t) => t.split('#')[0]!.split('.').pop() === last?.split('#')[0]);
  return tests.slice(Math.max(0, from));
}
