// What the stores ask for: the texts and pictures in fastlane/, and the recipe of F-Droid.

/** Both languages of the app. The stores show the texts in English to everyone else. */
export const LANGUAGES = ['en-US', 'pt-BR'] as const;

/** In characters. F-Droid cuts what is longer, and the limit of the title is the one of Google Play, the shortest. */
const TEXTS = { 'title.txt': 30, 'short_description.txt': 80, 'full_description.txt': 4000 };
const CHANGELOG_LIMIT = 500;
const ICON = 'images/icon.png';
const SCREENSHOT = /^images\/phoneScreenshots\/[^/]+\.png$/;
const SCREENSHOTS = { min: 2, max: 8, minSide: 320, maxSide: 3840 };

/** The files of fastlane/metadata/android, by path, as in "en-US/title.txt". */
export type StoreFiles = Map<string, Uint8Array>;

/** The size of a PNG, or null when the file is not one. */
export function pngSize(bytes: Uint8Array): { width: number; height: number } | null {
  const signature = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];
  if (bytes.length < 24 || signature.some((b, i) => bytes[i] !== b)) return null;
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  return { width: view.getUint32(16), height: view.getUint32(20) };
}

function textProblems(path: string, bytes: Uint8Array | undefined, limit: number): string[] {
  if (!bytes) return [`${path} is missing.`];
  const text = new TextDecoder().decode(bytes).replace(/\n$/, '');
  if (!text.trim()) return [`${path} is empty.`];
  const out: string[] = [];
  const length = [...text].length;
  if (length > limit) out.push(`${path} has ${length} characters, and the limit is ${limit}.`);
  if (text !== text.trim()) out.push(`${path} starts or ends with a space or an empty line.`);
  if (/<[a-z/][^>]*>/i.test(text)) out.push(`${path} has HTML, which not every store shows.`);
  return out;
}

/** Everything wrong with the texts and pictures of this version. An empty list means they are complete. */
export function storeProblems(files: StoreFiles, versionCode: number): string[] {
  const out: string[] = [];
  const inside = (language: string) => [...files.keys()].filter((p) => p.startsWith(`${language}/`)).map((p) => p.slice(language.length + 1));

  for (const language of LANGUAGES) {
    for (const [name, limit] of Object.entries(TEXTS)) out.push(...textProblems(`${language}/${name}`, files.get(`${language}/${name}`), limit));

    const short = new TextDecoder().decode(files.get(`${language}/short_description.txt`)).trim();
    if (short.includes('\n')) out.push(`${language}/short_description.txt has more than one line.`);
    if (/[.!?]$/.test(short)) out.push(`${language}/short_description.txt ends with punctuation, which F-Droid asks to avoid.`);

    const changelogs = inside(language).filter((p) => p.startsWith('changelogs/'));
    for (const p of new Set([`changelogs/${versionCode}.txt`, ...changelogs])) {
      if (!/^changelogs\/\d+\.txt$/.test(p)) out.push(`${language}/${p} is not named after a versionCode.`);
      out.push(...textProblems(`${language}/${p}`, files.get(`${language}/${p}`), CHANGELOG_LIMIT));
    }

    const icon = files.get(`${language}/${ICON}`);
    const size = icon && pngSize(icon);
    if (!icon) out.push(`${language}/${ICON} is missing.`);
    else if (size?.width !== 512 || size.height !== 512) out.push(`${language}/${ICON} is not a PNG of 512 x 512.`);

    const screenshots = inside(language).filter((p) => SCREENSHOT.test(p));
    if (screenshots.length < SCREENSHOTS.min || screenshots.length > SCREENSHOTS.max) {
      out.push(`${language} has ${screenshots.length} screenshots, and the stores take ${SCREENSHOTS.min} to ${SCREENSHOTS.max}.`);
    }
    for (const p of screenshots) {
      const found = pngSize(files.get(`${language}/${p}`)!);
      if (!found) out.push(`${language}/${p} is not a PNG.`);
      else if (Math.min(found.width, found.height) < SCREENSHOTS.minSide || Math.max(found.width, found.height) > SCREENSHOTS.maxSide) {
        out.push(`${language}/${p} has ${found.width} x ${found.height}, and each side has to be from ${SCREENSHOTS.minSide} to ${SCREENSHOTS.maxSide}.`);
      }
    }

    // A file with the wrong name is not an error for the stores: they only leave it out.
    for (const p of inside(language)) {
      if (!(p in TEXTS) && p !== ICON && !SCREENSHOT.test(p) && !p.startsWith('changelogs/')) out.push(`${language}/${p} is not a file the stores read.`);
    }
    for (const other of LANGUAGES) {
      for (const p of inside(other)) if (!p.startsWith('changelogs/') && !(p in TEXTS) && p !== ICON && !files.has(`${language}/${p}`)) out.push(`${other} has ${p}, and ${language} does not.`);
    }
  }
  for (const p of files.keys()) if (!LANGUAGES.some((l) => p.startsWith(`${l}/`))) out.push(`${p} is not in the folder of a language of the app.`);
  return out;
}

/** What in the recipe of F-Droid does not fit this version of the app. */
export function recipeProblems(recipe: string, version: string, versionCode: number): string[] {
  const values = (key: string) => [...recipe.matchAll(new RegExp(`^[ -]*${key}: (.+)$`, 'gm'))].map((m) => m[1]!.trim());
  const expected: [string, string][] = [
    ['versionName', version],
    ['versionCode', String(versionCode)],
    ['commit', `v${version}`],
    ['CurrentVersion', version],
    ['CurrentVersionCode', String(versionCode)],
  ];
  return expected.flatMap(([key, value]) => {
    const found = values(key);
    return found.length === 1 && found[0] === value ? [] : [`In the recipe, ${key} is ${found.join(', ') || 'missing'}, and ${value} was expected.`];
  });
}
