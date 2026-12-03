package com.disconnected.launcher.enforcement

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory evidence for the proof of concept: what was detected, by which strategy, what we
 * decided and how fast. Shown in Settings so the client can validate enforcement on real devices.
 * Never persisted, never leaves the device.
 */
class EnforcementLog(private val capacity: Int = 50) {

    data class Entry(
        val at: Long,
        val packageName: String,
        val label: String,
        val verdict: Verdict,
        val strategy: Strategy,
        val latencyMs: Long?,
    )

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    fun record(entry: Entry) {
        _entries.update { list ->
            val last = list.firstOrNull()
            val duplicate = last != null &&
                last.packageName == entry.packageName &&
                last.verdict == entry.verdict &&
                entry.at - last.at < DEDUPE_WINDOW_MS
            if (duplicate) list else (listOf(entry) + list).take(capacity)
        }
    }

    fun clear() {
        _entries.value = emptyList()
    }

    private companion object {
        const val DEDUPE_WINDOW_MS = 5_000L
    }
}
