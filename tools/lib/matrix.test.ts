import { describe, expect, test } from 'bun:test';
import downloads from '../ci/downloads.json';
import { STEPS } from '../e2e/suites';
import { SUITES } from './ci-report';
import { devicesOf, GROUPS, PARTS, partOf, selectDevices } from './matrix';

describe('devicesOf', () => {
  test('a pull request covers both main suites on every Android version', () => {
    const jobs = devicesOf('pull-request');
    for (const v of [31, 32, 33, 34, 35, 36, 37])
      for (const suite of ['access', 'lifecycle']) expect(jobs.filter((j) => j.suite === suite && j.device === `api-${v}`)).toHaveLength(1);
    expect(jobs.filter((j) => j.suite === 'ui').map((j) => j.device)).toEqual(['phone-en', 'phone-pt', 'foldable-en', 'foldable-pt', 'tablet']);
  });
  test('no half of the screens is left out', () => {
    const halves: Record<string, (string | undefined)[]> = {};
    for (const { device, suite } of devicesOf('pull-request').filter((j) => j.suite === 'ui')) {
      const part = partOf(suite, device);
      (halves[part ? device.slice(0, -part.length - 1) : device] ??= []).push(part);
    }
    for (const parts of Object.values(halves)) expect(parts).toEqual(parts.length === 1 ? [undefined] : [...PARTS]);
    expect(Object.keys(halves)).toEqual(['phone', 'foldable', 'tablet']);
  });
  test('only the screens have halves', () => expect(partOf('access', 'api-36-en')).toBeUndefined());
  for (const group of GROUPS) {
    const jobs = devicesOf(group);
    test(`${group}: names are unique and fit in a report`, () => {
      const names = jobs.map((j) => `${j.suite}-${j.device}`);
      expect(new Set(names).size).toBe(names.length);
      for (const j of jobs) expect(j.device).toMatch(/^[a-z0-9.-]{1,30}$/);
    });
    // Nobody waits for the nightly, so only it may be longer.
    if (group !== 'nightly') test(`${group}: fits in the 20 jobs that run at the same time`, () => expect(jobs.length).toBeLessThanOrEqual(20));
    test(`${group}: suites and downloads exist`, () => {
      for (const j of jobs) {
        expect(STEPS[j.suite].length).toBeGreaterThan(0);
        expect(Object.keys(downloads)).toContain(j.shizuku);
      }
    });
  }
  test('nothing is optional before a release', () => expect(devicesOf('release').some((j) => j.optional)).toBe(false));
});

describe('selectDevices', () => {
  const names = (suite: string, device: string) => selectDevices(suite, device).map((j) => `${j.suite} ${j.device}`);
  test('takes one device of any group', () => {
    expect(names('touches', 'api-34')).toEqual(['touches api-34']);
    expect(names('access', 'api-33')).toEqual(['access api-33']);
  });
  test('takes a whole suite, or everything on a device', () => {
    expect(names('ui', '')).toEqual(['ui phone-en', 'ui phone-pt', 'ui foldable-en', 'ui foldable-pt', 'ui tablet']);
    expect(names('all', 'api-31')).toEqual(['access api-31', 'lifecycle api-31', 'screen api-31', 'stress api-31', 'touches api-31', 'freeze api-31', 'switches api-31', 'root api-31', 'root-restart api-31']);
  });
  test('takes several devices, and refuses the list when one does not exist', () => {
    expect(names('access', 'api-31,api-36')).toEqual(['access api-31', 'access api-36']);
    expect(() => selectDevices('access', 'api-31,api-99')).toThrow('on "api-99"');
  });
  test('says what exists when nothing matches', () => expect(() => selectDevices('ui', 'api-31')).toThrow('ui phone-en'));
  test('a suite and a device point to one job only', () => {
    const all = names('', '');
    expect(new Set(all).size).toBe(all.length);
  });
  // The last choice is not a suite. It builds the app again and uses no device.
  test('the form of the workflow offers every suite', async () => {
    const workflow = Bun.YAML.parse(await Bun.file('.github/workflows/nightly.yml').text()) as { on: { workflow_dispatch: { inputs: { suite: { options: string[] } } } } };
    expect(workflow.on.workflow_dispatch.inputs.suite.options).toEqual(['all', ...SUITES, 'reproducible']);
  });
});
