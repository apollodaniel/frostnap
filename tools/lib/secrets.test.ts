import { describe, expect, test } from 'bun:test';
import { collectSecrets, findPatterns, findSecrets, mask } from './secrets';

const config = {
  api: { key: 'sample-api-key-123456' },
  account: { password: 'secretPassword!' },
  items: [{ url: 'https://cdn.example/x?token=abc123def&id=1' }],
  short: { x: 'abc12' },
};

describe('collectSecrets', () => {
  const secrets = collectSecrets(config);
  test('takes keys and passwords', () => {
    expect(secrets).toContain('sample-api-key-123456');
    expect(secrets).toContain('secretPassword!');
  });
  test('takes the token inside a link', () => {
    expect(secrets).toContain('abc123def');
  });
  test('ignores short text', () => {
    expect(secrets).not.toContain('abc12');
    expect(collectSecrets({ x: 'abc12' })).toEqual([]);
  });
});

describe('findSecrets and mask', () => {
  test('finds only what is there', () => {
    expect(findSecrets('const k = "secret123";', ['secret123', 'something-else'])).toEqual(['secret123']);
  });
  test('mask does not show the whole secret', () => {
    expect(mask('secret123')).toBe('sec… (9 characters)');
  });
  test('finds the key inside base64, in any alignment', () => {
    const key = 'abcd1234-ef56-7890-abcd-ef1234567890';
    for (const prefix of ['{"k":"', '{"x":1,"k":"', '{"ab":"', ''])
      for (const encoding of ['base64', 'base64url'] as const) {
        const b64 = Buffer.from(`${prefix}${key}","s":"x"}`).toString(encoding);
        expect(findSecrets(`https://example/${b64}/manifest.json`, [key])).toEqual([key]);
      }
    expect(findSecrets(Buffer.from('{"s":"x"}').toString('base64'), [key])).toEqual([]);
  });
});

describe('findPatterns', () => {
  // Built in pieces so this file does not match its own rules.
  test('finds private keys and tokens', () => {
    expect(findPatterns(`-----BEGIN ${'RSA PRIVATE'} KEY-----`)).toEqual(['private key']);
    expect(findPatterns(`x = "${'ghp'}_${'a'.repeat(36)}"`)).toEqual(['GitHub token']);
  });
  test('finds paths of a personal folder, not the CI one', () => {
    expect(findPatterns(`see ${'/home'}/someone/projects`)).toEqual(['path of a personal folder']);
    expect(findPatterns('see /home/runner/work')).toEqual([]);
  });
  test('accepts ordinary text', () => {
    expect(findPatterns('dumpsys deviceidle force-idle deep')).toEqual([]);
  });
});
