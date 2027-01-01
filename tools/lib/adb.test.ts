import { describe, expect, test } from 'bun:test';
import { isBooted } from './adb';

const PACKAGES = 'package:/system/framework/framework-res.apk\nbar=HAS_DRAWN';

describe('isBooted', () => {
  test('ready when the animation is over and the packages answer', () => expect(isBooted(`boot=1\nanimation=stopped\n${PACKAGES}`)).toBe(true));
  test('ready when there was no animation, as on Android 16 and newer', () => expect(isBooted(`boot=1\nanimation=\n${PACKAGES}`)).toBe(true));
  test('not ready before that', () => {
    expect(isBooted(`boot=\nanimation=running\n`)).toBe(false);
    expect(isBooted(`boot=1\nanimation=running\n${PACKAGES}`)).toBe(false);
    expect(isBooted('boot=1\nanimation=stopped\ncmd: Can\'t find service: package')).toBe(false);
    expect(isBooted(`boot=1\nanimation=\n${PACKAGES.replace('HAS_DRAWN', '')}`)).toBe(false);
    expect(isBooted('error: device offline')).toBe(false);
  });
});
