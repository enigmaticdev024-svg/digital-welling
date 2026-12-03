package com.disconnected.launcher.enforcement

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.disconnected.launcher.domain.StartResult
import com.disconnected.launcher.graph
import com.disconnected.launcher.ui.theme.DisconnectedTheme
import com.disconnected.launcher.ui.theme.Muted
import com.disconnected.launcher.ui.theme.PrimaryButton
import com.disconnected.launcher.ui.theme.QuietButton

/** Shown over a restricted app outside an unlock session. Back always goes Home, never back into the app. */
class BlockActivity : ComponentActivity() {

    private var blockedPackage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        blockedPackage = intent.getStringExtra(EXTRA_PACKAGE)
        onBackPressedDispatcher.addCallback(this) { goHome() }
        setContent {
            DisconnectedTheme { BlockScreen() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        blockedPackage = intent.getStringExtra(EXTRA_PACKAGE)
    }

    @Composable
    private fun BlockScreen() {
        val state by graph.unlocks.state.collectAsState()
        val app = blockedPackage?.let { graph.apps.find(it) }
        val minutes = state.config.sessionMinutes

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 32.dp, vertical = 48.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("${app?.label ?: "This app"} is locked", fontSize = 30.sp)
            Spacer(Modifier.height(12.dp))
            Text(
                if (state.remaining > 0) {
                    "${state.remaining} of ${state.config.unlocksPerDay} unlocks left today."
                } else {
                    "No unlocks left today. They reset at midnight."
                },
                color = Muted,
                fontSize = 17.sp,
            )
            app?.let {
                Spacer(Modifier.height(4.dp))
                Text("Reason: ${it.classification.source.label}", color = Muted, fontSize = 14.sp)
            }
            Spacer(Modifier.height(40.dp))
            if (state.remaining > 0 && app != null) {
                PrimaryButton(
                    text = "Unlock for $minutes minutes",
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val result = graph.unlocks.startSession()
                    if (result != StartResult.NO_UNLOCKS_LEFT) {
                        graph.apps.launch(app)
                        finish()
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            QuietButton(text = "Go home", modifier = Modifier.fillMaxWidth()) { goHome() }
        }
    }

    private fun goHome() {
        Blocker.goHome(this)
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "package"
    }
}
