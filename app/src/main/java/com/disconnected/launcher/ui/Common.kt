package com.disconnected.launcher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.disconnected.launcher.domain.AppCategory
import com.disconnected.launcher.domain.Classification
import com.disconnected.launcher.ui.theme.Muted
import kotlinx.coroutines.delay

/** Wall-clock time that recomposes every [intervalMs]. */
@Composable
fun rememberNow(intervalMs: Long = 1_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(intervalMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(intervalMs - now % intervalMs)
        }
    }
    return now
}

fun formatCountdown(millis: Long): String {
    val totalSeconds = (millis + 999) / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

fun Classification.describe(): String = when (category) {
    AppCategory.ESSENTIAL -> "Essential"
    AppCategory.ENTERTAINMENT -> "Entertainment"
    AppCategory.UNCLASSIFIED -> "Unclassified"
} + " · " + source.label

/** Text-only app row: the core of a minimalist launcher. */
@Composable
fun AppRow(
    label: String,
    modifier: Modifier = Modifier,
    secondary: String? = null,
    dimmed: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
    ) {
        Text(label, fontSize = 22.sp, color = if (dimmed) Muted else androidx.compose.ui.graphics.Color.White)
        if (secondary != null) Text(secondary, fontSize = 12.sp, color = Muted)
    }
}
