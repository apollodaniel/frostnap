// bun tools/ci/matrix.ts <group> [suite] [device]: writes the devices as an output of the workflow step.
// With a suite or a device, it takes only those, from any group.
import { appendFileSync } from 'node:fs';
import { devicesOf, GROUPS, type Group, selectDevices } from '../lib/matrix';

const [group, suite = '', device = ''] = process.argv.slice(2);
if (!GROUPS.includes(group as Group)) {
  console.error(`Usage: matrix <${GROUPS.join(' | ')}> [suite] [device]`);
  process.exit(2);
}
const chosen = (suite && suite !== 'all') || device;
const line = `matrix=${JSON.stringify(chosen ? selectDevices(suite, device) : devicesOf(group as Group))}\n`;
if (process.env.GITHUB_OUTPUT) appendFileSync(process.env.GITHUB_OUTPUT, line);
else process.stdout.write(line);
