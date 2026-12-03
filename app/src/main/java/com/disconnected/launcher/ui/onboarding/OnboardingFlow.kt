package com.disconnected.launcher.ui.onboarding

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.disconnected.launcher.domain.AppCategory
import com.disconnected.launcher.domain.ClassificationSource
import com.disconnected.launcher.enforcement.Protection
import com.disconnected.launcher.graph
import com.disconnected.launcher.ui.settings.BudgetEditor
import com.disconnected.launcher.ui.settings.ProtectionRow
import com.disconnected.launcher.ui.settings.rememberProtectionItems
import com.disconnected.launcher.ui.theme.Faint
import com.disconnected.launcher.ui.theme.Muted
import com.disconnected.launcher.ui.theme.PrimaryButton
import com.disconnected.launcher.ui.theme.QuietButton

private enum class Step { WELCOME, HOW, BUDGET, HOME, GUARD, APPS, DONE }

@Composable
fun OnboardingFlow(onFinished: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    val next = { step = Step.entries[(step.ordinal + 1).coerceAtMost(Step.entries.lastIndex)] }
    BackHandler(enabled = step != Step.WELCOME) { step = Step.entries[step.ordinal - 1] }

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        Progress(step)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 48.dp),
        ) {
            when (step) {
                Step.WELCOME -> Welcome()
                Step.HOW -> HowItWorks()
                Step.BUDGET -> Budget()
                Step.HOME -> HomeStep()
                Step.GUARD -> GuardStep()
                Step.APPS -> AppsStep()
                Step.DONE -> Done()
            }
        }
        Footer(step, next, onFinished)
    }
}

@Composable
private fun Progress(step: Step) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Step.entries.forEach {
            Box(
                Modifier
                    .size(if (it == step) 8.dp else 6.dp)
                    .clip(CircleShape)
                    .background(if (it.ordinal <= step.ordinal) Color.White else Faint),
            )
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, fontSize = 32.sp, fontWeight = FontWeight.Light, lineHeight = 38.sp)

@Composable
private fun Body(text: String) = Text(text, fontSize = 17.sp, color = Muted, lineHeight = 25.sp, modifier = Modifier.padding(top = 16.dp))

@Composable
private fun Welcome() {
    Title("Your phone,\nback to being a tool.")
    Body("Disconnected replaces your home screen. Calls, messages, maps, camera and the other apps you need stay one tap away. Everything built to keep you scrolling waits behind a small number of daily unlocks.")
}

@Composable
private fun HowItWorks() {
    Title("How it works")
    Body("• Essential apps are always available.\n\n• Entertainment apps (social media, video, games) open only during an unlock session.\n\n• You get a fixed number of unlocks per day. Each one opens all entertainment apps for a fixed time. Then they close.\n\n• Unlocks reset at midnight. Unused ones don't carry over.")
}

@Composable
private fun Budget() {
    val graph = LocalContext.current.graph
    val state by graph.unlocks.state.collectAsState()
    Title("Choose your budget")
    Body("Be realistic. You can always make it stricter later; making it looser only takes effect the next day.")
    Spacer(Modifier.height(32.dp))
    BudgetEditor(state.config) { graph.unlocks.updateConfig(it, immediate = true) }
}

@Composable
private fun HomeStep() {
    val context = LocalContext.current
    val items = rememberProtectionItems()
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (!Protection.isDefaultLauncher(context)) Protection.open(context, Protection.homeSettings())
    }
    Title("Make it your home screen")
    Body("Disconnected only works as your default launcher. You can switch back anytime in Android Settings.")
    Spacer(Modifier.height(32.dp))
    ProtectionRow(items.first())
    Spacer(Modifier.height(16.dp))
    if (!items.first().ok) {
        PrimaryButton("Set as home screen", Modifier.fillMaxWidth()) {
            val request = Protection.homeRoleRequest(context)
            if (request != null) roleLauncher.launch(request) else Protection.open(context, Protection.homeSettings())
        }
    }
}

/**
 * Google Play requires a prominent, in-app disclosure with affirmative consent *before* sending the
 * user to enable an AccessibilityService that is not an accessibility tool. This is that screen.
 */
@Composable
private fun GuardStep() {
    val context = LocalContext.current
    val items = rememberProtectionItems()
    val guard = items[1]
    Title("Turn on the app guard")
    Body("Without it, entertainment apps could still be opened from notifications, recent apps or links.")
    Spacer(Modifier.height(24.dp))
    Text("What Disconnected does with the Accessibility service", fontSize = 15.sp, fontWeight = FontWeight.Medium)
    Text(
        "• It detects which app is opened, by package name only.\n" +
            "• If that app is restricted and you have no active unlock, it shows the lock screen.\n" +
            "• It does NOT read screen content, what you type, passwords or messages.\n" +
            "• Nothing is collected, stored remotely or shared. Disconnected has no internet access.",
        fontSize = 14.sp,
        color = Muted,
        lineHeight = 21.sp,
        modifier = Modifier.padding(top = 8.dp),
    )
    Spacer(Modifier.height(24.dp))
    ProtectionRow(guard)
    Spacer(Modifier.height(12.dp))
    if (!guard.ok) {
        PrimaryButton("Agree and turn on", Modifier.fillMaxWidth()) {
            Protection.open(context, Protection.accessibilitySettings())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Text(
                "Switch greyed out? On Android 13+ apps installed outside Google Play need: " +
                    "App info → ⋮ → Allow restricted settings.",
                fontSize = 13.sp,
                color = Muted,
                modifier = Modifier.padding(top = 12.dp),
            )
            QuietButton("Open app info", Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Protection.open(context, Protection.appDetails(context))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Prefer not to? Use the weaker fallback instead:", fontSize = 13.sp, color = Muted)
        items.drop(2).take(2).forEach { ProtectionRow(it) }
    }
}

@Composable
private fun AppsStep() {
    val graph = LocalContext.current.graph
    val apps by graph.apps.apps.collectAsState()
    val unclassified = apps.filter { it.baseClassification.category == AppCategory.UNCLASSIFIED }
    val essential = apps.count { it.baseClassification.category == AppCategory.ESSENTIAL }
    val entertainment = apps.count { it.baseClassification.category == AppCategory.ENTERTAINMENT }

    Title("Your apps")
    Body("Found ${apps.size} apps: $essential essential, $entertainment entertainment, ${unclassified.size} unclassified.\n\nUnclassified apps are restricted by default. Tick the ones you need for daily life (banking, work, transport).")
    Spacer(Modifier.height(16.dp))
    unclassified.forEach { app ->
        val checked = app.classification.source == ClassificationSource.USER_WHITELIST
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Checkbox(
                checked = checked,
                onCheckedChange = { graph.settings.setWhitelisted(app.packageName, it) },
                colors = CheckboxDefaults.colors(checkedColor = Color.White, checkmarkColor = Color.Black, uncheckedColor = Muted),
            )
            Text(app.label, fontSize = 17.sp)
        }
    }
}

@Composable
private fun Done() {
    val graph = LocalContext.current.graph
    val state by graph.unlocks.state.collectAsState()
    Title("You're set.")
    Body("${state.config.unlocksPerDay} unlocks a day, ${state.config.sessionMinutes} minutes each.\n\nSwipe left on the home screen to find your entertainment apps. Settings are at the bottom of the first screen.")
}

@Composable
private fun Footer(step: Step, next: () -> Unit, onFinished: () -> Unit) {
    val optional = step == Step.HOME || step == Step.GUARD
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        when (step) {
            Step.WELCOME -> PrimaryButton("Get started", Modifier.fillMaxWidth(), onClick = next)
            Step.DONE -> PrimaryButton("Open Disconnected", Modifier.fillMaxWidth(), onClick = onFinished)
            else -> PrimaryButton(if (optional) "Continue" else "Next", Modifier.fillMaxWidth(), onClick = next)
        }
        if (optional) {
            Text(
                "You can finish this later in Settings.",
                fontSize = 12.sp,
                color = Muted,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            )
        }
    }
}
