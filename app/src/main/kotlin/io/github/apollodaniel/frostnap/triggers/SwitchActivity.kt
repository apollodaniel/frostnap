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
import io.github.apollodaniel.frostnap.core.access.AccessState
import io.github.apollodaniel.frostnap.freeze.Notice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What a shortcut of the home screen opens. It shows nothing, switches the profile or opens the app, and goes away. */
class SwitchActivity : Activity() {
    private val app get() = application as FrostnapApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Made again, as after a rotation. The first one is already switching.
        if (savedInstanceState != null) return finish()
        // It stays until the end, because only an app on the screen can open another activity. The touches go to what is behind.
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        app.scope.launch {
            val name = intent.getStringExtra(APP)
            if (name == null) switch() else open(name, intent.getStringExtra(LABEL) ?: name)
            finish()
        }
    }

    private suspend fun switch() {
        when (val switched = app.profileSwitch.switch(intent.getStringExtra(PROFILE))) {
            is Switched.Done -> switched.notice?.let { app.say(it) }
            is Switched.NoAccess -> sayNoAccess(switched.profile.name, switched.access)
            Switched.NoProfile -> app.say(getString(R.string.shortcut_gone))
        }
    }

    private suspend fun open(name: String, label: String) {
        when (val opening = app.appOpening.open(name)) {
            is Opening.NoAccess -> sayNoAccess(label, opening.state)

            is Opening.Done -> when (opening.notice) {
                is Notice.OfApp -> app.say(getString(R.string.notice_not_unfrozen, label))
                is Notice.NoScreen -> app.say(getString(R.string.app_not_opened, label))
                else -> Unit
            }
        }
    }

    private suspend fun sayNoAccess(name: String, access: AccessState) {
        app.say(getString(R.string.switch_no_access, name, getString(titleOf(app.settings.settings.first().access, access))))
        startActivity(MainActivity.intent(this))
    }

    companion object {
        private const val PROFILE = "profile"
        private const val APP = "app"
        private const val LABEL = "label"

        fun intent(context: Context, id: String): Intent = of(context).putExtra(PROFILE, id)

        /** [label] is for the messages, because the name of a hidden app cannot always be read. */
        fun openIntent(context: Context, app: String, label: String): Intent = of(context).putExtra(APP, app).putExtra(LABEL, label)

        private fun of(context: Context) = Intent(context, SwitchActivity::class.java).setAction(Intent.ACTION_RUN)
    }
}
