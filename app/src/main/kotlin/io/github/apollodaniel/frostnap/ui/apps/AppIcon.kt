package io.github.apollodaniel.frostnap.ui.apps

import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val gray = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** The icon of an app, gray while it is frozen. The name is always next to it, so a screen reader skips it. */
@Composable
fun AppIcon(name: String, frozen: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val packages = LocalContext.current.packageManager
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, name, pixels) {
        value = withContext(Dispatchers.IO) {
            try {
                // So that a hidden app has its icon too.
                val app = packages.getApplicationInfo(name, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                packages.getApplicationIcon(app).toBitmap(pixels, pixels).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }
    Box(modifier.size(size)) {
        icon?.let { Image(it, contentDescription = null, colorFilter = if (frozen) gray else null, alpha = if (frozen) 0.6f else 1f) }
    }
}
