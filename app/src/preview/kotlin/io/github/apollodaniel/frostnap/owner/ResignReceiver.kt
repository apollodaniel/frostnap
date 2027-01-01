package io.github.apollodaniel.frostnap.owner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Frees what Frostnap froze as the owner, and stops being it, without a screen. The answer is for the one that asked. */
class ResignReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        resultData = if (Ownership(context).leave()) "free" else "stuck"
    }
}
