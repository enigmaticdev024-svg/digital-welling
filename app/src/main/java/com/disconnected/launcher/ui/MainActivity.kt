package com.disconnected.launcher.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.disconnected.launcher.enforcement.UsageWatcherService
import com.disconnected.launcher.graph
import com.disconnected.launcher.ui.launcher.LauncherRoot
import com.disconnected.launcher.ui.onboarding.OnboardingFlow
import com.disconnected.launcher.ui.theme.DisconnectedTheme
import kotlinx.coroutines.flow.MutableStateFlow

/** The Home activity. Shows onboarding once, then the two-screen launcher. */
class MainActivity : ComponentActivity() {

    /** Incremented whenever Home is pressed while we are already in front. */
    private val homePresses = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DisconnectedTheme {
                val onboarded by graph.settings.onboardingDone.collectAsState()
                if (onboarded) {
                    LauncherRoot(homePresses)
                } else {
                    OnboardingFlow(onFinished = { graph.settings.setOnboardingDone() })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses.value++
    }

    override fun onResume() {
        super.onResume()
        graph.unlocks.refresh()
        // Being the Home screen means we are resumed after every boot and every Home press,
        // which is a reliable moment to (re)start the fallback guard if it is the active strategy.
        UsageWatcherService.startIfNeeded(this)
    }
}
