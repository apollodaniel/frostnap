package io.github.apollodaniel.frostnap.e2e.root

import io.github.apollodaniel.frostnap.e2e.freeze.FreezeTest
import io.github.apollodaniel.frostnap.e2e.freeze.FrozenRestartTest
import io.github.apollodaniel.frostnap.e2e.profiles.ProfileTest
import io.github.apollodaniel.frostnap.e2e.screen.ScreenOffTest
import io.github.apollodaniel.frostnap.e2e.screen.ScreenRestartTest

// The same tests as with Shizuku, one by one, with the service that root starts.

class RootFreezeTest : FreezeTest() {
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
