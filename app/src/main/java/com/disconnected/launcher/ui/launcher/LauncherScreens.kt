package com.disconnected.launcher.ui.launcher

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.disconnected.launcher.data.InstalledApp
import com.disconnected.launcher.domain.AppCategory
import com.disconnected.launcher.domain.StartResult
import com.disconnected.launcher.domain.UnlockState
import com.disconnected.launcher.enforcement.Strategy
import com.disconnected.launcher.enforcement.Verdict
import com.disconnected.launcher.graph
import com.disconnected.launcher.ui.AppRow
import com.disconnected.launcher.ui.describe
import com.disconnected.launcher.ui.formatCountdown
import com.disconnected.launcher.ui.rememberNow
import com.disconnected.launcher.ui.settings.SettingsScreen
import com.disconnected.launcher.ui.theme.Faint
import com.disconnected.launcher.ui.theme.Muted
import com.disconnected.launcher.ui.theme.PrimaryButton
import com.disconnected.launcher.ui.theme.QuietButton
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PAGE_ESSENTIALS = 0
private const val PAGE_ENTERTAINMENT = 1

@Composable
fun LauncherRoot(homePresses: StateFlow<Int>) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { 2 }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    val apps by graph.apps.apps.collectAsState()
    val unlock by graph.unlocks.state.collectAsState()
    val now = rememberNow()
    val sessionActive = unlock.sessionEndsAt?.let { it > now } == true

    // Keeps the unlock state honest (expiry, midnight) while the launcher is visible.
    LaunchedEffect(now) { graph.unlocks.refresh() }

    // Home pressed while already home -> back to screen 1, close settings.
    val presses by homePresses.collectAsState()
    LaunchedEffect(presses) {
        showSettings = false
        pager.animateScrollToPage(PAGE_ESSENTIALS)
    }

    // A launcher never "exits" on Back.
    BackHandler {
        if (showSettings) showSettings = false
        else scope.launch { pager.animateScrollToPage(PAGE_ESSENTIALS) }
    }

    var confirmFor by remember { mutableStateOf<InstalledApp?>(null) }

    val open: (InstalledApp) -> Unit = { app ->
        // Defense in depth: the launcher itself never opens a locked app.
        val decision = graph.engine.evaluate(app.packageName, Strategy.LAUNCHER)
        if (decision == null || decision.verdict != Verdict.BLOCK) {
            graph.apps.launch(app)
        } else {
            confirmFor = app
        }
    }

    if (showSettings) {
        SettingsScreen(onClose = { showSettings = false })
    } else {
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                when (page) {
                    PAGE_ESSENTIALS -> EssentialsPage(
                        apps = apps.filter { !it.classification.isRestricted },
                        unlock = unlock,
                        now = now,
                        sessionActive = sessionActive,
                        onOpen = open,
                        onSettings = { showSettings = true },
                        onNext = { scope.launch { pager.animateScrollToPage(PAGE_ENTERTAINMENT) } },
                    )

                    else -> EntertainmentPage(
                        apps = apps.filter { it.classification.isRestricted },
                        unlock = unlock,
                        now = now,
                        sessionActive = sessionActive,
                        onOpen = open,
                        onUnlock = { graph.unlocks.startSession() },
                        onEndSession = { graph.unlocks.endSession() },
                    )
                }
            }
            PageDots(
                current = pager.currentPage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
            )
        }
    }

    confirmFor?.let { app ->
        UnlockDialog(
            app = app,
            unlock = unlock,
            onDismiss = { confirmFor = null },
            onConfirm = {
                confirmFor = null
                if (graph.unlocks.startSession() != StartResult.NO_UNLOCKS_LEFT) graph.apps.launch(app)
            },
        )
    }
}

// --- Screen 1: Essentials --------------------------------------------------------------------

@Composable
private fun EssentialsPage(
    apps: List<InstalledApp>,
    unlock: UnlockState,
    now: Long,
    sessionActive: Boolean,
    onOpen: (InstalledApp) -> Unit,
    onSettings: () -> Unit,
    onNext: () -> Unit,
) {
    val context = LocalContext.current
    val graph = context.graph
    val detected by graph.apps.lastDetected.collectAsState()
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    val dateFormat = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        Text(timeFormat.format(Date(now)), fontSize = 64.sp, fontWeight = FontWeight.Light)
        Text(dateFormat.format(Date(now)), fontSize = 16.sp, color = Muted)
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (sessionActive) {
                "Unlocked · ${formatCountdown(unlock.millisLeft(now))} left"
            } else {
                "${unlock.remaining} of ${unlock.config.unlocksPerDay} unlocks left"
            },
            fontSize = 14.sp,
            color = if (sessionActive) Color.White else Muted,
            modifier = Modifier.clickable(onClick = onNext),
        )

        detected?.let {
            Spacer(Modifier.height(16.dp))
            Text(
                "New app detected: ${it.label} → ${it.classification.describe()}",
                fontSize = 13.sp,
                color = Muted,
                modifier = Modifier.clickable { graph.apps.dismissDetected() },
            )
        }

        Spacer(Modifier.height(32.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(apps, key = { it.packageName }) { app ->
                AppRow(label = app.label, onClick = { onOpen(app) })
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Settings", color = Muted, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onSettings))
            Text("Entertainment →", color = Muted, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onNext))
        }
    }
}

// --- Screen 2: Entertainment -----------------------------------------------------------------

@Composable
private fun EntertainmentPage(
    apps: List<InstalledApp>,
    unlock: UnlockState,
    now: Long,
    sessionActive: Boolean,
    onOpen: (InstalledApp) -> Unit,
    onUnlock: () -> Unit,
    onEndSession: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        Text("Entertainment", fontSize = 34.sp, fontWeight = FontWeight.Light)
        Text("Opens only with one of your daily unlocks.", fontSize = 14.sp, color = Muted)
        Spacer(Modifier.height(28.dp))

        if (sessionActive) {
            Text("Unlocked", fontSize = 14.sp, color = Muted)
            Text(formatCountdown(unlock.millisLeft(now)), fontSize = 48.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.height(12.dp))
            QuietButton("End session now", onClick = onEndSession)
        } else if (unlock.remaining > 0) {
            Text("Locked · ${unlock.remaining} of ${unlock.config.unlocksPerDay} unlocks left today", fontSize = 15.sp, color = Muted)
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Unlock for ${unlock.config.sessionMinutes} minutes", onClick = onUnlock)
        } else {
            Text("No unlocks left today.", fontSize = 18.sp)
            Text("They reset at midnight.", fontSize = 15.sp, color = Muted)
        }

        unlock.pendingConfig?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                "From tomorrow: ${it.unlocksPerDay} unlocks × ${it.sessionMinutes} min",
                fontSize = 13.sp,
                color = Muted,
            )
        }

        Spacer(Modifier.height(28.dp))
        if (apps.isEmpty()) {
            Text("No entertainment apps installed.", color = Muted)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(apps, key = { it.packageName }) { app ->
                AppRow(
                    label = app.label,
                    secondary = if (app.classification.category == AppCategory.UNCLASSIFIED) {
                        "unclassified — whitelist it in Settings if it is essential"
                    } else {
                        null
                    },
                    dimmed = !sessionActive,
                    onClick = { onOpen(app) },
                )
            }
        }
        Spacer(Modifier.height(36.dp))
    }
}

@Composable
private fun UnlockDialog(app: InstalledApp, unlock: UnlockState, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    if (unlock.remaining <= 0) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("${app.label} is locked") },
            text = { Text("You have used all ${unlock.config.unlocksPerDay} unlocks today. They reset at midnight.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open ${app.label}?") },
        text = {
            Text(
                "This uses 1 of your ${unlock.remaining} remaining unlocks. " +
                    "All entertainment apps open for ${unlock.config.sessionMinutes} minutes.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Use an unlock") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}

@Composable
private fun PageDots(current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(2) { index ->
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (index == current) Color.White else Faint),
            )
        }
    }
}
