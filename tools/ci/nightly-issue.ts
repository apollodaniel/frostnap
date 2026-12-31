// Keeps one issue about the nightly tests: opens or updates it when they fail, closes it when they pass.
import { GitHub, type Job } from '../lib/github';

const TITLE = 'The nightly tests are failing';
const runId = Number(process.env.GITHUB_RUN_ID);
const ok = process.env.NIGHTLY_OK === 'true';
if (!Number.isInteger(runId) || !process.env.NIGHTLY_OK) throw new Error('GITHUB_RUN_ID or NIGHTLY_OK is missing.');

const gh = GitHub.fromEnv();
const runUrl = `https://github.com/${gh.repo}/actions/runs/${runId}`;
const issues = await gh.all<{ number: number; title: string; user: { login: string }; pull_request?: unknown }>('/issues?state=open&creator=github-actions%5Bbot%5D');
const issue = issues.find((i) => i.title === TITLE && !i.pull_request);

if (ok) {
  if (issue) {
    await gh.write('POST', `/issues/${issue.number}/comments`, { body: `They passed again in [this run](${runUrl}).` });
    await gh.write('PATCH', `/issues/${issue.number}`, { state: 'closed', state_reason: 'completed' });
  }
  console.log(issue ? `Closed issue ${issue.number}.` : 'Nothing to report.');
  process.exit(0);
}

const jobs = await gh.all<Job>(`/actions/runs/${runId}/jobs?filter=latest`, 'jobs');
const failed = jobs.filter((j) => j.conclusion === 'failure' || j.conclusion === 'timed_out').map((j) => `- [${j.name.replace(/[[\]`<>]/g, '')}](${j.html_url})`);
const body = [`[This run](${runUrl}) failed on commit ${(process.env.GITHUB_SHA ?? '').slice(0, 7)}.`, '', ...failed, '', 'Each failed job keeps a video, the log and the state of the device in its artifacts.'].join('\n');
if (issue) await gh.write('POST', `/issues/${issue.number}/comments`, { body });
else await gh.write('POST', '/issues', { title: TITLE, body, labels: ['type: bug', 'area: ci'] });
console.log(issue ? `Commented on issue ${issue.number}.` : 'Opened an issue.');
