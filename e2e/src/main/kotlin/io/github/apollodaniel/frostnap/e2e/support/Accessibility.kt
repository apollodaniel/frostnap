package io.github.apollodaniel.frostnap.e2e.support

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.Parameters
import com.google.android.apps.common.testing.accessibility.framework.checks.TextContrastCheck
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchyAndroid
import com.google.android.apps.common.testing.accessibility.framework.utils.contrast.BitmapImage
import java.util.Locale

/** The checks of Google's Accessibility Scanner, run on what is on the screen. */
object Accessibility {
    private val CUT = listOf("only partially visible within a scrollable container", "obscured by other on-screen content")

    /** Problems that make the screen hard to use: small targets, low contrast, elements without a name. */
    fun problems(): List<String> {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        Device.ui.waitForIdle()
        val root: AccessibilityNodeInfo = Device.waitFor("the window of the app") {
            instrumentation.uiAutomation.rootInActiveWindow?.takeIf { it.packageName == Device.target }
        }
        val hierarchy = AccessibilityHierarchyAndroid.newBuilder(root, instrumentation.context).build()
        val parameters = Parameters().apply {
            instrumentation.uiAutomation.takeScreenshot()?.let { putScreenCapture(BitmapImage(it)) }
        }
        return AccessibilityCheckPreset.getAccessibilityHierarchyChecksForPreset(AccessibilityCheckPreset.LATEST)
            .flatMap { it.runCheckOnHierarchy(hierarchy, null, parameters) }
            .filter { it.type == AccessibilityCheckResultType.ERROR || it.type == AccessibilityCheckResultType.WARNING }
            // The colors of a text that is cut by the edge of the list, or is half under the title, are a guess.
            .filterNot { result ->
                result.sourceCheckClass == TextContrastCheck::class.java &&
                    result.getMessage(Locale.ENGLISH).let { message -> CUT.any { it in message } }
            }
            .map {
                "${it.type} ${it.sourceCheckClass.simpleName}: ${it.getMessage(
                    Locale.ENGLISH
                )} [${it.element?.resourceName ?: it.element?.text}]"
            }
            .onEach { Log.w(E2eTest.TAG, "Accessibility: $it") }
    }
}
