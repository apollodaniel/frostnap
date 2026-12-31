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

/** Freezes many times, restarts the device, and goes on from there. */
const FREEZE_ROUND: Step[] = [{ do: 'test', tests: ['stress.FreezeCyclesTest'] }, { do: 'reboot' }];

const RESTART = 'lifecycle.RestartTest';

export const STEPS: Record<Suite, Step[]> = {
  access: [
    { do: 'mustFail', test: 'access.ConnectionTest#readyWithAdbAccess' },
    { do: 'test', tests: ['access.WithoutShizukuTest'] },
    { do: 'test', tests: ['access.PermissionTest', 'access.ConnectionTest'] },
  ],
  lifecycle: [
    { do: 'test', tests: ['lifecycle.LaunchTest', 'lifecycle.SettingsTest'] },
    { do: 'test', tests: [`${RESTART}#before_choosesAndConnects`] },
    { do: 'test', tests: ['freeze.FrozenRestartTest#before_freezes'] },
    { do: 'reboot' },
    { do: 'test', tests: [`${RESTART}#after_keepsChoicesAndConnectsAgain`] },
    { do: 'test', tests: ['freeze.FrozenRestartTest#after_isStillFrozenAndCanBeUnfrozen'] },
    // It gives the permission and clears the data, and the restart needs a phone where nobody did that.
    { do: 'test', tests: ['freeze.FreezeTest'] },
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
    { do: 'test', tests: ['freeze.FreezeProbeTest'] },
    ...Array.from({ length: 5 }, () => FREEZE_ROUND).flat(),
    { do: 'test', tests: ['freeze.FrozenRestartTest#after_isStillFrozenAndCanBeUnfrozen'] },
  ],
  upgrade: [
    { do: 'installBaseline' },
    { do: 'test', tests: [`${RESTART}#before_choosesAndConnects`] },
    { do: 'update' },
    { do: 'test', tests: [`${RESTART}#after_keepsChoicesAndConnectsAgain`] },
  ],
};
