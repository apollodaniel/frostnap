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
    { do: 'test', tests: ['triggers.TileTest', 'triggers.ShortcutTest'] },
    { do: 'test', tests: ['freeze.FreezeTest', 'profiles.ProfileTest', 'start.FirstUseTest'] },
    { do: 'test', tests: ['automation.AutomationTest'] },
  ],
  lifecycle: [
    { do: 'test', tests: ['lifecycle.LaunchTest', 'lifecycle.SettingsTest'] },
    { do: 'test', tests: [`${RESTART}#before_choosesAndConnects`] },
    { do: 'test', tests: ['freeze.FrozenRestartTest#before_freezes'] },
    { do: 'test', tests: ['screen.ScreenRestartTest#before_choosesWhatToDo'] },
    { do: 'test', tests: ['triggers.PowerRestartTest#before_freezesWithTheCharger'] },
    { do: 'reboot' },
    // First, because the others open the app.
    { do: 'test', tests: ['triggers.PowerRestartTest#after_theSameChargerDoesNotFreezeAgain'] },
    { do: 'test', tests: ['screen.ScreenRestartTest#after_worksWithoutOpeningTheApp'] },
    { do: 'test', tests: [`${RESTART}#after_keepsChoicesAndConnectsAgain`] },
    { do: 'test', tests: ['freeze.FrozenRestartTest#after_isStillFrozenAndCanBeUnfrozen'] },
    { do: 'test', tests: ['screen.ScreenOffTest', 'screen.ExceptionTest'] },
    { do: 'test', tests: ['updates.UpdateTest', 'triggers.PowerTest'] },
    { do: 'test', tests: ['backup.BackupTest'] },
  ],
  ui: [{ do: 'test', tests: ['ui.LookTest'] }],
  coexist: [
    { do: 'installOthers' },
    { do: 'test', tests: ['access.PermissionTest', 'access.ConnectionTest'] },
    { do: 'test', tests: ['lifecycle.LaunchTest'] },
    { do: 'test', tests: ['backup.OtherAppsTest'] },
  ],
  stress: [{ do: 'test', tests: ['stress.EnduranceTest'] }],
  touches: [{ do: 'test', tests: ['stress.RandomTouchesTest'] }],
  freeze: [
    { do: 'test', tests: ['freeze.FreezeProbeTest', 'freeze.CrowdProbeTest', 'profiles.CrowdTest', 'doze.DozeProbeTest', 'doze.InUseProbeTest', 'doze.ExceptionProbeTest'] },
    ...Array.from({ length: 5 }, () => FREEZE_ROUND).flat(),
    { do: 'test', tests: ['freeze.FrozenRestartTest#after_isStillFrozenAndCanBeUnfrozen'] },
  ],
  screen: [
    { do: 'test', tests: ['updates.InstallationTest', 'updates.UpdateRestartTest#before_opensTheWindow'] },
    { do: 'reboot' },
    { do: 'test', tests: ['updates.UpdateRestartTest#after_theAppsFreezeAgain', 'screen.ScreenServiceTest'] },
  ],
  upgrade: [
    { do: 'installBaseline' },
    { do: 'test', tests: [`${RESTART}#before_choosesAndConnects`] },
    { do: 'update' },
    { do: 'test', tests: [`${RESTART}#after_keepsChoicesAndConnectsAgain`] },
  ],
};
