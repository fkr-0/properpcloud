package dev.fkr.properpcloud.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LongFormPlaybackTest {
    private val thirtyMinutes = 30L * 60 * 1_000

    @Test
    fun thresholdIsInclusiveAtThirtyMinutes() {
        assertFalse(LongFormPlaybackPolicy.isLongForm(null))
        assertFalse(LongFormPlaybackPolicy.isLongForm(thirtyMinutes - 1))
        assertTrue(LongFormPlaybackPolicy.isLongForm(thirtyMinutes))
    }

    @Test
    fun longFormCheckpointsEveryFiveSecondsOfPositionOrTime() {
        val track = AudioTrack(SourceId("s"), NodeId("file:1"), NodeId("folder:0"), "book.m4b", durationMillis = thirtyMinutes)
        val queue = PlaybackQueue(1, listOf(QueueEntry(track, track.parentId)), 0)
        val mediaId = MediaIdentity.encode(track.sourceId, track.id)
        val cursor = PlaybackCheckpointCursor(mediaId, 100_000, 1_000, true)
        val obs = PlaybackObservation(mediaId, 105_000, thirtyMinutes, isPlaying = true)

        val longForm = LongFormPlaybackPolicy.checkpointPolicyFor(thirtyMinutes)
            .evaluate(queue, obs, cursor, observedAtEpochMillis = 2_000)
        val normal = LongFormPlaybackPolicy.checkpointPolicyFor(thirtyMinutes - 1)
            .evaluate(queue, obs, cursor, observedAtEpochMillis = 2_000)

        assertNotNull(longForm.progress)
        assertNull(normal.progress)
    }

    @Test
    fun faderCentreKeepsAnchor() {
        assertEquals(600_000L, PrecisionSeek.targetPositionMillis(600_000, 3_600_000, 0f))
    }

    @Test
    fun faderExtremesReachTenPercentOfFullLength() {
        assertEquals(1_200_000L, PrecisionSeek.targetPositionMillis(1_560_000, 3_600_000, -1f))
        assertEquals(1_920_000L, PrecisionSeek.targetPositionMillis(1_560_000, 3_600_000, 1f))
        assertEquals(360_000L, PrecisionSeek.spanMillis(3_600_000))
    }

    @Test
    fun targetIsClampedToMediaBounds() {
        assertEquals(0L, PrecisionSeek.targetPositionMillis(100_000, 3_600_000, -1f))
        assertEquals(3_600_000L, PrecisionSeek.targetPositionMillis(3_500_000, 3_600_000, 1f))
        assertEquals(3_600_000L, PrecisionSeek.targetPositionMillis(3_500_000, 3_600_000, 5f))
    }
}
