import { describe, expect, test } from 'bun:test';
import { commitProblems } from './commit-msg';

describe('commitProblems', () => {
  test.each([
    'feat: freeze a single app',
    'fix(doze): read the maintenance state',
    'feat!: drop the old profile format',
    'docs: explain Shizuku setup\n\nLonger text.\n\nCo-Authored-By: Someone <a@b.c>',
    'build(deps): Bump org.jetbrains.kotlin:kotlin-gradle-plugin from 2.5.0 to 2.5.10 in the kotlin group',
    'Merge pull request #1 from someone/branch',
    '# comment from git\nci: run the device matrix',
  ])('accepts %j', (message) => {
    expect(commitProblems(message)).toEqual([]);
  });

  test.each([
    ['', 'empty'],
    ['update stuff', 'not in the form'],
    ['feature: freeze apps', 'not a known type'],
    ['feat: Freeze apps', 'lowercase'],
    ['feat: freeze apps.', 'period'],
    ['feat: freeze apps\nmore text', 'second line'],
    [`feat: ${'a'.repeat(80)}`, 'limit is 72'],
  ])('refuses %j', (message, reason) => {
    expect(commitProblems(message).join('; ')).toContain(reason);
  });
});
