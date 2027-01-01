import { describe, expect, test } from 'bun:test';
import { signingChanges } from './apk';

interface File {
  name: string;
  data: string;
  /** Empty bytes before the data, as the alignment leaves. */
  padding?: number;
}

/** A small ZIP without compression, with a signature block when it has a signature. */
function zip(files: File[], block = ''): Uint8Array {
  const parts: Buffer[] = [];
  const list: Buffer[] = [];
  let at = 0;
  for (const { name, data, padding = 0 } of files) {
    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(name.length, 26);
    local.writeUInt16LE(padding, 28);
    const entry = Buffer.alloc(46);
    entry.writeUInt32LE(0x02014b50, 0);
    entry.writeUInt16LE(name.length, 28);
    entry.writeUInt32LE(at, 42);
    list.push(entry, Buffer.from(name));
    const bytes = Buffer.concat([local, Buffer.from(name), Buffer.alloc(padding), Buffer.from(data)]);
    parts.push(bytes);
    at += bytes.length;
  }
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(files.length, 10);
  end.writeUInt32LE(at + block.length, 16);
  return Buffer.concat([...parts, Buffer.from(block), ...list, end]);
}

const app: File[] = [
  { name: 'classes.dex', data: 'code', padding: 1 },
  { name: 'lib/x86/a.so', data: 'library', padding: 3 },
];
const signature: File[] = ['MANIFEST.MF', 'KEY.SF', 'KEY.RSA'].map((name) => ({ name: `META-INF/${name}`, data: 'x' }));
const BLOCK = 'the keyAPK Sig Block 42';

describe('signingChanges', () => {
  test('a signature changes nothing else', () => {
    expect(signingChanges(zip(app), zip(app, BLOCK))).toEqual([]);
    expect(signingChanges(zip(app), zip([...app, ...signature], BLOCK))).toEqual([]);
  });
  test('an APK without a signature is reported', () => expect(signingChanges(zip(app), zip(app))).toEqual(['The APK is not signed.']));
  test('other data is reported', () => {
    const changed = [app[0]!, { ...app[1]!, data: 'LIBRARY' }];
    expect(signingChanges(zip(app), zip(changed, BLOCK))).toEqual(['lib/x86/a.so is not the same, or is in another place.']);
  });
  test('another alignment is reported, and so is what it moves', () => {
    const moved = [{ ...app[0]!, padding: 7 }, app[1]!];
    expect(signingChanges(zip(app), zip(moved, BLOCK))).toHaveLength(2);
  });
  test('files that come and go are reported', () => {
    expect(signingChanges(zip(app), zip([app[0]!], BLOCK))).toEqual(['lib/x86/a.so is missing.']);
    expect(signingChanges(zip(app), zip([...app, { name: 'assets/new', data: 'x' }], BLOCK))).toEqual(['assets/new was added.']);
  });
  test('a file that is not an APK is refused', () => expect(() => signingChanges(zip(app), new Uint8Array(40))).toThrow('not an APK'));
});
