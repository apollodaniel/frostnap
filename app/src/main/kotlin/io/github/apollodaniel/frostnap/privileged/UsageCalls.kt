package io.github.apollodaniel.frostnap.privileged

import android.annotation.SuppressLint
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.os.IBinder

/** What Android remembers about the use of the apps. The ADB user may read it, so the person has no permission to give. */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi")
class UsageCalls {
    /** When Android began to remember, and then the last use of each app, or 0 for one that was not seen. */
    fun lastUses(packageNames: Array<String>, now: Long): LongArray {
        val stats = read(now)
        val last = stats.groupingBy { it.packageName }.fold(0L) { latest, one -> maxOf(latest, lastUseIn(one)) }
        // With nothing remembered, memory begins now.
        val since = stats.minOfOrNull { it.firstTimeStamp } ?: now
        return longArrayOf(since) + packageNames.map { last[it] ?: 0L }
    }

    /** An app that works without being opened, like one that plays music, is in use as well. */
    private fun lastUseIn(stats: UsageStats): Long = maxOf(stats.lastTimeUsed, stats.lastTimeVisible, stats.lastTimeForegroundServiceUsed)

    /** Called directly, because [UsageStatsManager] sends the name of the first context of the process, as in [SystemCalls]. */
    private fun read(now: Long): List<UsageStats> {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "usagestats")
        val service = Class.forName(
            "android.app.usage.IUsageStatsManager\$Stub"
        ).getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        val int = Int::class.javaPrimitiveType
        val long = Long::class.javaPrimitiveType
        // By year is what Android keeps for longest. The last number is the user.
        val slice = service.javaClass.getMethod("queryUsageStats", int, long, long, String::class.java, int)
            .invoke(service, UsageStatsManager.INTERVAL_YEARLY, 0L, now, "com.android.shell", 0) ?: return emptyList()
        return (slice.javaClass.getMethod("getList").invoke(slice) as List<*>).filterIsInstance<UsageStats>()
    }
}
