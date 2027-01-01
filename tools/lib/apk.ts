// Signing must only add the signature. F-Droid copies the signature of the published APK to the one
// it built, and Android refuses the result if a single byte of the rest is different.

const SIGNATURE_FILE = /^META-INF\/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC))$/;
const SIGNATURE_BLOCK = 'APK Sig Block 42';

interface Entry {
  name: string;
  /** Where it starts in the file. */
  offset: number;
  /** Its bytes in the list at the end of the file. */
  listed: Uint8Array;
}

interface Zip {
  entries: Entry[];
  /** Where the list at the end of the file starts. */
  list: number;
}

function readZip(bytes: Uint8Array): Zip {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  let end = bytes.length - 22;
  while (end >= 0 && view.getUint32(end, true) !== 0x06054b50) end--;
  if (end < 0) throw new Error('This file is not an APK.');
  const count = view.getUint16(end + 10, true);
  const list = view.getUint32(end + 16, true);
  const entries: Entry[] = [];
  let at = list;
  for (let i = 0; i < count; i++) {
    if (at + 46 > end || view.getUint32(at, true) !== 0x02014b50) throw new Error('The list of files of this APK is damaged.');
    const nameLength = view.getUint16(at + 28, true);
    const next = at + 46 + nameLength + view.getUint16(at + 30, true) + view.getUint16(at + 32, true);
    entries.push({ name: new TextDecoder().decode(bytes.subarray(at + 46, at + 46 + nameLength)), offset: view.getUint32(at + 42, true), listed: bytes.subarray(at, next) });
    at = next;
  }
  return { entries, list };
}

/** What signing changed besides adding the signature. An empty list means that the rest is the same, byte by byte. */
export function signingChanges(unsigned: Uint8Array, signed: Uint8Array): string[] {
  const before = readZip(unsigned);
  const after = readZip(signed);
  const block = new TextDecoder('latin1').decode(signed.subarray(Math.max(0, after.list - SIGNATURE_BLOCK.length), after.list));
  if (block !== SIGNATURE_BLOCK) return ['The APK is not signed.'];

  const out: string[] = [];
  const found = new Map(after.entries.map((e) => [e.name, e]));
  const starts = [...before.entries.map((e) => e.offset), before.list].sort((a, b) => a - b);
  for (const entry of before.entries) {
    const other = found.get(entry.name);
    found.delete(entry.name);
    const next = starts.find((start) => start > entry.offset)!;
    const same =
      other &&
      Buffer.compare(entry.listed, other.listed) === 0 &&
      Buffer.compare(unsigned.subarray(entry.offset, next), signed.subarray(entry.offset, next)) === 0;
    if (!same) out.push(`${entry.name} is ${other ? 'not the same, or is in another place' : 'missing'}.`);
  }
  for (const name of found.keys()) if (!SIGNATURE_FILE.test(name)) out.push(`${name} was added.`);
  return out;
}
