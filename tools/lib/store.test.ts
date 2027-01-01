import { describe, expect, test } from 'bun:test';
import { LANGUAGES, pngSize, recipeProblems, storeProblems, type StoreFiles } from './store';

function png(width: number, height: number): Uint8Array {
  const bytes = new Uint8Array(33);
  bytes.set([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
  const view = new DataView(bytes.buffer);
  view.setUint32(16, width);
  view.setUint32(20, height);
  return bytes;
}

const text = (value: string) => new TextEncoder().encode(value);

/** A complete set for version 100, with some files changed, or removed when null. */
function files(changes: Record<string, Uint8Array | null> = {}): StoreFiles {
  const out: StoreFiles = new Map();
  for (const l of LANGUAGES) {
    out.set(`${l}/title.txt`, text('Frostnap\n'));
    out.set(`${l}/short_description.txt`, text('Freeze apps\n'));
    out.set(`${l}/full_description.txt`, text('One line.\n\n* Another\n'));
    out.set(`${l}/changelogs/100.txt`, text('The first version.\n'));
    out.set(`${l}/images/icon.png`, png(512, 512));
    out.set(`${l}/images/phoneScreenshots/1_home.png`, png(1080, 2400));
    out.set(`${l}/images/phoneScreenshots/2_settings.png`, png(1080, 2400));
  }
  for (const [path, bytes] of Object.entries(changes)) bytes ? out.set(path, bytes) : out.delete(path);
  return out;
}

describe('pngSize', () => {
  test('reads the size', () => expect(pngSize(png(1080, 2400))).toEqual({ width: 1080, height: 2400 }));
  test('a file that is not a PNG has none', () => {
    expect(pngSize(text('not a picture, but long enough to be one'))).toBeNull();
    expect(pngSize(png(1, 1).slice(0, 20))).toBeNull();
  });
});

describe('storeProblems', () => {
  test('a complete set has none', () => expect(storeProblems(files(), 100)).toEqual([]));

  test.each(['title.txt', 'short_description.txt', 'full_description.txt', 'changelogs/100.txt', 'images/icon.png'])('%s is needed in both languages', (name) => {
    for (const l of LANGUAGES) expect(storeProblems(files({ [`${l}/${name}`]: null }), 100)).toEqual([`${l}/${name} is missing.`]);
  });

  test.each([
    ['title.txt', 30],
    ['short_description.txt', 80],
    ['full_description.txt', 4000],
    ['changelogs/100.txt', 500],
  ])('the limit of %s is %i characters', (name, limit) => {
    const path = `pt-BR/${name}`;
    // Letters with accents take two bytes and count as one.
    expect(storeProblems(files({ [path]: text('ã'.repeat(limit) + '\n') }), 100)).toEqual([]);
    expect(storeProblems(files({ [path]: text('a'.repeat(limit + 1)) }), 100)).toEqual([`${path} has ${limit + 1} characters, and the limit is ${limit}.`]);
  });

  test('a new version needs its own changelog', () => expect(storeProblems(files(), 200)).toEqual(LANGUAGES.map((l) => `${l}/changelogs/200.txt is missing.`)));
  test('a changelog is named after a number', () => expect(storeProblems(files({ 'en-US/changelogs/0.1.0.txt': text('a') }), 100)[0]).toContain('versionCode'));
  test('an empty text is reported', () => expect(storeProblems(files({ 'en-US/title.txt': text('\n') }), 100)).toEqual(['en-US/title.txt is empty.']));
  test('spaces at the ends and HTML are reported', () => {
    expect(storeProblems(files({ 'en-US/full_description.txt': text(' a\n') }), 100)).toHaveLength(1);
    expect(storeProblems(files({ 'en-US/full_description.txt': text('a\n\n') }), 100)).toHaveLength(1);
    expect(storeProblems(files({ 'en-US/full_description.txt': text('<b>a</b>') }), 100)).toHaveLength(1);
  });
  test('the short description is one line without a final period', () => {
    expect(storeProblems(files({ 'en-US/short_description.txt': text('Freeze apps.') }), 100)).toHaveLength(1);
    expect(storeProblems(files({ 'en-US/short_description.txt': text('Freeze\napps') }), 100)).toHaveLength(1);
  });

  test('the icon has one size', () => expect(storeProblems(files({ 'en-US/images/icon.png': png(192, 192) }), 100)).toHaveLength(1));
  test('a screenshot is a PNG within the sizes', () => {
    const path = 'en-US/images/phoneScreenshots/1_home.png';
    expect(storeProblems(files({ [path]: text('no') }), 100)).toEqual([`${path} is not a PNG.`]);
    expect(storeProblems(files({ [path]: png(200, 2400) }), 100)).toHaveLength(1);
    expect(storeProblems(files({ [path]: png(1080, 4000) }), 100)).toHaveLength(1);
  });
  test('a picture in one language has to be in the other', () =>
    expect(storeProblems(files({ 'en-US/images/phoneScreenshots/3_about.png': png(1080, 2400) }), 100)).toEqual(['en-US has images/phoneScreenshots/3_about.png, and pt-BR does not.']));
  test('too few screenshots are reported', () => {
    const none = Object.fromEntries([...files().keys()].filter((p) => p.includes('1_home')).map((p) => [p, null]));
    expect(storeProblems(files(none), 100)).toHaveLength(2);
  });
  test('files and languages the stores would ignore are reported', () => {
    expect(storeProblems(files({ 'en-US/sumary.txt': text('a') }), 100)).toEqual(['en-US/sumary.txt is not a file the stores read.', 'en-US has sumary.txt, and pt-BR does not.']);
    expect(storeProblems(files({ 'pt/title.txt': text('a') }), 100)).toEqual(['pt/title.txt is not in the folder of a language of the app.']);
  });
});

describe('recipeProblems', () => {
  const recipe = `Builds:
  - versionName: 0.1.0
    versionCode: 100
    commit: v0.1.0

UpdateCheckData: gradle.properties|versionCode=(\\d+)|.|versionName=(.+)
CurrentVersion: 0.1.0
CurrentVersionCode: 100
`;
  test('a recipe of this version has none', () => expect(recipeProblems(recipe, '0.1.0', 100)).toEqual([]));
  test('a recipe of another version is reported, field by field', () => expect(recipeProblems(recipe, '0.2.0', 200)).toHaveLength(5));
  test('a missing field is reported', () => expect(recipeProblems(recipe.replace(/.*commit.*\n/, ''), '0.1.0', 100)).toEqual(['In the recipe, commit is missing, and v0.1.0 was expected.']));
});
