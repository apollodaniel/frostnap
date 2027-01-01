package io.github.apollodaniel.frostnap.e2e.root

import io.github.apollodaniel.frostnap.e2e.automation.AutomationTest
import io.github.apollodaniel.frostnap.e2e.doze.DozeAppsTest
import io.github.apollodaniel.frostnap.e2e.doze.SilenceRestartTest
import io.github.apollodaniel.frostnap.e2e.freeze.FreezeTest
import io.github.apollodaniel.frostnap.e2e.freeze.FrozenRestartTest
import io.github.apollodaniel.frostnap.e2e.freeze.OpenedTest
import io.github.apollodaniel.frostnap.e2e.profiles.ProfileTest
import io.github.apollodaniel.frostnap.e2e.screen.ExceptionTest
import io.github.apollodaniel.frostnap.e2e.screen.ScreenOffTest
import io.github.apollodaniel.frostnap.e2e.screen.ScreenRestartTest
import io.github.apollodaniel.frostnap.e2e.screen.SwitchRestartTest
import io.github.apollodaniel.frostnap.e2e.screen.SwitchTest
import io.github.apollodaniel.frostnap.e2e.triggers.PowerRestartTest
import io.github.apollodaniel.frostnap.e2e.triggers.PowerTest
import io.github.apollodaniel.frostnap.e2e.triggers.ShortcutTest
import io.github.apollodaniel.frostnap.e2e.triggers.TileTest
import io.github.apollodaniel.frostnap.e2e.updates.UpdateRestartTest
import io.github.apollodaniel.frostnap.e2e.updates.UpdateTest

// The same tests as with Shizuku, one by one, with the service that root starts.

class RootFreezeTest : FreezeTest() {
    override val asRoot get() = true
}

class RootOpenedTest : OpenedTest() {
    override val asRoot get() = true
}

class RootProfileTest : ProfileTest() {
    override val asRoot get() = true
}

class RootScreenOffTest : ScreenOffTest() {
    override val asRoot get() = true
}

class RootScreenRestartTest : ScreenRestartTest() {
    override val asRoot get() = true
}

class RootFrozenRestartTest : FrozenRestartTest() {
    override val asRoot get() = true
}

class RootExceptionTest : ExceptionTest() {
    override val asRoot get() = true
}

class RootSwitchTest : SwitchTest() {
    override val asRoot get() = true
}

class RootSwitchRestartTest : SwitchRestartTest() {
    override val asRoot get() = true
}

class RootDozeAppsTest : DozeAppsTest() {
    override val asRoot get() = true
}

class RootSilenceRestartTest : SilenceRestartTest() {
    override val asRoot get() = true
}

class RootPowerTest : PowerTest() {
    override val asRoot get() = true
}

class RootPowerRestartTest : PowerRestartTest() {
    override val asRoot get() = true
}

class RootUpdateTest : UpdateTest() {
    override val asRoot get() = true
}

class RootUpdateRestartTest : UpdateRestartTest() {
    override val asRoot get() = true
}

class RootTileTest : TileTest() {
    override val asRoot get() = true
}

class RootShortcutTest : ShortcutTest() {
    override val asRoot get() = true
}

class RootAutomationTest : AutomationTest() {
    override val asRoot get() = true
}
