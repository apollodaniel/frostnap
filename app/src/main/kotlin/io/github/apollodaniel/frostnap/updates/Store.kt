package io.github.apollodaniel.frostnap.updates

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.util.Log
import androidx.annotation.StringRes
import io.github.apollodaniel.frostnap.R

/** A store that can update apps. The first one that is installed is the one that a tap on the notification opens. */
enum class Store(private val app: String, @param:StringRes val title: Int) {
    PLAY("com.android.vending", R.string.play_store) {
        // No document mentions this page. When a version of the store does not have it, its main page opens.
        override fun updates() = Intent("com.google.android.finsky.VIEW_MY_DOWNLOADS").setPackage("com.android.vending")
    },
    DROIDIFY("com.looker.droidify", R.string.droidify) {
        override fun updates() = Intent("com.looker.droidify.intent.action.UPDATES")
            .setComponent(ComponentName("com.looker.droidify", "com.looker.droidify.MainActivity"))
    };

    protected abstract fun updates(): Intent

    private fun main() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app)

    /** The pages that exist, the best first. */
    private fun pages(context: Context): List<Pair<Intent, ActivityInfo>> = listOf(updates(), main()).mapNotNull { page ->
        val found = context.packageManager.queryIntentActivities(page, PackageManager.MATCH_DISABLED_COMPONENTS).firstOrNull()
        found?.activityInfo?.let { Intent(page).setPackage(null).setClassName(it.packageName, it.name) to it }
    }

    /** One that the person disabled outside of Frostnap would not open. When Frostnap did it, in [own], it is free by then. */
    private fun canOpen(context: Context, own: Set<String>) = pages(context).any { (_, page) -> page.applicationInfo.enabled || app in own }

    /** False when nothing opened. */
    fun open(context: Context): Boolean = pages(context).any { (page) ->
        try {
            context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("FrostnapUpdates", "$name did not open", e)
            false
        } catch (e: SecurityException) {
            Log.w("FrostnapUpdates", "$name did not let its page open", e)
            false
        }
    }

    companion object {
        fun installed(context: Context, own: Set<String>): List<Store> = entries.filter { it.canOpen(context, own) }
    }
}
