package dev.fkr.properpcloud.core.model

import kotlin.math.roundToLong

/**
 * Long-form (audiobook-style) playback rules that depend only on media duration, so they apply
 * to any tab and any source. Files at or above [THRESHOLD_MILLIS] get tighter progress
 * checkpoints and the precision scrubber.
 */
object LongFormPlaybackPolicy {
    const val THRESHOLD_MILLIS: Long = 30L * 60L * 1_000L
    const val CHECKPOINT_INTERVAL_MILLIS: Long = 5_000L

    fun isLongForm(durationMillis: Long?): Boolean =
        durationMillis != null && durationMillis >= THRESHOLD_MILLIS

    /** Checkpoint policy: ~5 s granularity for long-form media, the 30 s default otherwise. */
    fun checkpointPolicyFor(durationMillis: Long?): PlaybackCheckpointPolicy =
        if (isLongForm(durationMillis)) {
            PlaybackCheckpointPolicy(
                minimumPositionDeltaMillis = CHECKPOINT_INTERVAL_MILLIS,
                minimumCheckpointIntervalMillis = CHECKPOINT_INTERVAL_MILLIS,
            )
        } else {
            PlaybackCheckpointPolicy()
        }
}

/**
 * Pitch-bend style precision seeking: a fader whose centre is the current position and whose
 * extremes reach [SPAN_FRACTION] of the full duration backwards/forwards.
 */
object PrecisionSeek {
    const val SPAN_FRACTION: Double = 0.10

    /** [fader] is -1.0 (full back) .. 0.0 (centre) .. +1.0 (full forward); out-of-range is clamped. */
    fun targetPositionMillis(anchorMillis: Long, durationMillis: Long, fader: Float): Long {
        require(durationMillis >= 0) { "duration must not be negative" }
        val clamped = fader.toDouble().coerceIn(-1.0, 1.0)
        val offset = (clamped * SPAN_FRACTION * durationMillis).roundToLong()
        return (anchorMillis + offset).coerceIn(0, durationMillis)
    }

    fun spanMillis(durationMillis: Long): Long = (SPAN_FRACTION * durationMillis).roundToLong()
}
