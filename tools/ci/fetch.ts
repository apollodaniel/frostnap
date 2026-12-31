// bun tools/ci/fetch.ts <name> <file>
// Downloads one of the files in downloads.json and refuses it if the hash is not the expected one.
import downloads from './downloads.json';

const [name = '', file = ''] = process.argv.slice(2);
const entry = (downloads as Record<string, { url: string; sha256: string }>)[name];
if (!entry || !file) {
  console.error(`Usage: fetch <${Object.keys(downloads).join(' | ')}> <file>`);
  process.exit(2);
}
let error = '';
for (let attempt = 1; attempt <= 3; attempt++) {
  try {
    const res = await fetch(entry.url, { signal: AbortSignal.timeout(120_000) });
    if (!res.ok) throw new Error(`status ${res.status}`);
    const bytes = await res.arrayBuffer();
    const hash = new Bun.CryptoHasher('sha256').update(bytes).digest('hex');
    if (hash !== entry.sha256) {
      console.error(`${name}: the SHA-256 is ${hash}, and ${entry.sha256} was expected.`);
      process.exit(1);
    }
    await Bun.write(file, bytes);
    console.log(`${name}: ${bytes.byteLength} bytes, hash checked.`);
    process.exit(0);
  } catch (e) {
    error = String(e);
    await Bun.sleep(attempt * 2_000);
  }
}
console.error(`${name}: ${error}`);
process.exit(1);
