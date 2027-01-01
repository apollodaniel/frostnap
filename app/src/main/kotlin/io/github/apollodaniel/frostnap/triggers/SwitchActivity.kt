package io.github.apollodaniel.frostnap.triggers

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.MainActivity
import io.github.apollodaniel.frostnap.R
import io.github.apollodaniel.frostnap.access.titleOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What a shortcut of the home screen opens. It shows nothing, switches the profile and goes away. */
class SwitchActivity : Activity() {
    private val app get() = application as FrostnapApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Made again, as after a rotation. The first one is already switching.
        if (savedInstanceState != null) return finish()
        // It stays until the end, because only an app on the screen can open another activity. The touches go to what is behind.
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        app.scope.launch {
            when (val switched = app.profileSwitch.switch(intent.getStringExtra(PROFILE))) {
                is Switched.Done -> switched.notice?.let { app.say(it) }

                is Switched.NoAccess -> {
                    app.say(
                        getString(
                            R.string.switch_no_access,
                            switched.profile.name,
                            getString(titleOf(app.settings.settings.first().access, switched.access))
                        )
                    )
                    startActivity(MainActivity.intent(this@SwitchActivity))
                }

                Switched.NoProfile -> app.say(getString(R.string.shortcut_gone))
            }
            finish()
        }
    }

    companion object {
        private const val PROFILE = "profile"

        fun intent(context: Context, id: String): Intent =
            Intent(context, SwitchActivity::class.java).setAction(Intent.ACTION_RUN).putExtra(PROFILE, id)
    }
}
