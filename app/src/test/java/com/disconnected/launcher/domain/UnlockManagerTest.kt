package com.disconnected.launcher.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UnlockManagerTest {

    private class FakeClock(var now: Long = 1_000_000L, var today: String = "2026-12-04") : Clock {
        override fun now() = now
        override fun today() = today
    }

    private class MemoryStore : UnlockStore {
        var saved: UnlockState? = null
        override fun load() = saved
        override fun save(state: UnlockState) { saved = state }
    }

    private val minute = 60_000L
    private lateinit var clock: FakeClock
    private lateinit var store: MemoryStore
    private lateinit var manager: UnlockManager

    @Before
    fun setUp() {
        clock = FakeClock()
        store = MemoryStore()
        manager = UnlockManager(store, clock, UnlockConfig(unlocksPerDay = 2, sessionMinutes = 15))
    }

    @Test
    fun `session lasts exactly the configured duration`() {
        assertEquals(StartResult.STARTED, manager.startSession())
        clock.now += 15 * minute - 1
        assertTrue(manager.isSessionActive())
        clock.now += 1
        assertFalse(manager.isSessionActive())
    }

    @Test
    fun `cannot start a second session while one is running`() {
        manager.startSession()
        assertEquals(StartResult.ALREADY_ACTIVE, manager.startSession())
        assertEquals(1, manager.state.value.used)
    }

    @Test
    fun `budget is exhausted after the daily number of unlocks`() {
        repeat(2) {
            assertEquals(StartResult.STARTED, manager.startSession())
            manager.endSession()
        }
        assertEquals(StartResult.NO_UNLOCKS_LEFT, manager.startSession())
        assertEquals(0, manager.state.value.remaining)
    }

    @Test
    fun `ending a session early does not refund the unlock`() {
        manager.startSession()
        manager.endSession()
        assertEquals(1, manager.state.value.remaining)
    }

    @Test
    fun `counter resets at midnight`() {
        manager.startSession(); manager.endSession()
        manager.startSession(); manager.endSession()
        clock.today = "2026-12-05"
        assertEquals(2, manager.refresh().remaining)
    }

    @Test
    fun `session that started before midnight keeps running after it`() {
        manager.startSession()
        clock.today = "2026-12-05"
        clock.now += 5 * minute
        val s = manager.refresh()
        assertTrue(s.hasSession)
        assertEquals(0, s.used)
    }

    @Test
    fun `moving the clock backwards ends the session`() {
        manager.startSession()
        clock.now -= 10 * minute
        assertFalse(manager.isSessionActive())
    }

    @Test
    fun `stricter config applies immediately`() {
        val result = manager.updateConfig(UnlockConfig(unlocksPerDay = 1, sessionMinutes = 10))
        assertEquals(ConfigChange.APPLIED_NOW, result)
        assertEquals(1, manager.state.value.config.unlocksPerDay)
        assertNull(manager.state.value.pendingConfig)
    }

    @Test
    fun `looser config is deferred until tomorrow`() {
        val result = manager.updateConfig(UnlockConfig(unlocksPerDay = 5, sessionMinutes = 15))
        assertEquals(ConfigChange.SCHEDULED_TOMORROW, result)
        assertEquals(2, manager.state.value.config.unlocksPerDay)

        clock.today = "2026-12-05"
        val s = manager.refresh()
        assertEquals(5, s.config.unlocksPerDay)
        assertNull(s.pendingConfig)
    }

    @Test
    fun `onboarding may set a looser config immediately`() {
        assertEquals(ConfigChange.APPLIED_NOW, manager.updateConfig(UnlockConfig(5, 30), immediate = true))
        assertEquals(5, manager.state.value.config.unlocksPerDay)
    }

    @Test
    fun `state survives process death`() {
        manager.startSession()
        val revived = UnlockManager(store, clock)
        assertTrue(revived.isSessionActive())
        assertEquals(1, revived.state.value.used)
    }
}
