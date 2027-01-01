package io.github.apollodaniel.frostnap.sleeper

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.TextView

class SleeperActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply { text = packageName })
        // Only the app itself can give up being an administrator.
        if (intent.getBooleanExtra("resign", false)) {
            getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(ComponentName(this, AdminReceiver::class.java))
        }
        startService(Intent(this, HeartbeatService::class.java).putExtra("play", intent.getBooleanExtra("play", false)))
    }
}
