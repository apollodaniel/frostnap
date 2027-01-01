// bun run store:check
// Checks the texts and pictures for the stores, in fastlane/, and the recipe of F-Droid, in fdroid/.
import { join } from 'node:path';
import { versionCodeOf, versionOf } from './lib/release';
import { recipeProblems, storeProblems, type StoreFiles } from './lib/store';

const ROOT = join(import.meta.dirname, '..');
const METADATA = join(ROOT, 'fastlane/metadata/android');

const properties = await Bun.file(join(ROOT, 'gradle.properties')).text();
const version = versionOf(properties);
const versionCode = versionCodeOf(properties);

const files: StoreFiles = new Map();
for await (const path of new Bun.Glob('**/*').scan({ cwd: METADATA, dot: true })) files.set(path, await Bun.file(join(METADATA, path)).bytes());

const recipe = await Bun.file(join(ROOT, 'fdroid/io.github.apollodaniel.frostnap.yml')).text();
const problems = [...storeProblems(files, versionCode), ...recipeProblems(recipe, version, versionCode)];
for (const p of problems) console.error(`  ${p}`);
if (problems.length) {
  console.error(`\nstore:check: ${problems.length} problem(s).`);
  process.exit(1);
}
console.log(`store:check: ok (${files.size} files, version ${version}).`);
