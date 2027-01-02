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
    { do: 'test', tests: ['freeze.FreezeTest', 'freeze.OpenedTest', 'profiles.ProfileTest', 'start.FirstUseTest'] },
    { do: 'test', tests: ['automation.AutomationTest'] },
    // They skip themselves where the image has no su.
    { do: 'test', tests: ['root.RootTest', 'root.RootFreezeTest', 'root.RootProfileTest'] },
    // Last, because nothing else works while the device has an owner.
    { do: 'test', tests: ['owner.OwnerFreezeTest', 'owner.OwnerProfileTest', 'owner.SharedOwnerFreezeTest', 'owner.SharedOwnerProfileTest'] },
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
    // With a restart of its own. It takes the charger away, and the test of the charger would see it come back.
    { do: 'test', tests: ['doze.SilenceRestartTest#before_hides'] },
    { do: 'reboot' },
    { do: 'test', tests: ['doze.SilenceRestartTest#after_comesBack'] },
    { do: 'test', tests: ['screen.ScreenOffTest', 'screen.LostAccessTest', 'screen.ExceptionTest'] },
    { do: 'test', tests: ['updates.UpdateTest', 'triggers.PowerTest', 'doze.DozeAppsTest'] },
    { do: 'test', tests: ['backup.BackupTest'] },
    { do: 'test', tests: ['screen.SwitchTest'] },
    // Last, because nothing else works while the device has an owner.
    { do: 'test', tests: ['owner.OwnerTest', 'owner.OwnerRestartTest#before_freezes'] },
    { do: 'reboot' },
    { do: 'test', tests: ['owner.OwnerRestartTest#after_worksWithNothingToStart'] },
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
    { do: 'test', tests: ['freeze.FreezeProbeTest', 'freeze.OwnerProbeTest', 'freeze.CrowdProbeTest', 'profiles.CrowdTest', 'doze.DozeProbeTest', 'doze.DozeAppsProbeTest', 'doze.InUseProbeTest', 'doze.ExceptionProbeTest'] },
    ...Array.from({ length: 5 }, () => FREEZE_ROUND).flat(),
    { do: 'test', tests: ['freeze.FrozenRestartTest#after_isStillFrozenAndCanBeUnfrozen'] },
  ],
  screen: [
    { do: 'test', tests: ['updates.InstallationTest', 'updates.UpdateRestartTest#before_opensTheWindow'] },
    { do: 'reboot' },
    { do: 'test', tests: ['updates.UpdateRestartTest#after_theAppsFreezeAgain', 'screen.ScreenServiceTest'] },
  ],
  // What the suite "access" does not repeat with root in a pull request.
  root: [
    { do: 'test', tests: ['root.RootScreenOffTest', 'root.RootExceptionTest'] },
    { do: 'test', tests: ['root.RootSwitchTest', 'root.RootDozeAppsTest', 'root.RootOpenedTest'] },
    { do: 'test', tests: ['root.RootPowerTest', 'root.RootUpdateTest'] },
    { do: 'test', tests: ['root.RootTileTest', 'root.RootShortcutTest', 'root.RootAutomationTest'] },
  ],
  'root-restart': [
    { do: 'test', tests: ['root.RootScreenRestartTest#before_choosesWhatToDo', 'root.RootFrozenRestartTest#before_freezes'] },
    { do: 'reboot' },
    { do: 'test', tests: ['root.RootScreenRestartTest#after_worksWithoutOpeningTheApp', 'root.RootFrozenRestartTest#after_isStillFrozenAndCanBeUnfrozen'] },
    { do: 'test', tests: ['root.RootSilenceRestartTest#before_hides'] },
    { do: 'reboot' },
    { do: 'test', tests: ['root.RootSilenceRestartTest#after_comesBack'] },
    { do: 'test', tests: ['root.RootSwitchRestartTest#before_turnsEverythingOff'] },
    { do: 'reboot' },
    { do: 'test', tests: ['root.RootSwitchRestartTest#after_everythingReturnsWithoutOpeningTheApp'] },
    { do: 'test', tests: ['root.RootPowerRestartTest#before_freezesWithTheCharger'] },
    { do: 'reboot' },
    { do: 'test', tests: ['root.RootPowerRestartTest#after_theSameChargerDoesNotFreezeAgain'] },
    { do: 'test', tests: ['root.RootUpdateRestartTest#before_opensTheWindow'] },
    { do: 'reboot' },
    { do: 'test', tests: ['root.RootUpdateRestartTest#after_theAppsFreezeAgain'] },
  ],
  switches: [
    { do: 'test', tests: ['doze.SwitchProbeTest', 'stress.SwitchCyclesTest'] },
    { do: 'test', tests: ['screen.SwitchRestartTest#before_turnsEverythingOff'] },
    { do: 'reboot' },
    { do: 'test', tests: ['screen.SwitchRestartTest#after_everythingReturnsWithoutOpeningTheApp'] },
    { do: 'test', tests: ['freeze.OpenedRestartTest#before_opens'] },
    { do: 'reboot' },
    { do: 'test', tests: ['freeze.OpenedRestartTest#after_freezesByItself'] },
  ],
  upgrade: [
    { do: 'installBaseline' },
    { do: 'test', tests: [`${RESTART}#before_choosesAndConnects`] },
    { do: 'update' },
    { do: 'test', tests: [`${RESTART}#after_keepsChoicesAndConnectsAgain`] },
  ],
};
