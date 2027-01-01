package io.github.apollodaniel.frostnap.e2e.owner

import io.github.apollodaniel.frostnap.e2e.freeze.FreezeTest
import io.github.apollodaniel.frostnap.e2e.profiles.ProfileTest
import io.github.apollodaniel.frostnap.e2e.support.Owner

// The same tests as with Shizuku, with the access of a device owner.

class OwnerFreezeTest : FreezeTest() {
    override val asOwner get() = Owner.Kind.FROSTNAP
}

class OwnerProfileTest : ProfileTest() {
    override val asOwner get() = Owner.Kind.FROSTNAP
}

class SharedOwnerFreezeTest : FreezeTest() {
    override val asOwner get() = Owner.Kind.ANOTHER
}

class SharedOwnerProfileTest : ProfileTest() {
    override val asOwner get() = Owner.Kind.ANOTHER
}
