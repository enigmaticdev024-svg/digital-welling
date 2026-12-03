package com.disconnected.launcher.data

import android.content.Context
import com.disconnected.launcher.domain.Clock
import com.disconnected.launcher.domain.UnlockConfig
import com.disconnected.launcher.domain.UnlockState
import com.disconnected.launcher.domain.UnlockStore
import java.time.LocalDate

/** Persists the unlock state synchronously, so a session survives process death and reboots. */
class PrefsUnlockStore(context: Context) : UnlockStore {

    private val prefs = context.getSharedPreferences("unlocks", Context.MODE_PRIVATE)

    override fun load(): UnlockState? {
        val day = prefs.getString("day", null) ?: return null
        return runCatching {
            UnlockState(
                day = day,
                used = prefs.getInt("used", 0),
                config = UnlockConfig(prefs.getInt("cfg_unlocks", 3), prefs.getInt("cfg_minutes", 15)),
                pendingConfig = prefs.getInt("pending_unlocks", -1).takeIf { it >= 0 }?.let {
                    UnlockConfig(it, prefs.getInt("pending_minutes", 15))
                },
                sessionStartedAt = prefs.getLong("session_start", -1).takeIf { it >= 0 },
                sessionEndsAt = prefs.getLong("session_end", -1).takeIf { it >= 0 },
            )
        }.getOrNull()
    }

    override fun save(state: UnlockState) {
        prefs.edit()
            .putString("day", state.day)
            .putInt("used", state.used)
            .putInt("cfg_unlocks", state.config.unlocksPerDay)
            .putInt("cfg_minutes", state.config.sessionMinutes)
            .putInt("pending_unlocks", state.pendingConfig?.unlocksPerDay ?: -1)
            .putInt("pending_minutes", state.pendingConfig?.sessionMinutes ?: -1)
            .putLong("session_start", state.sessionStartedAt ?: -1)
            .putLong("session_end", state.sessionEndsAt ?: -1)
            .commit() // synchronous on purpose: a started session must never be lost
    }
}

object SystemClockSource : Clock {
    override fun now(): Long = System.currentTimeMillis()
    override fun today(): String = LocalDate.now().toString()
}
