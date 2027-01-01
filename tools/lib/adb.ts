// ADB for one device, always with a time limit.
import { join } from 'node:path';

export interface Output {
  code: number;
  out: string;
}

const BOOT_STATE = [
  'echo "boot=$(getprop sys.boot_completed)"',
  'echo "animation=$(getprop init.svc.bootanim)"',
  'pm path android',
  // An app that opens before the interface of Android draws its first frame can stay black and get no touch, as seen on Android 17.
  `echo "bar=$(dumpsys window windows | grep -E 'Window #|mDrawState' | grep -A1 ' StatusBar}' | grep -o HAS_DRAWN)"`
].join('; ');

/** Reads the answer to BOOT_STATE. */
export function isBooted(state: string): boolean {
  const lines = state.split(/\r?\n/);
  return (
    lines.includes('boot=1') &&
    !lines.includes('animation=running') &&
    lines.includes('bar=HAS_DRAWN') &&
    lines.some((l) => l.startsWith('package:'))
  );
}

export class Adb {
  private readonly bin: string;

  constructor(readonly serial: string) {
    if (!/^[\w.:-]+$/.test(serial)) throw new Error(`Invalid device: ${serial}`);
    const sdk = process.env.ANDROID_HOME;
    this.bin = sdk ? join(sdk, 'platform-tools', 'adb') : 'adb';
  }

  /** Runs one command and returns its output, whatever the result. */
  async try(args: string[], timeoutMs = 60_000): Promise<Output> {
    const p = Bun.spawn([this.bin, '-s', this.serial, ...args], { stdout: 'pipe', stderr: 'pipe', stdin: 'ignore', timeout: timeoutMs });
    const [out, err, code] = await Promise.all([new Response(p.stdout).text(), new Response(p.stderr).text(), p.exited]);
    return { code, out: (out + err).trim() };
  }

  /** Runs one command and throws when it fails. */
  async run(args: string[], timeoutMs = 60_000): Promise<string> {
    const { code, out } = await this.try(args, timeoutMs);
    if (code !== 0) throw new Error(`adb ${args.join(' ')} ended with ${code}: ${out.slice(0, 500)}`);
    return out;
  }

  shell(command: string, timeoutMs?: number): Promise<string> {
    return this.run(['shell', command], timeoutMs);
  }

  /** Starts a command that goes on until it is killed, with its output in a file. */
  follow(args: string[], file: string) {
    return Bun.spawn([this.bin, '-s', this.serial, ...args], { stdout: Bun.file(file), stderr: 'ignore', stdin: 'ignore' });
  }

  async waitForBoot(timeoutMs = 300_000): Promise<void> {
    const end = Date.now() + timeoutMs;
    while (Date.now() < end) {
      const state = await this.try(['shell', BOOT_STATE], 15_000);
      if (isBooted(state.out)) return;
      await Bun.sleep(2_000);
    }
    throw new Error(`The device was not ready after ${timeoutMs / 1000} s.`);
  }

  async reboot(): Promise<void> {
    const before = await this.shell('cat /proc/sys/kernel/random/boot_id');
    // A clean restart, as from the power menu. "adb reboot" does not let Android save what is pending.
    await this.try(['shell', 'svc power reboot'], 30_000);
    const end = Date.now() + 120_000;
    while (Date.now() < end) {
      const now = await this.try(['shell', 'cat /proc/sys/kernel/random/boot_id'], 10_000);
      if (now.code === 0 && /^[0-9a-f-]{36}$/.test(now.out) && now.out !== before) return this.waitForBoot();
      await Bun.sleep(2_000);
    }
    throw new Error('The device did not restart.');
  }
}
