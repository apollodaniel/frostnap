package io.github.apollodaniel.frostnap.e2e.backup

import androidx.test.uiautomator.By
import io.github.apollodaniel.frostnap.e2e.support.Device
import io.github.apollodaniel.frostnap.e2e.support.E2eTest
import io.github.apollodaniel.frostnap.e2e.support.Files
import io.github.apollodaniel.frostnap.e2e.support.Frostnap
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Only where Hail and EnforceDoze are installed next to Frostnap. */
class OtherAppsTest : E2eTest() {
    @Test
    fun afterAnImport_thePageOfEachOneOpens() {
        val others = mapOf("com.aistra.hail" to "Hail", "com.akylas.enforcedoze" to "EnforceDoze")
        assumeTrue(others.keys.all { "package:" in Device.run("pm path $it") })
        Frostnap.clearData()
        Frostnap.openConnected()
        Files.copy("""["com.example.gone"]""")
        Frostnap.tap("openSettings")
        Frostnap.tap("openBackup")
        Frostnap.tap("pasteBackup")
        Frostnap.tap("applyImport")
        for ((name, label) in others) {
            Frostnap.tap("turnOff_$name")
            Device.waitUntil("the page of $label") {
                Device.ui.hasObject(By.pkg("com.android.settings").depth(0)) && Device.ui.hasObject(By.text(label))
            }
            Device.ui.pressBack()
            assertTrue(Frostnap.find("importDone").isEnabled)
        }
    }
}
