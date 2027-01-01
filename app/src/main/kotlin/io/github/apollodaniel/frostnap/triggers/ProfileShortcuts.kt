package io.github.apollodaniel.frostnap.triggers

import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.PersistableBundle
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.core.profiles.Profile
import io.github.apollodaniel.frostnap.ui.profiles.tone

/** The shortcuts of the profiles on the home screen. The identifier of each one is that of its profile. */
class ProfileShortcuts(private val context: Context) {
    private val manager = context.getSystemService(ShortcutManager::class.java)

    /** Some home screens have no shortcuts. */
    val areSupported: Boolean get() = manager.isRequestPinShortcutSupported

    /** The home screen asks the person to confirm. */
    fun pin(profile: Profile) {
        manager.requestPinShortcut(shortcutOf(profile), null)
    }

    /** Android does not let an app remove a shortcut, so the one of a profile that is gone stays in gray and says why. */
    fun update(profiles: List<Profile>) {
        val pinned = manager.getShortcuts(ShortcutManager.FLAG_MATCH_PINNED)
        val byId = profiles.associateBy { it.id }
        val gone = pinned.filter { it.isEnabled && it.id !in byId }.map { it.id }
        if (gone.isNotEmpty()) manager.disableShortcuts(gone, context.getString(R.string.shortcut_gone))
        val changed = pinned.mapNotNull { shortcut ->
            byId[shortcut.id]?.takeIf { it.name != shortcut.shortLabel || it.color.name != shortcut.extras?.getString(COLOR) }
        }
        if (changed.isEmpty()) return
        // Android limits how often an app that is not on the screen can do it. Then it is tried again with the next change or start.
        if (!manager.updateShortcuts(changed.map(::shortcutOf))) Log.w("FrostnapShortcuts", "Android did not take the new names now")
    }

    private fun shortcutOf(profile: Profile) = ShortcutInfo.Builder(context, profile.id)
        .setShortLabel(profile.name)
        .setIcon(iconOf(profile))
        .setIntent(SwitchActivity.intent(context, profile.id))
        // The icon cannot be read back, and this tells when it has to change.
        .setExtras(PersistableBundle().apply { putString(COLOR, profile.color.name) })
        .build()

    /** A snowflake on the color of the profile. The home screen cuts the edges in the shape it uses. */
    private fun iconOf(profile: Profile): Icon {
        val size = (ICON_DP * context.resources.displayMetrics.density).toInt()
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        canvas.drawColor(profile.color.tone.toArgb())
        context.getDrawable(R.drawable.ic_ac_unit)?.run {
            val edge = size / 3
            setBounds(edge, edge, size - edge, size - edge)
            draw(canvas)
        }
        return Icon.createWithAdaptiveBitmap(bitmap)
    }

    private companion object {
        const val COLOR = "color"

        /** The size of an adaptive icon. */
        const val ICON_DP = 108
    }
}
