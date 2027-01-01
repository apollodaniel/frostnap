package io.github.apollodaniel.frostnap.automation

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.core.automation.AutomationAnswer
import io.github.apollodaniel.frostnap.core.automation.AutomationRequest
import io.github.apollodaniel.frostnap.core.automation.AutomationResult
import kotlinx.coroutines.launch

/** For the apps that can only send an intent. It shows nothing, answers and goes away. */
class AutomationActivity : Activity() {
    private val app get() = application as FrostnapApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Made again, as after a rotation. The first one is already answering.
        if (savedInstanceState != null) return finish()
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        val address = intent.data
        val name = launcher()
        app.scope.launch {
            val request = address?.takeIf { it.isHierarchical }?.let { AutomationRequest.of(it.pathSegments) }
            val answer = app.automation.answer(request) { name?.let(app.callers::of) }
            if (answer.result != AutomationResult.REFUSED && name != null) tell(name, request, answer)
            finish()
        }
    }

    /**
     * The package that started this activity. Android checks that it belongs to who called, and hands it over as the referrer.
     * The intent can carry another referrer, written by the caller, so the intent is taken away first. Its extras are never read.
     */
    private fun launcher(): String? {
        intent = Intent()
        return referrer?.takeIf { it.scheme == "android-app" }?.host
    }

    /** As the result of the activity, and as a broadcast that only the caller gets, because few of these apps wait for the first. */
    private fun tell(name: String, request: AutomationRequest?, answer: AutomationAnswer) {
        val result = Intent(ACTION_RESULT).setPackage(name)
        request?.let { result.putExtra("action", it.action.word).putExtra("profile", it.profile) }
        answer.toFields().forEach { (field, value) -> result.putExtra(field, value) }
        setResult(RESULT_OK, result)
        app.sendBroadcast(result)
    }

    private companion object {
        const val ACTION_RESULT = "io.github.apollodaniel.frostnap.action.RESULT"
    }
}
