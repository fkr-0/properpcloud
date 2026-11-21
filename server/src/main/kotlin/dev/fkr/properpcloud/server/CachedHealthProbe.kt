package dev.fkr.properpcloud.server

import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Single-flight, TTL-cached health probe; slow remote work never blocks the request thread. */
internal class CachedHealthProbe(
    private val ttlMillis: Long,
    private val executor: Executor,
    private val probe: () -> Boolean,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    private data class Snapshot(val checkedAtMillis: Long, val online: Boolean)

    private val cached = AtomicReference<Snapshot?>(null)
    private val inFlight = AtomicBoolean(false)

    init {
        require(ttlMillis > 0) { "health cache TTL must be positive" }
    }

    fun current(): Boolean? {
        val now = clockMillis()
        val snapshot = cached.get()
        if (snapshot != null && now >= snapshot.checkedAtMillis && now - snapshot.checkedAtMillis < ttlMillis) return snapshot.online
        if (inFlight.compareAndSet(false, true)) {
            try {
                executor.execute {
                    try {
                        cached.set(Snapshot(clockMillis(), runCatching(probe).getOrDefault(false)))
                    } finally {
                        inFlight.set(false)
                    }
                }
            } catch (_: RuntimeException) {
                inFlight.set(false)
            }
        }
        return snapshot?.online
    }
}
