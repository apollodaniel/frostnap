package io.github.apollodaniel.frostnap.access

import android.util.Log

/**
 * Makes a [call] to Shizuku, and tells if it got there. Shizuku can end at any moment, also in the middle of the call. Its
 * library then throws a plain [RuntimeException] with the real reason inside.
 */
internal fun reachesShizuku(what: String, call: () -> Unit): Boolean = try {
    call()
    true
} catch (e: RuntimeException) {
    Log.w("FrostnapAccess", "Shizuku did not $what", e)
    false
}
