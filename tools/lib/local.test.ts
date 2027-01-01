import { describe, expect, test } from 'bun:test';
import { avdOf, devicesNamed, freePort, imageOf, planRun, withConfig } from './local';

describe('planRun', () => {
  test('takes a whole suite', () => expect(planRun(['access'], 'api-31')).toMatchObject({ suite: 'access', tests: [] }));
  test('takes classes and single tests', () => {
    const tests = ['freeze.FreezeTest', 'ui.LookTest#everyScreen_isReadableAndAccessible'];
    expect(planRun(tests, 'api-31')).toMatchObject({ suite: null, tests });
  });
  test('refuses anything else', () => {
    expect(() => planRun([], 'api-31')).toThrow('Say what to run');
    expect(() => planRun(['access', 'lifecycle'], 'api-31')).toThrow('one suite at a time');
    expect(() => planRun(['freeze.FreezeTest; ls'], 'api-31')).toThrow('is not a suite');
  });
});

describe('devicesNamed', () => {
  test('knows the devices of the workflows', () => {
    const devices = devicesNamed('api-37,tablet');
    expect(devices.map(avdOf)).toEqual(['frostnap-api-37', 'frostnap-tablet']);
    expect(devices.map(imageOf)).toEqual(['system-images;android-37.0;google_apis;x86_64', 'system-images;android-36;google_apis;x86_64']);
  });
  test('refuses too many', () => expect(() => devicesNamed('api-31,api-34,api-36,api-37')).toThrow('At most 3'));
  test('refuses an unknown one', () => expect(() => devicesNamed('api-20')).toThrow('There is no'));
});

test('freePort takes the first one free, and refuses a fourth emulator', () => {
  expect(freePort([])).toBe(5580);
  expect(freePort([5580, 5584])).toBe(5582);
  expect(() => freePort([5580, 5582, 5584])).toThrow('already on');
});

test('withConfig changes what is there and adds the rest', () =>
  expect(withConfig('a = 1\nb=2\n\n', { a: '3', c: '4' })).toBe('b=2\na=3\nc=4\n'));
