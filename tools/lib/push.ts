// What git tells the pre-push hook: one line per ref, "<local ref> <local id> <remote ref> <remote id>".

/** The branches of this push that only change through a pull request. */
export function protectedRefs(input: string): string[] {
  return input
    .split('\n')
    .map((line) => line.trim().split(' ')[2] ?? '')
    .filter((ref) => ref === 'refs/heads/main');
}
