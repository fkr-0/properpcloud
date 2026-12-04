package dev.fkr.properpcloud.app.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import dev.fkr.properpcloud.app.R
import dev.fkr.properpcloud.core.model.AudioTrack
import dev.fkr.properpcloud.core.model.MediaIdentity
import dev.fkr.properpcloud.core.model.NodeId
import dev.fkr.properpcloud.core.model.PlaybackQueue
import dev.fkr.properpcloud.core.model.QueueEntry
import dev.fkr.properpcloud.core.model.SourceId
import dev.fkr.properpcloud.core.model.StreamHandle
import dev.fkr.properpcloud.core.model.StreamResolutionException
import dev.fkr.properpcloud.core.model.StreamResolutionFailureKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@UnstableApi
class PlaybackConnectionTest {
    @Test
    fun loopbackPlaybackProxyIsTheOnlyCleartextHttpException() {
        val parser = RuntimeEnvironment.getApplication().resources.getXml(R.xml.network_security_config)
        var globalCleartextAllowed: Boolean? = null
        var loopbackCleartextAllowed: Boolean? = null
        val domains = mutableListOf<String>()
        try {
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "base-config" -> globalCleartextAllowed =
                            parser.getAttributeBooleanValue(null, "cleartextTrafficPermitted", true)
                        "domain-config" -> loopbackCleartextAllowed =
                            parser.getAttributeBooleanValue(null, "cleartextTrafficPermitted", false)
                        "domain" -> domains += parser.nextText()
                    }
                }
                parser.next()
            }
        } finally {
            parser.close()
        }

        assertEquals(false, globalCleartextAllowed)
        assertEquals(true, loopbackCleartextAllowed)
        assertEquals(listOf("127.0.0.1"), domains)
    }

    @Test
    fun retriablePlaybackFailureRequiresNetworkOrRefreshableHttpFailure() {
        assertTrue(
            isRetriablePlaybackFailure(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                responseCode = 403,
            ),
        )
        assertTrue(
            isRetriablePlaybackFailure(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                responseCode = null,
            ),
        )
        assertTrue(
            isRetriablePlaybackFailure(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                responseCode = null,
            ),
        )
        assertFalse(
            isRetriablePlaybackFailure(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                responseCode = 422,
            ),
        )
        assertFalse(
            isRetriablePlaybackFailure(
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                responseCode = null,
            ),
        )
    }

    @Test
    fun playbackFailuresExposeActionableRedactedMessages() {
        assertEquals(
            "Playback was interrupted by a network problem. Reconnect and press play to retry.",
            playbackErrorUserMessage(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                responseCode = null,
                errorCodeName = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED",
            ),
        )
        assertEquals(
            "Playback cannot access this media. Check the source permission and reconnect.",
            playbackErrorUserMessage(
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                responseCode = null,
                errorCodeName = "ERROR_CODE_IO_NO_PERMISSION",
            ),
        )
        assertEquals(
            "This media file could not be decoded. It may be corrupt or unsupported.",
            playbackErrorUserMessage(
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                responseCode = null,
                errorCodeName = "ERROR_CODE_DECODING_FAILED",
            ),
        )
    }

    @Test
    fun decoderQueryAndDeviceCapabilityFailuresExplainCodecRemediation() {
        val expected =
            "This device may not have a compatible audio decoder for this format. Try another format or a device with a supported codec."
        listOf(
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        ).forEach { errorCode ->
            val message = playbackErrorUserMessage(
                errorCode,
                responseCode = null,
                errorCodeName = "fixture",
            )
            assertEquals(expected, message)
            assertFalse(message.startsWith("Playback failed ("))
        }
    }

    @Test
    fun malformedAndUnsupportedMediaExposeCorruptMediaMessage() {
        val expected = "This media file could not be decoded. It may be corrupt or unsupported."
        listOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        ).forEach { errorCode ->
            assertEquals(
                expected,
                playbackErrorUserMessage(errorCode, responseCode = null, errorCodeName = "fixture"),
            )
        }
    }

    @Test
    fun outOfRangeReadExplainsPositionRecoveryInsteadOfCallingMediaCorrupt() {
        val expected = "The playback position is outside the available stream range. Restart from the beginning or seek to an earlier position."
        assertEquals(
            expected,
            playbackErrorUserMessage(
                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                responseCode = null,
                errorCodeName = "ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE",
            ),
        )
        assertEquals(
            expected,
            playbackErrorUserMessage(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                responseCode = 416,
                errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS",
            ),
        )
    }

    @Test
    fun missingPlaybackSourceIsTransientSoReconnectCanRecoverQueue() {
        val failure = missingPlaybackSourceFailure()

        assertEquals(StreamResolutionFailureKind.TRANSIENT, failure.kind)
        assertEquals("playback source is not connected", failure.message)
    }

    @Test
    fun playbackHttpFailuresDistinguishExpiredAccessFromMissingMedia() {
        assertEquals(
            "Playback access expired or was denied. Reconnect and press play to retry.",
            playbackErrorUserMessage(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                responseCode = 403,
                errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS",
            ),
        )
        assertEquals(
            "This media item is no longer available at its source.",
            playbackErrorUserMessage(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                responseCode = 404,
                errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS",
            ),
        )
    }

    @Test
    fun terminalItemFailuresSkipButTransientNetworkFailuresDoNotCascadeThroughQueue() {
        assertEquals(
            PlaybackFailureAction.SKIP_TO_NEXT,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                responseCode = null,
                refreshAvailable = false,
                hasNextMediaItem = true,
            ),
        )
        assertEquals(
            PlaybackFailureAction.SKIP_TO_NEXT,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                responseCode = 404,
                refreshAvailable = false,
                hasNextMediaItem = true,
            ),
        )
        assertEquals(
            PlaybackFailureAction.REFRESH_STREAM_LOCATION,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                responseCode = 403,
                refreshAvailable = true,
                hasNextMediaItem = true,
            ),
        )
        assertEquals(
            PlaybackFailureAction.SURFACE_FAILURE,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                responseCode = null,
                refreshAvailable = false,
                hasNextMediaItem = true,
            ),
        )
        assertEquals(
            PlaybackFailureAction.SURFACE_FAILURE,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                responseCode = null,
                refreshAvailable = false,
                hasNextMediaItem = false,
            ),
        )
    }

    @Test
    fun exhaustedPlaybackCapabilityRefreshPreservesQueueEvenWithFileNotFoundCode() {
        assertEquals(
            PlaybackFailureAction.REFRESH_STREAM_LOCATION,
            playbackFailureAction(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 403, true, true),
        )
        for (code in listOf(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)) {
            assertEquals(PlaybackFailureAction.SURFACE_FAILURE, playbackFailureAction(code, 403, false, true))
        }
    }

    @Test
    fun terminalMediaVariantsSkipWithoutTreatingPermissionFailureAsItemTerminal() {
        listOf(404, 410, 415, 422).forEach { responseCode ->
            assertEquals(
                PlaybackFailureAction.SKIP_TO_NEXT,
                playbackFailureAction(
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                    responseCode = responseCode,
                    refreshAvailable = false,
                    hasNextMediaItem = true,
                ),
            )
        }

        listOf(
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        ).forEach { errorCode ->
            assertEquals(
                PlaybackFailureAction.SKIP_TO_NEXT,
                playbackFailureAction(
                    errorCode,
                    responseCode = null,
                    refreshAvailable = false,
                    hasNextMediaItem = true,
                ),
            )
        }

        assertEquals(
            PlaybackFailureAction.SURFACE_FAILURE,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                responseCode = null,
                refreshAvailable = false,
                hasNextMediaItem = true,
            ),
        )
    }

    @Test
    fun rangeReadFailuresRecoverOnceInsteadOfConsumingTheQueueEntry() {
        assertEquals(
            PlaybackFailureAction.RECOVER_RANGE,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                responseCode = 416,
                refreshAvailable = false,
                hasNextMediaItem = true,
                rangeRecoveryAvailable = true,
            ),
        )
        assertEquals(
            PlaybackFailureAction.RECOVER_RANGE,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                responseCode = null,
                refreshAvailable = false,
                hasNextMediaItem = false,
                rangeRecoveryAvailable = true,
            ),
        )
        assertEquals(
            PlaybackFailureAction.SURFACE_FAILURE,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                responseCode = null,
                refreshAvailable = false,
                hasNextMediaItem = true,
                rangeRecoveryAvailable = false,
            ),
        )
        assertEquals(
            PlaybackFailureAction.SURFACE_FAILURE,
            playbackFailureAction(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                responseCode = 416,
                refreshAvailable = false,
                hasNextMediaItem = true,
                rangeRecoveryAvailable = false,
            ),
        )
    }

    @Test
    fun transientNetworkReadFailuresRetryCurrentItemWithoutSkipping() {
        listOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        ).forEach { errorCode ->
            assertEquals(
                PlaybackFailureAction.RETRY_TRANSIENT,
                playbackFailureAction(
                    errorCode = errorCode,
                    responseCode = null,
                    refreshAvailable = false,
                    hasNextMediaItem = false,
                    transientRetryAvailable = true,
                ),
            )
            assertEquals(
                PlaybackFailureAction.SURFACE_FAILURE,
                playbackFailureAction(
                    errorCode = errorCode,
                    responseCode = null,
                    refreshAvailable = false,
                    hasNextMediaItem = true,
                    transientRetryAvailable = false,
                ),
            )
        }
    }

    @Test
    fun boundedPlaybackRetryGateLimitsRetriesPerStableMediaIdentity() {
        val gate = BoundedPlaybackRetryGate()

        assertEquals(250L, gate.nextDelayMillis("pcloud:file:42"))
        assertEquals(500L, gate.nextDelayMillis("pcloud:file:42"))
        assertEquals(1_000L, gate.nextDelayMillis("pcloud:file:42"))
        assertNull(gate.nextDelayMillis("pcloud:file:42"))
        assertEquals(250L, gate.nextDelayMillis("pcloud:file:43"))

        gate.reset("pcloud:file:42")
        assertEquals(250L, gate.nextDelayMillis("pcloud:file:42"))
    }

    @Test
    fun transientReadRetryBudgetResetsOnlyAfterPlaybackActuallyStarts() {
        val gate = BoundedPlaybackRetryGate()
        val mediaId = "pcloud:file:42"

        assertEquals(listOf(250L, 500L, 1_000L), List(3) { gate.nextDelayMillis(mediaId) })
        assertNull(gate.nextDelayMillis(mediaId))

        resetReadRetryBudgetOnPlaybackStart(gate, mediaId, isPlaying = false)
        assertNull(gate.nextDelayMillis(mediaId))

        resetReadRetryBudgetOnPlaybackStart(gate, mediaId, isPlaying = true)
        assertEquals(250L, gate.nextDelayMillis(mediaId))
    }

    @Test
    fun failureSkipAdvancesForwardWithoutRepeatWraparound() {
        assertEquals(1, nextQueueIndexAfterFailure(currentIndex = 0, itemCount = 3))
        assertEquals(2, nextQueueIndexAfterFailure(currentIndex = 1, itemCount = 3))
        assertNull(nextQueueIndexAfterFailure(currentIndex = 2, itemCount = 3))
        assertNull(nextQueueIndexAfterFailure(currentIndex = -1, itemCount = 3))
    }

    @Test
    fun allBadQueueTerminatesAfterFiniteForwardSkips() {
        var index = 0
        var skips = 0
        val itemCount = 3
        while (true) {
            val next = nextQueueIndexAfterFailure(index, itemCount)
            val action = playbackFailureAction(
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                responseCode = null,
                refreshAvailable = false,
                hasNextMediaItem = next != null,
            )
            if (action != PlaybackFailureAction.SKIP_TO_NEXT) {
                assertEquals(PlaybackFailureAction.SURFACE_FAILURE, action)
                break
            }
            index = requireNotNull(next)
            skips += 1
            assertTrue("terminal failure skip loop must remain bounded", skips < itemCount)
        }

        assertEquals(2, skips)
        assertEquals(2, index)
    }

    @Test
    fun queuePreparationPreservesEveryStableItemAndRequestedPosition() = runTest {
        val items = listOf("first", "current", "later").map { mediaId ->
            MediaItem.Builder().setMediaId(mediaId).build()
        }

        val prepared = prepareMediaItemsForPlayback(items, startIndex = 1, startPositionMs = 42_000)

        assertEquals(items, prepared.items)
        assertEquals(listOf("first", "current", "later"), prepared.items.map { it.mediaId })
        assertEquals(1, prepared.startIndex)
        assertEquals(42_000, prepared.startPositionMs)
    }

    @Test
    fun queuePreparationClampsIndexWithoutDroppingItemsOrPosition() = runTest {
        val items = listOf("first", "last").map { mediaId ->
            MediaItem.Builder().setMediaId(mediaId).build()
        }

        val prepared = prepareMediaItemsForPlayback(items, startIndex = Int.MAX_VALUE, startPositionMs = 12_345)

        assertEquals(items, prepared.items)
        assertEquals(1, prepared.startIndex)
        assertEquals(12_345, prepared.startPositionMs)
    }

    @Test
    fun queuePreparationPreservesUnsetPositionSentinel() = runTest {
        val items = listOf(MediaItem.Builder().setMediaId("current").build())

        val prepared = prepareMediaItemsForPlayback(items, startIndex = 0, startPositionMs = C.TIME_UNSET)

        assertEquals(C.TIME_UNSET, prepared.startPositionMs)
    }

    @Test
    fun streamResolutionRetriesCapabilityAtExpiryBoundaryAfterDeterministicDelay() = runTest {
        val handles = listOf(
            StreamHandle("https://expired.example/audio", expiresAtEpochMillis = 30_000),
            StreamHandle("https://fresh.example/audio", expiresAtEpochMillis = 30_001),
        )
        val delays = mutableListOf<Long>()
        var attempts = 0

        val resolved = resolveStreamHandleWithRetry(
            resolver = { handles[attempts++] },
            nowEpochMillis = { 0L },
            wait = { duration ->
                delays += duration
                delay(duration)
            },
        )

        assertEquals("https://fresh.example/audio", resolved.url)
        assertEquals(2, attempts)
        assertEquals(listOf(250L), delays)
    }

    @Test
    fun streamResolutionRetriesTransientFailuresWithBoundedBackoff() = runTest {
        val delays = mutableListOf<Long>()
        var attempts = 0

        val failure = runCatching {
            resolveStreamHandleWithRetry(
                resolver = {
                    attempts += 1
                    throw StreamResolutionException(
                        StreamResolutionFailureKind.TRANSIENT,
                        "temporary provider failure",
                    )
                },
                nowEpochMillis = { 0L },
                wait = { duration ->
                    delays += duration
                    delay(duration)
                },
            )
        }.exceptionOrNull()

        assertTrue(failure is StreamResolutionException)
        assertEquals(StreamResolutionFailureKind.TRANSIENT, (failure as StreamResolutionException).kind)
        assertEquals(3, attempts)
        assertEquals(listOf(250L, 500L), delays)
    }

    @Test
    fun repeatedlyNearExpiredCapabilitiesStopAtTheRetryLimit() = runTest {
        val delays = mutableListOf<Long>()
        var attempts = 0

        val failure = runCatching {
            resolveStreamHandleWithRetry(
                resolver = {
                    attempts += 1
                    StreamHandle("https://near-expiry.example/audio", expiresAtEpochMillis = 29_999)
                },
                nowEpochMillis = { 0L },
                wait = { duration ->
                    delays += duration
                    delay(duration)
                },
            )
        }.exceptionOrNull()

        assertTrue(failure is StreamResolutionException)
        assertEquals(StreamResolutionFailureKind.TRANSIENT, (failure as StreamResolutionException).kind)
        assertEquals(3, attempts)
        assertEquals(listOf(250L, 500L), delays)
    }

    @Test
    fun permanentUnavailableItemIsNotRetried() = runTest {
        var attempts = 0
        val delays = mutableListOf<Long>()

        val failure = runCatching {
            resolveStreamHandleWithRetry(
                resolver = {
                    attempts += 1
                    throw StreamResolutionException(
                        StreamResolutionFailureKind.ITEM_UNAVAILABLE,
                        "missing stable item",
                    )
                },
                wait = { duration ->
                    delays += duration
                    delay(duration)
                },
                maxAttempts = 5,
            )
        }.exceptionOrNull()

        assertTrue(failure is StreamResolutionException)
        assertEquals(StreamResolutionFailureKind.ITEM_UNAVAILABLE, (failure as StreamResolutionException).kind)
        assertEquals(1, attempts)
        assertTrue(delays.isEmpty())
    }

    @Test
    fun manualSelectionAfterPlayerErrorRequiresPrepareBeforePlaybackCanResume() {
        assertTrue(shouldPrepareAfterManualSeek(Player.STATE_IDLE, hasPlayerError = true))
        assertTrue(shouldPrepareAfterManualSeek(Player.STATE_IDLE, hasPlayerError = false))
        assertTrue(shouldPrepareAfterManualSeek(Player.STATE_READY, hasPlayerError = true))
        assertFalse(shouldPrepareAfterManualSeek(Player.STATE_READY, hasPlayerError = false))
    }

    @Test
    fun delayedControllerBindingReplaysEarlyQueueWithStableItemsIndexPositionAndPlayIntent() {
        val queue = queueOf("first", "selected", "later").copy(currentIndex = 1)
        val handoff = PendingPlaybackQueueHandoff()
        val target = RecordingPlaybackQueueTarget()

        handoff.setQueue(queue, play = true, startPositionMillis = 42_000)

        assertFalse(handoff.isConnected)
        handoff.bind(target)

        assertEquals(queue.toStableMediaItems().map { it.mediaId }, target.items.map { it.mediaId })
        assertTrue(target.items.all { it.localConfiguration == null })
        assertEquals(1, target.startIndex)
        assertEquals(42_000L, target.startPositionMillis)
        assertTrue(target.prepared)
        assertTrue(target.played)
        assertEquals(listOf("stop", "clear", "set", "prepare", "play"), target.operations)
    }

    @Test
    fun delayedControllerBindingCoalescesReplacementAndPendingSelection() {
        val obsolete = queueOf("obsolete")
        val replacement = queueOf("first", "selected")
        val handoff = PendingPlaybackQueueHandoff()
        val target = RecordingPlaybackQueueTarget()

        handoff.setQueue(obsolete, play = true, startPositionMillis = 5_000)
        handoff.setQueue(replacement, play = false, startPositionMillis = 8_000)
        assertTrue(handoff.select(index = 1, play = true))
        handoff.bind(target)

        assertEquals(replacement.toStableMediaItems().map { it.mediaId }, target.items.map { it.mediaId })
        assertFalse(target.items.any { it.mediaId == obsolete.toStableMediaItems().single().mediaId })
        assertEquals(1, target.startIndex)
        assertEquals(0L, target.startPositionMillis)
        assertTrue(target.prepared)
        assertTrue(target.played)
        assertEquals(listOf("stop", "clear", "set", "prepare", "play"), target.operations)
    }

    @Test
    fun earlyClearSupersedesPendingQueueAndCannotResurrectItOnConnection() {
        val handoff = PendingPlaybackQueueHandoff()
        val target = RecordingPlaybackQueueTarget()

        handoff.setQueue(queueOf("stale"), play = true, startPositionMillis = 15_000)
        handoff.clear()
        handoff.bind(target)

        assertTrue(target.items.isEmpty())
        assertFalse(target.prepared)
        assertFalse(target.played)
        assertEquals(listOf("stop", "clear"), target.operations)
    }

    @Test
    fun failedControllerConnectionDiscardsPendingCommandsAndExposesActionableError() {
        val handoff = PendingPlaybackQueueHandoff()
        val target = RecordingPlaybackQueueTarget()

        handoff.setQueue(queueOf("not-delivered"), play = true, startPositionMillis = 0)
        handoff.fail()
        handoff.setQueue(queueOf("also-not-delivered"), play = true, startPositionMillis = 0)
        handoff.bind(target)

        assertTrue(handoff.isFailed)
        assertFalse(handoff.isConnected)
        assertTrue(target.operations.isEmpty())
        val failedState = PlaybackUiState(
            connected = true,
            isPlaying = true,
            error = "previous error",
        ).withPlaybackControllerConnectionFailure()
        assertFalse(failedState.connected)
        assertFalse(failedState.isPlaying)
        assertEquals(
            "Playback could not connect to the player service. Reopen the player and try again.",
            failedState.error,
        )
    }

    @Test
    fun stableQueueCarriesOnlyCanonicalConsistentMimeHints() {
        val sourceId = SourceId("pcloud")
        fun track(name: String, contentType: String?) = AudioTrack(
            sourceId = sourceId,
            id = NodeId("file:$name"),
            parentId = NodeId("folder:1"),
            name = name,
            contentType = contentType,
        )
        val queue = PlaybackQueue(
            entries = listOf(
                QueueEntry(track("chapter.m4b", null)),
                QueueEntry(track("recording.AIFF", "application/octet-stream")),
                QueueEntry(track("payload.exe", "audio/mpeg")),
                QueueEntry(track("mismatch.mp3", "audio/flac")),
                QueueEntry(track("movie.mp4", "application/octet-stream")),
                QueueEntry(track("voice", " AUDIO/OPUS ; codecs=opus ")),
            ),
        )

        val hints = queue.toStableMediaItems().map { item ->
            item.mediaMetadata.extras?.getString(PLAYBACK_MIME_TYPE_EXTRA)
        }

        assertEquals(
            listOf("audio/mp4", "audio/aiff", null, null, null, "audio/opus"),
            hints,
        )

        val audioItem = queue.toStableMediaItems().first()
        val deferred = audioItem.withDeferredStreamUri(
            Uri.Builder().scheme("properpcloud-stream").authority("item").build(),
        )
        assertEquals("audio/mp4", deferred.localConfiguration?.mimeType)
        assertEquals("properpcloud-stream", deferred.localConfiguration?.uri?.scheme)
    }

    private fun queueOf(vararg names: String): PlaybackQueue {
        val sourceId = SourceId("pcloud")
        return PlaybackQueue(
            entries = names.map { name ->
                QueueEntry(
                    AudioTrack(
                        sourceId = sourceId,
                        id = NodeId("file:$name"),
                        parentId = NodeId("folder:1"),
                        name = name,
                    ),
                )
            },
        )
    }

    private class RecordingPlaybackQueueTarget : PlaybackQueueCommandTarget {
        val operations = mutableListOf<String>()
        var items: List<MediaItem> = emptyList()
        var startIndex = -1
        var startPositionMillis = -1L
        var prepared = false
        var played = false

        override fun stop() {
            operations += "stop"
        }

        override fun clearMediaItems() {
            operations += "clear"
            items = emptyList()
        }

        override fun setMediaItems(items: List<MediaItem>, startIndex: Int, startPositionMillis: Long) {
            operations += "set"
            this.items = items
            this.startIndex = startIndex
            this.startPositionMillis = startPositionMillis
        }

        override fun prepare() {
            operations += "prepare"
            prepared = true
        }

        override fun play() {
            operations += "play"
            played = true
        }
    }

    @Test
    fun explicitRecoveryItemsCarryStableIdentityButNoEphemeralUri() {
        val track = AudioTrack(
            sourceId = SourceId("pcloud"),
            id = NodeId("file:42"),
            parentId = NodeId("folder:7"),
            name = "chapter.flac",
        )
        val queue = PlaybackQueue(entries = listOf(QueueEntry(track)), currentIndex = 0)

        val item = queue.toStableMediaItems().single()

        assertEquals(MediaIdentity.encode(track.sourceId, track.id), item.mediaId)
        assertNull(item.localConfiguration)
        assertFalse(item.mediaId.contains("https://"))
    }
}
