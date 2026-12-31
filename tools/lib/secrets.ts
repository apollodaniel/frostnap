// Secret scanning for files git is about to version.
// Two sources: the values in config.local.json, and well-known credential formats.
// Used by tools/secrets-check.ts, which runs in the pre-commit and pre-push hooks and in CI.

/**
 * Fields of config.local.json that are not secret (path with `*` for a list index or any key),
 * for example 'server.port'. Any other text of 6 characters or more is treated as a secret.
 */
const NOT_SECRET: string[] = [];

/** Shorter text is not treated as a secret, so "app" or "8787" do not match everywhere. */
export const MIN_SECRET_LENGTH = 6;

/** Credential formats that must never be committed, even when they are not in config.local.json. */
const PATTERNS: { name: string; regex: RegExp }[] = [
  { name: 'private key', regex: /-----BEGIN (?:[A-Z]+ )*PRIVATE KEY-----/ },
  { name: 'GitHub token', regex: /\b(?:gh[pousr]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{50,})\b/ },
  { name: 'Google API key', regex: /\bAIza[0-9A-Za-z_-]{35}\b/ },
  { name: 'AWS access key', regex: /\b(?:AKIA|ASIA)[0-9A-Z]{16}\b/ },
];

/** Paths of one machine. The repository is public, so they do not belong in it. */
const HOME_PATH = /(?:\/home\/|\/Users\/|[A-Z]:\\Users\\)(?!runner\b|user\b|you\b)[A-Za-z0-9._-]+/;

function matches(path: string[], pattern: string): boolean {
  const parts = pattern.split('.');
  if (parts.length !== path.length) return false;
  return parts.every((p, i) => p === '*' || p === path[i]);
}

/** Every text value of the config that is a secret, without repetition. */
export function collectSecrets(raw: unknown): string[] {
  const out = new Set<string>();
  const walk = (v: unknown, path: string[]) => {
    if (typeof v === 'string') {
      const s = v.trim();
      if (s.length >= MIN_SECRET_LENGTH && !NOT_SECRET.some((p) => matches(path, p))) {
        out.add(s);
        // A link with a token in the query: the token alone is a secret too.
        const token = /[?&]token=([^&#\s]+)/.exec(s)?.[1];
        if (token && token.length >= MIN_SECRET_LENGTH) out.add(token);
      }
      return;
    }
    if (Array.isArray(v)) v.forEach((x, i) => walk(x, [...path, String(i)]));
    else if (v && typeof v === 'object') for (const [k, x] of Object.entries(v)) walk(x, [...path, k]);
  };
  walk(raw, []);
  return [...out];
}

/** A secret that can be printed without leaking it: the first 3 characters and the length. */
export function mask(secret: string): string {
  return `${secret.slice(0, 3)}… (${secret.length} characters)`;
}

/**
 * The secret inside base64 text: the 3 possible forms, by 3-byte alignment,
 * without the ends that depend on the neighbours.
 */
export function base64Forms(secret: string): string[] {
  const out: string[] = [];
  for (let pad = 0; pad < 3; pad++) {
    const b64 = Buffer.from('\0'.repeat(pad) + secret, 'utf8').toString('base64').replace(/=+$/, '');
    const start = pad === 0 ? 0 : Math.ceil((pad * 4) / 3) + 1;
    const core = b64.slice(start, b64.length - 3);
    if (core.length >= 12) {
      out.push(core);
      out.push(core.replace(/\+/g, '-').replace(/\//g, '_'));
    }
  }
  return out;
}

/** Which secrets appear in the text, as they are or in base64 (for those of 16 characters or more). */
export function findSecrets(text: string, secrets: string[]): string[] {
  return secrets.filter((s) => text.includes(s) || (s.length >= 16 && base64Forms(s).some((f) => text.includes(f))));
}

/** Known credential formats and machine paths found in the text, described without the value. */
export function findPatterns(text: string): string[] {
  const out = PATTERNS.filter((p) => p.regex.test(text)).map((p) => p.name);
  if (HOME_PATH.test(text)) out.push('path of a personal folder');
  return out;
}
