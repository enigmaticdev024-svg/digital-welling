package com.disconnected.launcher.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.disconnected.launcher.data.InstalledApp
import com.disconnected.launcher.domain.AppCategory
import com.disconnected.launcher.domain.ClassificationSource
import com.disconnected.launcher.domain.ConfigChange
import com.disconnected.launcher.enforcement.Verdict
import com.disconnected.launcher.graph
import com.disconnected.launcher.ui.describe
import com.disconnected.launcher.ui.theme.Muted
import com.disconnected.launcher.ui.theme.PrimaryButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(onClose: () -> Unit) {
    val graph = LocalContext.current.graph
    val unlock by graph.unlocks.state.collectAsState()
    val apps by graph.apps.apps.collectAsState()
    val log by graph.log.entries.collectAsState()
    val protection = rememberProtectionItems()

    val target = unlock.pendingConfig ?: unlock.config
    var draft by remember(target) { mutableStateOf(target) }
    var budgetMessage by remember { mutableStateOf<String?>(null) }

    val unclassified = apps.filter { it.baseClassification.category == AppCategory.UNCLASSIFIED }
    val essential = apps.filter { it.baseClassification.category == AppCategory.ESSENTIAL }
    val entertainment = apps.filter { it.baseClassification.category == AppCategory.ENTERTAINMENT }
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 28.dp),
    ) {
        item {
            Row(Modifier.padding(top = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Settings", fontSize = 34.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f))
                Text("Done", fontSize = 16.sp, modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
            }
        }

        // --- Budget ---------------------------------------------------------------------------
        item {
            SectionTitle("Daily unlocks")
            BudgetEditor(draft) { draft = it; budgetMessage = null }
            Spacer(Modifier.height(16.dp))
            Text(
                "Stricter limits apply immediately. Looser limits apply from tomorrow, " +
                    "so they can't be changed in a moment of temptation.",
                fontSize = 13.sp,
                color = Muted,
            )
            if (draft != target) {
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Save") {
                    budgetMessage = when (graph.unlocks.updateConfig(draft)) {
                        ConfigChange.APPLIED_NOW -> "Saved. Applies now."
                        ConfigChange.SCHEDULED_TOMORROW -> "Saved. Applies from tomorrow."
                        ConfigChange.UNCHANGED -> null
                    }
                }
            }
            unlock.pendingConfig?.let {
                Text(
                    "Scheduled for tomorrow: ${it.unlocksPerDay} unlocks × ${it.sessionMinutes} min " +
                        "(today: ${unlock.config.unlocksPerDay} × ${unlock.config.sessionMinutes} min)",
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            budgetMessage?.let { Text(it, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
        }

        // --- Protection status ----------------------------------------------------------------
        item { SectionTitle("Protection") }
        items(protection, key = { it.title }) { ProtectionRow(it) }

        // --- Apps -----------------------------------------------------------------------------
        item {
            SectionTitle("Unclassified apps (${unclassified.size})")
            Text(
                "Restricted by default. Whitelist the ones that are genuinely essential to you.",
                fontSize = 13.sp,
                color = Muted,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        items(unclassified, key = { "u:" + it.packageName }) { app ->
            ToggleRow(
                app = app,
                toggleLabel = "Essential",
                checked = app.classification.source == ClassificationSource.USER_WHITELIST,
                enabled = app.classification.source != ClassificationSource.USER_RESTRICTED,
            ) { graph.settings.setWhitelisted(app.packageName, it) }
        }

        item { SectionTitle("Essential (${essential.size})") }
        items(essential, key = { "e:" + it.packageName }) { app ->
            ToggleRow(
                app = app,
                toggleLabel = "Restrict",
                checked = app.classification.source == ClassificationSource.USER_RESTRICTED,
            ) { graph.settings.setRestricted(app.packageName, it) }
        }

        item {
            SectionTitle("Entertainment (${entertainment.size})")
            Text(
                "Always behind an unlock. These cannot be whitelisted.",
                fontSize = 13.sp,
                color = Muted,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        items(entertainment, key = { "x:" + it.packageName }) { app ->
            AppInfoRow(app)
        }

        // --- PoC evidence ---------------------------------------------------------------------
        item {
            SectionTitle("Enforcement log (proof of concept)")
            if (log.isEmpty()) {
                Text("Open any app to see detections here.", fontSize = 13.sp, color = Muted)
            } else {
                Text(
                    "Clear",
                    fontSize = 13.sp,
                    color = Muted,
                    modifier = Modifier.clickable { graph.log.clear() }.padding(vertical = 4.dp),
                )
            }
        }
        items(log) { entry ->
            Text(
                buildString {
                    append(timeFormat.format(Date(entry.at)))
                    append("  ")
                    append(entry.label)
                    append(" — ")
                    append(entry.verdict.label)
                    append(" · ")
                    append(entry.strategy.label)
                    entry.latencyMs?.let { append(" · ${it} ms") }
                },
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = if (entry.verdict == Verdict.BLOCK) Color.White else Muted,
                modifier = Modifier.padding(vertical = 3.dp),
            )
        }

        item {
            SectionTitle("About")
            Text(
                "Disconnected 0.1.0 (proof of concept)\n" +
                    "App database v${graph.catalog.version} · ${graph.catalog.entries.size} entries · ${graph.catalog.updated}\n" +
                    "Works fully offline. This app has no internet permission.",
                fontSize = 13.sp,
                color = Muted,
            )
            Spacer(Modifier.height(48.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    app: InstalledApp,
    toggleLabel: String,
    checked: Boolean,
    enabled: Boolean = true,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(app.label, fontSize = 17.sp)
            Text(app.classification.describe(), fontSize = 12.sp, color = Muted)
        }
        Text(toggleLabel, fontSize = 12.sp, color = Muted, modifier = Modifier.padding(end = 8.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = Color.White,
                uncheckedThumbColor = Muted,
                uncheckedTrackColor = Color.Black,
            ),
        )
    }
}

@Composable
private fun AppInfoRow(app: InstalledApp) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Text(app.label, fontSize = 17.sp)
        Text(app.classification.describe(), fontSize = 12.sp, color = Muted)
    }
}
