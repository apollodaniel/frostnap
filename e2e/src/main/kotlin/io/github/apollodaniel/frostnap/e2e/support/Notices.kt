package io.github.apollodaniel.frostnap.e2e.support

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CopyOnWriteArrayList

/** Keeps the notices of the system that arrive, as a service that is running would get them. */
class Notices(vararg actions: String, packages: Boolean = false, private val describe: (Intent) -> String = { "" }) : AutoCloseable {
    private val context = InstrumentationRegistry.getInstrumentation().context
    private val all = CopyOnWriteArrayList<String>()
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val old = if (isInitialStickyBroadcast) " (old)" else ""
            all += "${intent.action!!.substringAfterLast('.')}$old ${describe(intent)}".trim()
        }
    }

    init {
        // All of them come from the system.
        val filter = IntentFilter().apply {
            actions.forEach(::addAction)
            if (packages) addDataScheme("package")
        }
        context.registerReceiver(receiver, filter)
    }

    /** What arrived since the last time. */
    fun take(): List<String> = all.toList().also { all.removeAll(it.toSet()) }

    override fun close() = context.unregisterReceiver(receiver)
}
