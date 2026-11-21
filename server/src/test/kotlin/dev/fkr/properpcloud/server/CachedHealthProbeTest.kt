package dev.fkr.properpcloud.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.Executor

class CachedHealthProbeTest {
    @Test
    fun publicHealthReadsScheduleOneBackgroundProbeAndReturnImmediately() {
        val tasks = mutableListOf<Runnable>()
        var calls = 0
        val probe = CachedHealthProbe(1_000, Executor { tasks += it }, { calls += 1; true }, { 10_000 })
        repeat(50) { assertNull(probe.current()) }
        assertEquals(1, tasks.size)
        assertEquals(0, calls)
        tasks.removeAt(0).run()
        assertEquals(true, probe.current())
        assertEquals(1, calls)
        assertEquals(0, tasks.size)
    }

    @Test
    fun staleValueIsServedWhileOnlyOneRefreshRunsAndThenUpdated() {
        val tasks = mutableListOf<Runnable>()
        var now = 10_000L
        var calls = 0
        var online = true
        val probe = CachedHealthProbe(1_000, Executor { tasks += it }, { calls += 1; online }, { now })
        assertNull(probe.current())
        tasks.removeAt(0).run()
        assertEquals(true, probe.current())
        now += 1_001
        online = false
        repeat(20) { assertEquals(true, probe.current()) }
        assertEquals(1, tasks.size)
        assertEquals(1, calls)
        tasks.removeAt(0).run()
        assertEquals(false, probe.current())
        assertEquals(2, calls)
        assertEquals(0, tasks.size)
    }
}
