// Decides whether a change can reach the app, or only its documentation.

const DOCUMENTATION = [/^[^/]+\.md$/, /^docs\//, /^\.github\/(?:[^/]+\/)*[^/]+\.md$/, /^(?:LICENSE|NOTICE)$/];

/** True only when every file is known to be documentation. With no files there is nothing to go by, so the answer is no. */
export function isOnlyDocumentation(files: string[]): boolean {
  return files.length > 0 && files.every((file) => DOCUMENTATION.some((pattern) => pattern.test(file)));
}
