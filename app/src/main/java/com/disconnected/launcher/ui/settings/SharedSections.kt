package com.disconnected.launcher.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.disconnected.launcher.domain.UnlockConfig
import com.disconnected.launcher.enforcement.Protection
import com.disconnected.launcher.graph
import com.disconnected.launcher.ui.theme.Faint
import com.disconnected.launcher.ui.theme.Muted

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        fontSize = 12.sp,
        letterSpacing = 1.5.sp,
        color = Muted,
        modifier = modifier.padding(top = 32.dp, bottom = 8.dp),
    )
}

/** Counter for unlocks/day + choice of session length. */
@Composable
fun BudgetEditor(config: UnlockConfig, onChange: (UnlockConfig) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Unlocks per day", fontSize = 18.sp, modifier = Modifier.weight(1f))
        Stepper("−", enabled = config.unlocksPerDay > UnlockConfig.UNLOCK_RANGE.first) {
            onChange(config.copy(unlocksPerDay = config.unlocksPerDay - 1))
        }
        Text("${config.unlocksPerDay}", fontSize = 22.sp, modifier = Modifier.padding(horizontal = 18.dp))
        Stepper("+", enabled = config.unlocksPerDay < UnlockConfig.UNLOCK_RANGE.last) {
            onChange(config.copy(unlocksPerDay = config.unlocksPerDay + 1))
        }
    }
    Text("Session length", fontSize = 18.sp, modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        UnlockConfig.SESSION_OPTIONS.forEach { minutes ->
            val selected = minutes == config.sessionMinutes
            Box(
                Modifier
                    .border(1.dp, if (selected) Color.White else Faint, RoundedCornerShape(18.dp))
                    .clickable { onChange(config.copy(sessionMinutes = minutes)) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text("$minutes min", fontSize = 14.sp, color = if (selected) Color.White else Muted)
            }
        }
    }
}

@Composable
private fun Stepper(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .border(1.dp, if (enabled) Color.White else Faint, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, fontSize = 20.sp, color = if (enabled) Color.White else Faint) }
}

data class ProtectionItem(
    val title: String,
    val detail: String,
    val ok: Boolean,
    val required: Boolean,
    val fix: (Context) -> Intent,
)

/** Re-reads permission state every time the screen resumes (user returns from Settings). */
@Composable
fun rememberProtectionItems(): List<ProtectionItem> {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    return remember(tick) {
        val accessibilityOn = Protection.isAccessibilityEnabled(context)
        val running = context.graph.accessibilityRunning.value
        listOf(
            ProtectionItem(
                "Home screen",
                "Disconnected must be the default launcher.",
                Protection.isDefaultLauncher(context),
                required = true,
            ) { Protection.homeSettings() },
            ProtectionItem(
                "App guard (accessibility)",
                when {
                    accessibilityOn && running -> "Running. Detects which app is in front, instantly."
                    accessibilityOn -> "Enabled but not running yet. Toggle it off and on if this persists."
                    else -> "Primary protection. Blocks restricted apps from any entry point."
                },
                accessibilityOn,
                required = true,
            ) { Protection.accessibilitySettings() },
            ProtectionItem(
                "Usage access (fallback)",
                "Used only if the app guard is off. Slower (≈1 s).",
                Protection.hasUsageAccess(context),
                required = false,
            ) { Protection.usageAccessSettings() },
            ProtectionItem(
                "Display over other apps (fallback)",
                "Lets the fallback show the block screen.",
                Protection.canDrawOverlays(context),
                required = false,
            ) { Protection.overlaySettings(it) },
            ProtectionItem(
                "Unrestricted battery",
                "Prevents some manufacturers from killing protection.",
                Protection.isIgnoringBatteryOptimizations(context),
                required = false,
            ) { Protection.batterySettings() },
        )
    }
}

@Composable
fun ProtectionRow(item: ProtectionItem) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { Protection.open(context, item.fix(context)) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (item.ok) "●" else "○",
            color = when {
                item.ok -> Color.White
                item.required -> Color(0xFFE57373)
                else -> Muted
            },
            fontSize = 16.sp,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, fontSize = 16.sp)
            Text(item.detail, fontSize = 13.sp, color = Muted)
        }
        if (!item.ok) Text("Fix", fontSize = 14.sp, color = Color.White)
    }
}
