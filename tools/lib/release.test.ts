import { describe, expect, test } from 'bun:test';
import { changelogEntry, releaseProblems, versionCodeOf, versionOf } from './release';

const CHANGELOG = `# Changelog

## [Unreleased]

## [0.2.0] - 2027-02-01

### Added

- Profiles.

## [0.1.0] - 2027-01-10

[Unreleased]: https://example.com
`;

describe('versionOf', () => {
  test('reads the version', () => expect(versionOf('a=1\nfrostnap.versionName=1.2.3\n')).toBe('1.2.3'));
  test('refuses anything that is not x.y.z', () => expect(() => versionOf('frostnap.versionName=1.2')).toThrow());
});

describe('versionCodeOf', () => {
  test('reads the number', () => expect(versionCodeOf('frostnap.versionName=1.2.3\nfrostnap.versionCode=10203\n')).toBe(10203));
  test('refuses anything else', () => {
    expect(() => versionCodeOf('frostnap.versionName=1.2.3')).toThrow();
    expect(() => versionCodeOf('frostnap.versionCode=1.2')).toThrow();
  });
});

describe('changelogEntry', () => {
  test('takes only the text of that version', () => expect(changelogEntry(CHANGELOG, '0.2.0')).toBe('### Added\n\n- Profiles.'));
  test('an empty or missing version has no text', () => {
    expect(changelogEntry(CHANGELOG, '0.1.0')).toBeNull();
    expect(changelogEntry(CHANGELOG, '9.9.9')).toBeNull();
  });
});

describe('releaseProblems', () => {
  const good = { tag: 'v0.2.0', version: '0.2.0', changelog: CHANGELOG, onMain: true, gate: 'success' };
  test('a good release has none', () => expect(releaseProblems(good)).toEqual([]));
  test('each rule is checked', () => {
    expect(releaseProblems({ ...good, tag: 'v0.2.1' })).toHaveLength(1);
    expect(releaseProblems({ ...good, tag: 'v0.1.0', version: '0.1.0' })).toHaveLength(1);
    expect(releaseProblems({ ...good, onMain: false })).toHaveLength(1);
    expect(releaseProblems({ ...good, gate: null })[0]).toContain('missing');
    expect(releaseProblems({ ...good, gate: 'failure' })).toHaveLength(1);
  });
});
