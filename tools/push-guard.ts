// The pre-push hook: main only changes through a pull request.
import { protectedRefs } from './lib/push';

if (protectedRefs(await Bun.stdin.text()).length) {
  console.error('Do not push to main. Push a branch and open a pull request.');
  process.exit(1);
}
