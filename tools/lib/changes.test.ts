import { describe, expect, test } from 'bun:test';
import { isOnlyDocumentation } from './changes';

describe('isOnlyDocumentation', () => {
  test.each([[['README.md']], [['docs/testing.md', 'docs/images/home.png']], [['.github/PULL_REQUEST_TEMPLATE.md', 'LICENSE', 'NOTICE']]])('%p is documentation', (files) =>
    expect(isOnlyDocumentation(files)).toBe(true),
  );
  test.each([
    [['app/src/main/AndroidManifest.xml']],
    [['README.md', 'core/build.gradle.kts']],
    [['app/README.md']],
    [['.github/workflows/ci.yml']],
    [['.gitignore']],
    [['other/docs/page.md']],
    [['fastlane/metadata/android/en-US/title.txt']],
  ])('%p is not', (files) => expect(isOnlyDocumentation(files)).toBe(false));
  test('a file moved from the code into docs/ is a change in the code', () => {
    // Git lists both places when renames are off.
    expect(isOnlyDocumentation(['core/src/Rules.kt', 'docs/Rules.kt'])).toBe(false);
  });
  test('without a list of files, everything runs', () => expect(isOnlyDocumentation([])).toBe(false));
});
