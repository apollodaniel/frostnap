// ADB for one device, always with a time limit.
import { join } from 'node:path';

export interface Output {
  code: number;
  out: string;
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
      const state = await this.try(['shell', 'getprop sys.boot_completed; getprop init.svc.bootanim; pm path android'], 15_000);
      const [booted, animation, android] = state.out.split(/\r?\n/);
      if (booted === '1' && animation === 'stopped' && android?.startsWith('package:')) return;
      await Bun.sleep(2_000);
    }
    throw new Error(`The device was not ready after ${timeoutMs / 1000} s.`);
  }

  async reboot(): Promise<void> {
    const before = await this.shell('cat /proc/sys/kernel/random/boot_id');
    await this.try(['reboot'], 30_000);
    const end = Date.now() + 120_000;
    while (Date.now() < end) {
      const now = await this.try(['shell', 'cat /proc/sys/kernel/random/boot_id'], 10_000);
      if (now.code === 0 && /^[0-9a-f-]{36}$/.test(now.out) && now.out !== before) return this.waitForBoot();
      await Bun.sleep(2_000);
    }
    throw new Error('The device did not restart.');
  }
}
