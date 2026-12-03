package com.disconnected.launcher.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's daily budget: [unlocksPerDay] sessions, each lasting exactly [sessionMinutes]. */
data class UnlockConfig(val unlocksPerDay: Int = 3, val sessionMinutes: Int = 15) {
    init {
        require(unlocksPerDay in UNLOCK_RANGE) { "unlocksPerDay out of range: $unlocksPerDay" }
        require(sessionMinutes in 1..120) { "sessionMinutes out of range: $sessionMinutes" }
    }

    val sessionMillis: Long get() = sessionMinutes * 60_000L

    /** True if this config allows more than [other] on either axis (more unlocks or longer sessions). */
    fun isLooserThan(other: UnlockConfig): Boolean =
        unlocksPerDay > other.unlocksPerDay || sessionMinutes > other.sessionMinutes

    companion object {
        val UNLOCK_RANGE = 0..10
        val SESSION_OPTIONS = listOf(5, 10, 15, 20, 30)
    }
}

data class UnlockState(
    /** Local date (ISO yyyy-MM-dd) that [used] belongs to. */
    val day: String,
    val used: Int,
    val config: UnlockConfig,
    /** A looser config that the user chose; it applies from the next day. */
    val pendingConfig: UnlockConfig? = null,
    val sessionStartedAt: Long? = null,
    val sessionEndsAt: Long? = null,
) {
    val remaining: Int get() = (config.unlocksPerDay - used).coerceAtLeast(0)
    val hasSession: Boolean get() = sessionEndsAt != null
    fun millisLeft(now: Long): Long = ((sessionEndsAt ?: now) - now).coerceAtLeast(0)
}

enum class StartResult { STARTED, ALREADY_ACTIVE, NO_UNLOCKS_LEFT }
enum class ConfigChange { APPLIED_NOW, SCHEDULED_TOMORROW, UNCHANGED }

interface Clock {
    fun now(): Long
    /** Current local date as ISO yyyy-MM-dd. */
    fun today(): String
}

interface UnlockStore {
    fun load(): UnlockState?
    fun save(state: UnlockState)
}

/**
 * The unlock economy. All rules live here and are unit-tested:
 *
 * - every unlock opens *all* restricted apps for a fixed duration; no pause, no extension;
 * - ending a session early does not refund the unlock;
 * - the counter resets at local midnight (a session running over midnight continues);
 * - if the wall clock moves backwards during a session, the session ends (anti-tamper);
 * - stricter budgets apply immediately, looser ones only from tomorrow (anti-impulse).
 */
class UnlockManager(
    private val store: UnlockStore,
    private val clock: Clock,
    defaultConfig: UnlockConfig = UnlockConfig(),
) {
    private val _state = MutableStateFlow(
        normalize(store.load() ?: UnlockState(day = clock.today(), used = 0, config = defaultConfig)),
    )
    val state: StateFlow<UnlockState> = _state.asStateFlow()

    /** Applies day rollover and session expiry. Cheap; call it whenever "now" matters. */
    @Synchronized
    fun refresh(): UnlockState {
        val current = _state.value
        val normalized = normalize(current)
        if (normalized != current) commit(normalized)
        return normalized
    }

    @Synchronized
    fun isSessionActive(): Boolean = refresh().hasSession

    @Synchronized
    fun startSession(): StartResult {
        val s = refresh()
        if (s.hasSession) return StartResult.ALREADY_ACTIVE
        if (s.remaining <= 0) return StartResult.NO_UNLOCKS_LEFT
        val now = clock.now()
        commit(s.copy(used = s.used + 1, sessionStartedAt = now, sessionEndsAt = now + s.config.sessionMillis))
        return StartResult.STARTED
    }

    @Synchronized
    fun endSession() {
        val s = refresh()
        if (s.hasSession) commit(s.copy(sessionStartedAt = null, sessionEndsAt = null))
    }

    /**
     * Changes the daily budget. [immediate] is only used during onboarding, before the user
     * has started relying on the limits.
     */
    @Synchronized
    fun updateConfig(newConfig: UnlockConfig, immediate: Boolean = false): ConfigChange {
        val s = refresh()
        val target = s.pendingConfig ?: s.config
        if (newConfig == target) return ConfigChange.UNCHANGED
        return if (immediate || !newConfig.isLooserThan(s.config)) {
            commit(s.copy(config = newConfig, pendingConfig = null))
            ConfigChange.APPLIED_NOW
        } else {
            commit(s.copy(pendingConfig = newConfig))
            ConfigChange.SCHEDULED_TOMORROW
        }
    }

    private fun normalize(s: UnlockState): UnlockState {
        var r = s
        val today = clock.today()
        if (r.day != today) {
            r = r.copy(day = today, used = 0, config = r.pendingConfig ?: r.config, pendingConfig = null)
        }
        val end = r.sessionEndsAt
        if (end != null) {
            val now = clock.now()
            val clockWentBack = r.sessionStartedAt?.let { now < it } ?: false
            if (now >= end || clockWentBack) r = r.copy(sessionStartedAt = null, sessionEndsAt = null)
        }
        return r
    }

    private fun commit(s: UnlockState) {
        store.save(s)
        _state.value = s
    }
}
