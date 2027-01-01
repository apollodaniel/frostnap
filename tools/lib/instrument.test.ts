import { describe, expect, test } from 'bun:test';
import { parseInstrumentation, restOf } from './instrument';

const start = (cls: string, name: string) => `INSTRUMENTATION_STATUS: class=a.b.${cls}\nINSTRUMENTATION_STATUS: test=${name}\nINSTRUMENTATION_STATUS_CODE: 1\n`;
const end = (cls: string, name: string, code: number, stack = '') =>
  `INSTRUMENTATION_STATUS: class=a.b.${cls}\n${stack ? `INSTRUMENTATION_STATUS: stack=${stack}\n` : ''}INSTRUMENTATION_STATUS: test=${name}\nINSTRUMENTATION_STATUS_CODE: ${code}\n`;
const OK = 'INSTRUMENTATION_RESULT: stream=\n\nOK (2 tests)\n\nINSTRUMENTATION_CODE: -1\n';

describe('parseInstrumentation', () => {
  test('reads tests that passed and were skipped', () => {
    const r = parseInstrumentation(start('A', 'x') + end('A', 'x', 0) + start('A', 'y') + end('A', 'y', -3) + OK);
    expect(r.crash).toBeNull();
    expect(r.tests.map((t) => [t.name, t.status])).toEqual([
      ['A#x', 'passed'],
      ['A#y', 'skipped'],
    ]);
  });
  test('keeps the whole stack of a failure', () => {
    const r = parseInstrumentation(start('A', 'x') + end('A', 'x', -2, 'java.lang.AssertionError: no\n\tat a.b.A.x(A.kt:1)') + OK);
    expect(r.tests).toEqual([{ name: 'A#x', status: 'failed', stack: 'java.lang.AssertionError: no\n\tat a.b.A.x(A.kt:1)' }]);
  });
  test('names of parameterized tests are kept', () => {
    const r = parseInstrumentation(start('A', 'x[en night=false font=1.0]') + end('A', 'x[en night=false font=1.0]', 0) + OK);
    expect(r.tests[0]?.name).toBe('A#x[en night=false font=1.0]');
  });
  test('a process that dies fails the test that was running', () => {
    const r = parseInstrumentation(start('A', 'x') + 'INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n');
    expect(r.crash).toBe('Process crashed.');
    expect(r.tests[0]).toMatchObject({ name: 'A#x', status: 'failed' });
  });
  test('counts the tests that never started', () => {
    const counted = (text: string) => text.replaceAll('INSTRUMENTATION_STATUS: test=', 'INSTRUMENTATION_STATUS: numtests=3\nINSTRUMENTATION_STATUS: test=');
    expect(parseInstrumentation(counted(start('A', 'x') + end('A', 'x', 0) + start('A', 'y'))).missing).toBe(1);
    expect(parseInstrumentation(counted(start('A', 'x') + end('A', 'x', 0))).missing).toBe(2);
    expect(parseInstrumentation(start('A', 'x') + end('A', 'x', 0) + OK).missing).toBe(0);
  });
  test('the rest starts at the class that was cut', () => {
    const tests = ['a.A', 'b.B#x', 'b.B#y', 'c.C'];
    expect(restOf(tests, 'B#y')).toEqual(['b.B#x', 'b.B#y', 'c.C']);
    expect(restOf(tests, 'C#z[en font=2.0]')).toEqual(['c.C']);
    expect(restOf(tests, undefined)).toEqual(tests);
  });
  test('output that stops halfway is a crash', () => {
    expect(parseInstrumentation('').crash).toContain('did not get to its end');
    expect(parseInstrumentation(start('A', 'x') + end('A', 'x', 0)).crash).toContain('did not get to its end');
  });
});
