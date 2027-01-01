// What each suite does, step by step. The tests are in e2e/src/main/kotlin.
import type { Suite } from '../lib/ci-report';

export type Step =
  /** Runs test classes, or single tests written as Class#test. */
  | { do: 'test'; tests: string[] }
  /** Runs a test that must fail. If it passes, the suite cannot be trusted. */
  | { do: 'mustFail'; test: string }
  | { do: 'reboot' }
  /** Installs and opens the other apps that use Shizuku. */
  | { do: 'installOthers' }
  /** Installs the older APK, before the first tests. */
  | { do: 'installBaseline' }
  /** Installs the APK under test over the older one. */
  | { do: 'update' };

export const PACKAGE = 'io.github.apollodaniel.frostnap.e2e';

/** What Android does by itself, without Frostnap in between. */
const PROBES = ['freeze.FreezeProbeTest', 'freeze.CrowdProbeTest', 'doze.DozeProbeTest', 'doze.InUseProbeTest', 'triggers.BatteryProbeTest', 'updates.UpdateProbeTest'];

const RESTART = 'lifecycle.RestartTest';

export const STEPS: Record<Suite, Step[]> = {
  access: [{ do: 'test', tests: ['updates.UpdateProbeTest', 'doze.DozeProbeTest', 'doze.InUseProbeTest'] }],
  lifecycle: [
    { do: 'test', tests: ['lifecycle.LaunchTest', 'lifecycle.SettingsTest'] },
    { do: 'test', tests: [`${RESTART}#before_choosesAndConnects`] },
    { do: 'test', tests: ['freeze.FrozenRestartTest#before_freezes'] },
    { do: 'reboot' },
    { do: 'test', tests: [`${RESTART}#after_keepsChoicesAndConnectsAgain`] },
    { do: 'test', tests: ['freeze.FrozenRestartTest#after_isStillFrozenAndCanBeUnfrozen'] },
  ],
  ui: [{ do: 'test', tests: ['ui.LookTest'] }],
  coexist: [
    { do: 'installOthers' },
    { do: 'test', tests: ['access.PermissionTest', 'access.ConnectionTest'] },
    { do: 'test', tests: ['lifecycle.LaunchTest'] },
  ],
  stress: [{ do: 'test', tests: ['stress.EnduranceTest'] }],
  touches: [{ do: 'test', tests: ['stress.RandomTouchesTest'] }],
  freeze: [
    { do: 'test', tests: PROBES },
    { do: 'test', tests: ['doze.DozeRestartProbeTest#before_forces'] },
    { do: 'reboot' },
    { do: 'test', tests: ['doze.DozeRestartProbeTest#after_isNotForced'] },
  ],
  upgrade: [
    { do: 'installBaseline' },
    { do: 'test', tests: [`${RESTART}#before_choosesAndConnects`] },
    { do: 'update' },
    { do: 'test', tests: [`${RESTART}#after_keepsChoicesAndConnectsAgain`] },
  ],
};
