package io.github.apollodaniel.frostnap.sleeper

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.TextView

class SleeperActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply { text = packageName })
        startService(Intent(this, HeartbeatService::class.java))
    }
}
