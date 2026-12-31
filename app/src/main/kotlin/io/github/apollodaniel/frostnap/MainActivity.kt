package io.github.apollodaniel.frostnap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.apollodaniel.frostnap.ui.FrostnapUi

class MainActivity : ComponentActivity() {
    private val app get() = application as FrostnapApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FrostnapUi(app.access, app.settings) }
    }

    override fun onResume() {
        super.onResume()
        // Shizuku may have been installed, started or opened while this app was in the background.
        app.access.refresh()
    }
}
