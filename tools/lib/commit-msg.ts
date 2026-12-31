// Commit message rules: Conventional Commits, in a form that reads well in the changelog.

export const TYPES = ['feat', 'fix', 'perf', 'refactor', 'docs', 'test', 'build', 'ci', 'chore', 'style', 'revert'];
const MAX_HEADER = 72;
const HEADER = /^(?<type>[a-z]+)(?:\((?<scope>[a-z0-9-]+)\))?(?<breaking>!)?: (?<subject>.+)$/;

/** Problems in one commit message. An empty list means it is fine. */
export function commitProblems(message: string): string[] {
  const lines = message.split('\n').filter((l) => !l.startsWith('#'));
  while (lines.length && !lines[0]!.trim()) lines.shift();
  const header = lines[0] ?? '';
  if (!header) return ['the message is empty'];
  if (/^(Merge|Revert) /.test(header)) return []; // written by git and by GitHub

  const m = HEADER.exec(header);
  if (!m?.groups) return [`"${header}" is not in the form "type: subject", for example "feat: freeze a single app"`];

  const out: string[] = [];
  const { type, scope, subject } = m.groups as { type: string; scope?: string; subject: string };
  if (!TYPES.includes(type)) out.push(`"${type}" is not a known type (${TYPES.join(', ')})`);
  if (scope !== 'deps' && header.length > MAX_HEADER) out.push(`the first line has ${header.length} characters, the limit is ${MAX_HEADER}`);
  if (/^[A-Z][a-z]/.test(subject) && scope !== 'deps') out.push('the subject starts with a lowercase letter');
  if (subject.endsWith('.')) out.push('the subject does not end with a period');
  if (lines.length > 1 && lines[1]!.trim()) out.push('the second line must be blank');
  return out;
}
