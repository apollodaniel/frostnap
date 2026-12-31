// bun tools/ci/matrix.ts <group>: writes the devices of a group as an output of the workflow step.
import { appendFileSync } from 'node:fs';
import { devicesOf, GROUPS, type Group } from '../lib/matrix';

const group = process.argv[2] as Group;
if (!GROUPS.includes(group)) {
  console.error(`Usage: matrix <${GROUPS.join(' | ')}>`);
  process.exit(2);
}
const line = `matrix=${JSON.stringify(devicesOf(group))}\n`;
if (process.env.GITHUB_OUTPUT) appendFileSync(process.env.GITHUB_OUTPUT, line);
else process.stdout.write(line);
