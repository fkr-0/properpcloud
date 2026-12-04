package dev.fkr.properpcloud.app.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.fkr.properpcloud.core.model.MediaFormatRegistry
import dev.fkr.properpcloud.core.model.MediaIdentity
import dev.fkr.properpcloud.core.model.MAX_PLAYBACK_SPEED
import dev.fkr.properpcloud.core.model.MIN_PLAYBACK_SPEED
import dev.fkr.properpcloud.core.model.PlaybackFailureRecovery
import dev.fkr.properpcloud.core.model.PlaybackQueue
import dev.fkr.properpcloud.core.model.PlaybackRecoveryPolicy
import dev.fkr.properpcloud.core.model.PlayerRepeatMode
import dev.fkr.properpcloud.core.model.QueueTimelineReconciliation
import dev.fkr.properpcloud.core.model.SignedLinkRetryGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val connected: Boolean = false,
    val mediaId: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val isPlaying: Boolean = false,
    val positionMillis: Long = 0,
    val durationMillis: Long = 0,
    val playbackSpeed: Float = 1f,
    val volume: Float = 1f,
    val shuffle: Boolean = false,
    val repeatMode: PlayerRepeatMode = PlayerRepeatMode.OFF,
    val playbackState: Int = Player.STATE_IDLE,
    val timelineMediaIds: List<String> = emptyList(),
    val error: String? = null,
)

interface PlaybackController : AutoCloseable {
    val state: StateFlow<PlaybackUiState>
    fun setQueue(queue: PlaybackQueue, play: Boolean, startPositionMillis: Long = 0)
    fun clearQueue()
    fun select(index: Int, play: Boolean = true)
    fun pause()
    fun playPause()
    fun skipNext()
    fun skipPrevious()
    fun seekTo(positionMillis: Long)
    fun seekBy(deltaMillis: Long)
    fun setPlaybackSpeed(speed: Float)
    fun setVolume(volume: Float)
    fun setShuffle(enabled: Boolean)
    fun setRepeatMode(mode: PlayerRepeatMode)
}

internal fun isRetriablePlaybackFailure(errorCode: Int, responseCode: Int?): Boolean = when {
    responseCode != null ->
        PlaybackRecoveryPolicy.forHttpStatus(responseCode) == PlaybackFailureRecovery.REFRESH_STREAM_LOCATION
    errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> true
    errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> true
    else -> false
}

internal fun shouldPrepareAfterManualSeek(playbackState: Int, hasPlayerError: Boolean): Boolean =
    hasPlayerError || playbackState == Player.STATE_IDLE

@UnstableApi
internal fun playbackErrorUserMessage(error: PlaybackException): String =
    playbackErrorUserMessage(error.errorCode, error.findHttpResponseCode(), error.errorCodeName)

internal fun playbackErrorUserMessage(
    errorCode: Int,
    responseCode: Int?,
    errorCodeName: String,
): String = when {
    errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
        "Playback was interrupted by a network problem. Reconnect and press play to retry."
    errorCode == PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
        "Playback cannot access this media. Check the source permission and reconnect."
    errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND || responseCode == 404 ->
        "This media item is no longer available at its source."
    responseCode == 416 || errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ->
        "The playback position is outside the available stream range. Restart from the beginning or seek to an earlier position."
    responseCode == 401 || responseCode == 403 ->
        "Playback access expired or was denied. Reconnect and press play to retry."
    errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
        "This device may not have a compatible audio decoder for this format. Try another format or a device with a supported codec."
    errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
        errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
        errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
        errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
        errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
        errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ->
        "This media file could not be decoded. It may be corrupt or unsupported."
    else -> "Playback failed ($errorCodeName)."
}

internal const val PLAYBACK_CONTROLLER_CONNECTION_FAILURE_MESSAGE =
    "Playback could not connect to the player service. Reopen the player and try again."

internal fun PlaybackUiState.withPlaybackControllerConnectionFailure(): PlaybackUiState = copy(
    connected = false,
    isPlaying = false,
    error = PLAYBACK_CONTROLLER_CONNECTION_FAILURE_MESSAGE,
)

internal interface PlaybackQueueCommandTarget {
    fun stop()
    fun clearMediaItems()
    fun setMediaItems(items: List<MediaItem>, startIndex: Int, startPositionMillis: Long)
    fun prepare()
    fun play()
}

/**
 * Coalesces queue commands until the asynchronous MediaController is available.
 * Only the latest durable queue/clear snapshot is retained; obsolete intermediate
 * queue replacements are never replayed.
 */
internal class PendingPlaybackQueueHandoff {
    private sealed interface Command {
        fun applyTo(target: PlaybackQueueCommandTarget)

        data class Replace(
            val items: List<MediaItem>,
            val startIndex: Int,
            val startPositionMillis: Long,
            val play: Boolean,
        ) : Command {
            override fun applyTo(target: PlaybackQueueCommandTarget) {
                target.stop()
                target.clearMediaItems()
                target.setMediaItems(items, startIndex, startPositionMillis)
                target.prepare()
                if (play) target.play()
            }
        }

        object Clear : Command {
            override fun applyTo(target: PlaybackQueueCommandTarget) {
                target.stop()
                target.clearMediaItems()
            }
        }
    }

    private var target: PlaybackQueueCommandTarget? = null
    private var pending: Command? = null
    private var failed = false

    val isConnected: Boolean
        get() = target != null

    val isFailed: Boolean
        get() = failed

    fun setQueue(queue: PlaybackQueue, play: Boolean, startPositionMillis: Long) {
        val items = queue.toStableMediaItems()
        if (items.isEmpty()) {
            clear()
            return
        }
        submit(
            Command.Replace(
                items = items,
                startIndex = queue.currentIndex.coerceIn(items.indices),
                startPositionMillis = startPositionMillis.coerceAtLeast(0),
                play = play,
            ),
        )
    }

    fun clear() = submit(Command.Clear)

    fun select(index: Int, play: Boolean): Boolean {
        val current = pending as? Command.Replace ?: return false
        if (index !in current.items.indices) return false
        pending = current.copy(startIndex = index, startPositionMillis = 0, play = play)
        return true
    }

    fun pausePending() {
        val current = pending as? Command.Replace ?: return
        pending = current.copy(play = false)
    }

    fun bind(target: PlaybackQueueCommandTarget) {
        if (failed) return
        this.target = target
        pending?.applyTo(target)
        pending = null
    }

    fun fail() {
        failed = true
        pending = null
        target = null
    }

    private fun submit(command: Command) {
        if (failed) return
        val connectedTarget = target
        if (connectedTarget == null) {
            pending = command
        } else {
            command.applyTo(connectedTarget)
        }
    }
}

private class MediaControllerQueueCommandTarget(
    private val controller: MediaController,
) : PlaybackQueueCommandTarget {
    override fun stop() = controller.stop()
    override fun clearMediaItems() = controller.clearMediaItems()
    override fun setMediaItems(items: List<MediaItem>, startIndex: Int, startPositionMillis: Long) =
        controller.setMediaItems(items, startIndex, startPositionMillis)
    override fun prepare() = controller.prepare()
    override fun play() = controller.play()
}

@UnstableApi
class PlaybackConnection(context: Context) : PlaybackController, Player.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queueHandoff = PendingPlaybackQueueHandoff()
    private val controllerFuture = MediaController.Builder(
        context.applicationContext,
        SessionToken(context.applicationContext, ComponentName(context, PlaybackService::class.java)),
    ).buildAsync()
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var lastQueue: PlaybackQueue = PlaybackQueue()
    private var explicitRecoveryEligible = false
    private val explicitRecoveryGate = SignedLinkRetryGate(retryCooldownMillis = EXPLICIT_RECOVERY_COOLDOWN_MILLIS)
    private val _state = MutableStateFlow(PlaybackUiState())
    override val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    init {
        controllerFuture.addListener(
            {
                runCatching { controllerFuture.get() }
                    .onSuccess {
                        controller = it
                        it.addListener(this)
                        queueHandoff.bind(MediaControllerQueueCommandTarget(it))
                        updateState(it)
                        startProgressTicker()
                    }
                    .onFailure {
                        queueHandoff.fail()
                        _state.value = _state.value.withPlaybackControllerConnectionFailure()
                    }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    override fun clearQueue() {
        lastQueue = PlaybackQueue(generation = lastQueue.generation + 1)
        queueHandoff.clear()
    }

    override fun setQueue(queue: PlaybackQueue, play: Boolean, startPositionMillis: Long) {
        lastQueue = queue
        if (queue.entries.isEmpty()) {
            clearQueue()
            return
        }
        // Keep the latest durable queue command until buildAsync() has bound the controller.
        queueHandoff.setQueue(queue, play, startPositionMillis)
    }

    override fun select(index: Int, play: Boolean) {
        if (!queueHandoff.isConnected) {
            if (index in lastQueue.entries.indices) {
                lastQueue = lastQueue.copy(currentIndex = index)
                if (!queueHandoff.select(index, play) && !queueHandoff.isFailed) {
                    queueHandoff.setQueue(lastQueue, play, startPositionMillis = 0)
                }
            }
            return
        }
        withController { player ->
            if (index in lastQueue.entries.indices) {
                val selectedMediaId = lastQueue.entries[index].let { entry ->
                    MediaIdentity.encode(entry.track.sourceId, entry.track.id)
                }
                val playerIndex = (0 until player.mediaItemCount)
                    .firstOrNull { candidate -> player.getMediaItemAt(candidate).mediaId == selectedMediaId }
                if (playerIndex == null) {
                    lastQueue = lastQueue.copy(currentIndex = index)
                    reinstallStableQueue(player, lastQueue, index, startPositionMillis = 0, play = play)
                    return@withController
                }
                val needsPrepare = shouldPrepareAfterManualSeek(player.playbackState, player.playerError != null)
                lastQueue = lastQueue.copy(currentIndex = index)
                player.seekToDefaultPosition(playerIndex)
                if (needsPrepare) player.prepare()
                if (play) player.play()
            }
        }
    }

    override fun pause() {
        if (!queueHandoff.isConnected) {
            queueHandoff.pausePending()
            return
        }
        withController { it.pause() }
    }

    override fun playPause() = withController { player ->
        if (player.isPlaying) {
            player.pause()
        } else if (player.mediaItemCount == 0 && lastQueue.entries.isNotEmpty()) {
            val index = lastQueue.currentIndex.takeIf { it in lastQueue.entries.indices } ?: 0
            reinstallStableQueue(player, lastQueue, index, _state.value.positionMillis, play = true)
        } else if (player.playerError != null && explicitRecoveryEligible) {
            recoverAndPlay(player)
        } else if (player.playerError != null) {
            updateState(player)
        } else {
            player.play()
        }
    }
    override fun skipNext() = withController { player ->
        if (player.hasNextMediaItem()) {
            val needsPrepare = shouldPrepareAfterManualSeek(player.playbackState, player.playerError != null)
            player.seekToNextMediaItem()
            if (needsPrepare) player.prepare()
        }
    }
    override fun skipPrevious() = withController { player ->
        if (player.hasPreviousMediaItem()) {
            val needsPrepare = shouldPrepareAfterManualSeek(player.playbackState, player.playerError != null)
            player.seekToPreviousMediaItem()
            if (needsPrepare) player.prepare()
        }
    }
    override fun seekTo(positionMillis: Long) = withController { it.seekTo(positionMillis.coerceAtLeast(0)) }
    override fun seekBy(deltaMillis: Long) = withController { it.seekTo((it.currentPosition + deltaMillis).coerceAtLeast(0)) }
    override fun setPlaybackSpeed(speed: Float) = withController { player ->
        player.setPlaybackSpeed(speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED))
    }
    override fun setVolume(volume: Float) = withController { player ->
        player.volume = volume.coerceIn(0f, 1f)
    }
    override fun setShuffle(enabled: Boolean) = withController { player ->
        player.shuffleModeEnabled = enabled
    }
    override fun setRepeatMode(mode: PlayerRepeatMode) = withController { player ->
        player.repeatMode = when (mode) {
            PlayerRepeatMode.OFF -> Player.REPEAT_MODE_OFF
            PlayerRepeatMode.ONE -> Player.REPEAT_MODE_ONE
            PlayerRepeatMode.ALL -> Player.REPEAT_MODE_ALL
        }
    }

    override fun onEvents(player: Player, events: Player.Events) = updateState(player)

    override fun onPlayerError(error: PlaybackException) {
        explicitRecoveryEligible = isRetriablePlaybackFailure(error.errorCode, error.findHttpResponseCode())
        _state.value = _state.value.copy(error = playbackErrorUserMessage(error))
    }

    private fun withController(action: (MediaController) -> Unit) {
        controller?.let(action)
    }

    private fun recoverAndPlay(player: MediaController) {
        val mediaId = player.currentMediaItem?.mediaId ?: _state.value.mediaId ?: return
        if (!explicitRecoveryGate.acquire(mediaId, System.currentTimeMillis())) return
        val mediaItems = lastQueue.toStableMediaItems()
        if (mediaItems.isEmpty()) return
        val index = lastQueue.entries.indexOfFirst { entry ->
            MediaIdentity.encode(entry.track.sourceId, entry.track.id) == mediaId
        }.takeIf { it >= 0 } ?: lastQueue.currentIndex.coerceIn(0, mediaItems.lastIndex)
        val position = _state.value.positionMillis.coerceAtLeast(0)
        lastQueue = lastQueue.copy(currentIndex = index)
        player.setMediaItems(mediaItems, index, position)
        player.prepare()
        player.play()
    }

    private fun reinstallStableQueue(
        player: MediaController,
        queue: PlaybackQueue,
        index: Int,
        startPositionMillis: Long,
        play: Boolean,
    ) {
        val mediaItems = queue.toStableMediaItems()
        if (mediaItems.isEmpty()) return
        player.stop()
        player.clearMediaItems()
        player.setMediaItems(mediaItems, index.coerceIn(mediaItems.indices), startPositionMillis.coerceAtLeast(0))
        player.prepare()
        if (play) player.play()
    }

    private fun updateState(player: Player) {
        if (player.playerError == null) explicitRecoveryEligible = false
        val metadata = player.currentMediaItem?.mediaMetadata
        val timelineMediaIds = (0 until player.mediaItemCount).map { index -> player.getMediaItemAt(index).mediaId }
        lastQueue = QueueTimelineReconciliation.reconcile(lastQueue, timelineMediaIds, player.currentMediaItem?.mediaId)
        _state.value = PlaybackUiState(
            connected = true,
            mediaId = player.currentMediaItem?.mediaId,
            title = metadata?.title?.toString().orEmpty(),
            subtitle = metadata?.subtitle?.toString().orEmpty(),
            isPlaying = player.isPlaying,
            positionMillis = player.currentPosition.coerceAtLeast(0),
            durationMillis = player.duration.takeIf { it > 0 } ?: 0,
            playbackSpeed = player.playbackParameters.speed,
            volume = player.volume,
            shuffle = player.shuffleModeEnabled,
            repeatMode = when (player.repeatMode) {
                Player.REPEAT_MODE_ONE -> PlayerRepeatMode.ONE
                Player.REPEAT_MODE_ALL -> PlayerRepeatMode.ALL
                else -> PlayerRepeatMode.OFF
            },
            playbackState = player.playbackState,
            timelineMediaIds = timelineMediaIds,
            error = player.playerError?.let(::playbackErrorUserMessage),
        )
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                controller?.let(::updateState)
                delay(1_000)
            }
        }
    }

    override fun close() {
        progressJob?.cancel()
        controller?.removeListener(this)
        controller = null
        MediaController.releaseFuture(controllerFuture)
        scope.cancel()
    }

    private companion object {
        const val EXPLICIT_RECOVERY_COOLDOWN_MILLIS = 5_000L
    }
}

internal const val PLAYBACK_MIME_TYPE_EXTRA = "dev.fkr.properpcloud.playback.MIME_TYPE"

internal fun PlaybackQueue.toStableMediaItems(): List<MediaItem> = entries.map { entry ->
    val mimeType = MediaFormatRegistry.classify(entry.track.name, entry.track.contentType).playbackMimeType
    val metadata = MediaMetadata.Builder()
        .setTitle(entry.track.taggedTitle ?: entry.track.filenameStem)
        .setSubtitle(entry.track.name)
        .apply {
            mimeType?.let { hint ->
                setExtras(Bundle().apply { putString(PLAYBACK_MIME_TYPE_EXTRA, hint) })
            }
        }
        .build()

    MediaItem.Builder()
        .setMediaId(MediaIdentity.encode(entry.track.sourceId, entry.track.id))
        .setMediaMetadata(metadata)
        .build()
}
