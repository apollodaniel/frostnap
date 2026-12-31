// Writes, or updates, the one CI comment of a pull request.
// Runs in pr-comment.yml, from the main branch, after ci.yml ends. It never runs code from the pull request.
import { MARKER, parseResult, renderComment, type Result } from '../lib/ci-report';
import { type Artifact, GitHub, type Job, type Run } from '../lib/github';

const APK = /^frostnap-pr-\d+-[0-9a-f]{7}\.apk$/;
const RESULT = /^result-[a-z0-9.-]+\.json$/;
const MAX_RESULT_BYTES = 256 * 1024;

const runId = Number(process.env.RUN_ID);
if (!Number.isInteger(runId) || runId <= 0) throw new Error('RUN_ID is missing.');
const gh = GitHub.fromEnv();

const run = await gh.get<Run>(`/actions/runs/${runId}`);
if (run.event !== 'pull_request' || !run.head_repository) {
  console.log('Not a pull request run. Nothing to do.');
  process.exit(0);
}

const head = encodeURIComponent(`${run.head_repository.owner.login}:${run.head_branch}`);
const pulls = await gh.get<{ number: number; head: { sha: string } }[]>(`/pulls?state=open&head=${head}`);
const pull = pulls.find((p) => p.head.sha === run.head_sha);
if (!pull) {
  console.log('The pull request is closed or already has a newer commit. Nothing to do.');
  process.exit(0);
}

const artifacts = (await gh.all<Artifact>(`/actions/runs/${runId}/artifacts`, 'artifacts')).filter((a) => !a.expired);
const results: Result[] = [];
for (const a of artifacts) {
  if (!RESULT.test(a.name) || a.size_in_bytes > MAX_RESULT_BYTES) continue;
  const result = parseResult(new TextDecoder().decode(await gh.bytes(`/actions/artifacts/${a.id}/zip`)));
  if (result) results.push(result);
  else console.warn(`Ignored ${a.name}: not a valid result.`);
}

const apk = artifacts.find((a) => APK.test(a.name));
const jobs = await gh.all<Job>(`/actions/runs/${runId}/jobs?filter=latest`, 'jobs');
const body = renderComment({
  conclusion: run.conclusion ?? 'unknown',
  sha: run.head_sha,
  runUrl: run.html_url,
  apk: apk
    ? { name: apk.name, url: `${run.html_url}/artifacts/${apk.id}`, bytes: apk.size_in_bytes, sha256: (apk.digest ?? '').replace(/^sha256:/, '') || 'not available' }
    : null,
  results,
  failedJobs: jobs.filter((j) => j.conclusion === 'failure' || j.conclusion === 'timed_out').map((j) => ({ name: j.name, url: j.html_url })),
});

const comments = await gh.all<{ id: number; body: string; user: { login: string } }>(`/issues/${pull.number}/comments`);
const mine = comments.find((c) => c.user.login === 'github-actions[bot]' && c.body.startsWith(MARKER));
if (mine) await gh.write('PATCH', `/issues/comments/${mine.id}`, { body });
else await gh.write('POST', `/issues/${pull.number}/comments`, { body });
console.log(`${mine ? 'Updated' : 'Created'} the comment on pull request ${pull.number}, with ${results.length} results.`);
