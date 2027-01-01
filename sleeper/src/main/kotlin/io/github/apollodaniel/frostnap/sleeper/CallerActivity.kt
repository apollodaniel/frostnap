package io.github.apollodaniel.frostnap.sleeper

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Sends one request to Frostnap through the door it is told, and writes the answer to the log. */
class CallerActivity : Activity() {
    private val address by lazy { Uri.parse(intent.getStringExtra("address")) }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = say("broadcast", intent.extras)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val results = IntentFilter("io.github.apollodaniel.frostnap.action.RESULT")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, results, RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(receiver, results)
        }
        if (savedInstanceState != null) return
        when (intent.getStringExtra("door")) {
            "call" -> thread { say("call", call()) }

            "query" -> thread { say("query", query()) }

            "activity" ->
                @Suppress("DEPRECATION")
                startActivityForResult(knock(), 1)

            "flood" -> thread { flood() }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        super.onDestroy()
    }

    @Deprecated("The only one without a library")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) = say("activity", data?.extras)

    private fun call(): Bundle? {
        val (action, profile) = address.pathSegments
        return contentResolver.call(Uri.parse("content://${address.authority}"), action, profile, null)
    }

    private fun query(): Bundle = Bundle().apply {
        contentResolver.query(address, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.columnNames.forEachIndexed { i, column -> putString(column, cursor.getString(i)) }
        }
    }

    /** It also says that it is another app, as one that lies would do. */
    private fun knock() = Intent().setData(address)
        .setComponent(ComponentName(intent.getStringExtra("target")!!, "io.github.apollodaniel.frostnap.automation.AutomationActivity"))
        .apply {
            this@CallerActivity.intent.getStringExtra("pretend")?.let { putExtra(Intent.EXTRA_REFERRER, Uri.parse("android-app://$it")) }
        }

    /** Many at the same time. Says how many times each answer came. */
    private fun flood() {
        val answers = ConcurrentHashMap<String, AtomicInteger>()
        (1..20).map {
            thread {
                repeat(50) { answers.computeIfAbsent(call()?.getString("result").toString()) { AtomicInteger() }.incrementAndGet() }
            }
        }.forEach(Thread::join)
        say("flood", Bundle().apply { answers.forEach { (answer, times) -> putString(answer, times.toString()) } })
    }

    private fun say(door: String, answer: Bundle?) {
        val fields = answer?.keySet().orEmpty().sorted().joinToString(" ") { "$it=${answer?.getString(it)}" }
        Log.i("Caller", "${intent.getStringExtra("ask")} $door: $fields.")
    }
}
