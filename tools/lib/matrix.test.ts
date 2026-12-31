import { describe, expect, test } from 'bun:test';
import downloads from '../ci/downloads.json';
import { STEPS } from '../e2e/suites';
import { devicesOf, GROUPS } from './matrix';

describe('devicesOf', () => {
  test('a pull request covers both main suites on every Android version', () => {
    const jobs = devicesOf('pull-request');
    for (const v of [31, 32, 33, 34, 35, 36, 37])
      for (const suite of ['access', 'lifecycle']) expect(jobs.filter((j) => j.suite === suite && j.device === `api-${v}`)).toHaveLength(1);
    expect(jobs.filter((j) => j.suite === 'ui').map((j) => j.device)).toEqual(['phone', 'tablet', 'foldable']);
  });
  for (const group of GROUPS) {
    const jobs = devicesOf(group);
    test(`${group}: names are unique and fit in a report`, () => {
      const names = jobs.map((j) => `${j.suite}-${j.device}`);
      expect(new Set(names).size).toBe(names.length);
      for (const j of jobs) expect(j.device).toMatch(/^[a-z0-9.-]{1,30}$/);
    });
    test(`${group}: fits in the 20 jobs that run at the same time`, () => expect(jobs.length).toBeLessThanOrEqual(20));
    test(`${group}: suites and downloads exist`, () => {
      for (const j of jobs) {
        expect(STEPS[j.suite].length).toBeGreaterThan(0);
        expect(Object.keys(downloads)).toContain(j.shizuku);
      }
    });
  }
  test('nothing is optional before a release', () => expect(devicesOf('release').some((j) => j.optional)).toBe(false));
});
