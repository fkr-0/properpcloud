package dev.fkr.properpcloud.core.model

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

enum class QueueOperation {
    REPLACE,
    PLAY_NEXT,
    APPEND,
}

data class QueueRestorationResult(
    val queue: PlaybackQueue,
    val omittedCount: Int,
    val requiresRewrite: Boolean,
)

object QueueRestoration {
    /**
     * Repairs a persisted queue without shifting the selected stable item when an
     * earlier entry is unavailable. Null entries retain their original positions so
     * the selected item can be mapped into the compacted queue deterministically.
     */
    fun repair(
        restoredEntries: List<QueueEntry?>,
        storedCurrentIndex: Int,
        generation: Long = 1,
    ): QueueRestorationResult {
        val surviving = restoredEntries.mapIndexedNotNull { originalIndex, entry ->
            entry?.let { originalIndex to it }
        }
        val omittedCount = restoredEntries.size - surviving.size
        if (surviving.isEmpty()) {
            val empty = PlaybackQueue(generation = generation)
            return QueueRestorationResult(
                queue = empty,
                omittedCount = omittedCount,
                requiresRewrite = omittedCount > 0 || storedCurrentIndex != -1,
            )
        }

        val selectedOriginalIndex = when {
            storedCurrentIndex < 0 -> null
            restoredEntries.getOrNull(storedCurrentIndex) != null -> storedCurrentIndex
            else -> surviving.firstOrNull { (originalIndex, _) -> originalIndex > storedCurrentIndex }?.first
                ?: surviving.last().first
        }
        val repairedCurrentIndex = selectedOriginalIndex?.let { selected ->
            surviving.indexOfFirst { (originalIndex, _) -> originalIndex == selected }
        } ?: -1
        val queue = PlaybackQueue(
            generation = generation,
            entries = surviving.map { it.second },
            currentIndex = repairedCurrentIndex,
        )
        return QueueRestorationResult(
            queue = queue,
            omittedCount = omittedCount,
            requiresRewrite = omittedCount > 0 || storedCurrentIndex != repairedCurrentIndex,
        )
    }
}

object QueueTimelineReconciliation {
    /**
     * Align the durable/application queue with the platform-player timeline by stable media ID.
     * An empty or unrelated timeline is not authoritative: this prevents a controller reconnect
     * or a failed replacement from deleting a queue before the requested timeline is installed.
     */
    fun reconcile(
        queue: PlaybackQueue,
        timelineMediaIds: List<String>,
        currentMediaId: String?,
    ): PlaybackQueue {
        if (timelineMediaIds.isEmpty() || queue.entries.isEmpty()) return select(queue, currentMediaId)
        val entriesByMediaId = queue.entries.associateBy { entry ->
            MediaIdentity.encode(entry.track.sourceId, entry.track.id)
        }
        val alignedEntries = timelineMediaIds.map { mediaId -> entriesByMediaId[mediaId] ?: return queue }
        val selectedMediaId = currentMediaId ?: queue.current?.let { entry ->
            MediaIdentity.encode(entry.track.sourceId, entry.track.id)
        }
        val alignedIndex = selectedMediaId
            ?.let(timelineMediaIds::indexOf)
            ?.takeIf { it >= 0 }
            ?: -1
        return queue.copy(entries = alignedEntries, currentIndex = alignedIndex)
    }

    private fun select(queue: PlaybackQueue, currentMediaId: String?): PlaybackQueue {
        if (currentMediaId == null) return queue
        val index = queue.entries.indexOfFirst { entry ->
            MediaIdentity.encode(entry.track.sourceId, entry.track.id) == currentMediaId
        }
        return if (index >= 0 && index != queue.currentIndex) queue.copy(currentIndex = index) else queue
    }
}

enum class DuplicatePolicy {
    PRESERVE,
    COLLAPSE_STABLE_ID,
}

data class QueueEntry(
    val track: AudioTrack,
    val originFolderId: NodeId = track.parentId,
    /**
     * A queued folder that is not listed yet. [track] then only carries the folder's identity and
     * name: it is never playable and must be expanded before it can become the loaded item.
     */
    val isFolder: Boolean = false,
) {
    companion object {
        fun folder(folder: AudioFolder): QueueEntry {
            val parentId = folder.parentId ?: folder.id
            return QueueEntry(AudioTrack(folder.sourceId, folder.id, parentId, folder.name), parentId, isFolder = true)
        }
    }
}

data class PlaybackQueue(
    val generation: Long = 0,
    val entries: List<QueueEntry> = emptyList(),
    val currentIndex: Int = -1,
) {
    val current: QueueEntry?
        get() = entries.getOrNull(currentIndex)

    init {
        require(currentIndex in -1 until entries.size || (entries.isEmpty() && currentIndex == -1)) {
            "current index is outside queue"
        }
    }
}

data class ExpandedFolder(
    val queue: PlaybackQueue,
    val exhausted: Boolean,
)

data class QueueOmission(
    val folderId: NodeId,
    val reason: String,
)

data class QueueBuildResult(
    val entries: List<QueueEntry>,
    val visitedFolders: Int,
    val omissions: List<QueueOmission>,
) {
    val isPartial: Boolean
        get() = omissions.isNotEmpty()
}

object QueueReducer {
    fun apply(
        previous: PlaybackQueue,
        operation: QueueOperation,
        incoming: List<QueueEntry>,
        duplicatePolicy: DuplicatePolicy = DuplicatePolicy.COLLAPSE_STABLE_ID,
    ): PlaybackQueue {
        if (incoming.isEmpty()) return previous

        val normalized = deduplicate(incoming, duplicatePolicy)
        val nextEntries = when (operation) {
            QueueOperation.REPLACE -> normalized
            QueueOperation.APPEND -> deduplicate(previous.entries + normalized, duplicatePolicy)
            QueueOperation.PLAY_NEXT -> {
                val insertion = (previous.currentIndex + 1).coerceIn(0, previous.entries.size)
                deduplicate(
                    previous.entries.take(insertion) + normalized + previous.entries.drop(insertion),
                    duplicatePolicy,
                )
            }
        }
        val nextIndex = when (operation) {
            QueueOperation.REPLACE -> 0
            QueueOperation.APPEND -> if (previous.currentIndex >= 0) previous.currentIndex else 0
            QueueOperation.PLAY_NEXT -> if (previous.currentIndex >= 0) previous.currentIndex else 0
        }
        return PlaybackQueue(
            generation = previous.generation + 1,
            entries = nextEntries,
            currentIndex = nextIndex.coerceAtMost(nextEntries.lastIndex),
        )
    }

    /**
     * Replaces the current folder entry with its direct contents. Entries already queued elsewhere
     * are not repeated, so folders that lead back to each other run out instead of looping.
     * Going [backward] selects the last inserted entry (or the one before an empty folder).
     * [ExpandedFolder.exhausted] reports that nothing follows in the direction of travel.
     */
    fun expandCurrentFolder(
        previous: PlaybackQueue,
        contents: List<QueueEntry>,
        backward: Boolean = false,
    ): ExpandedFolder {
        val index = previous.currentIndex
        if (previous.current?.isFolder != true) return ExpandedFolder(previous, exhausted = false)
        val seen = previous.entries.mapTo(mutableSetOf()) { it.track.sourceId to it.track.id }
        val added = contents.filter { seen.add(it.track.sourceId to it.track.id) }
        val entries = previous.entries.take(index) + added + previous.entries.drop(index + 1)
        val target = when {
            !backward -> index
            added.isEmpty() -> index - 1
            else -> index + added.lastIndex
        }
        return ExpandedFolder(
            PlaybackQueue(previous.generation + 1, entries, target.coerceIn(-1, entries.lastIndex)),
            exhausted = target !in entries.indices,
        )
    }

    fun remove(previous: PlaybackQueue, index: Int): PlaybackQueue {
        if (index !in previous.entries.indices) return previous
        val nextEntries = previous.entries.toMutableList().also { it.removeAt(index) }
        val nextIndex = when {
            nextEntries.isEmpty() -> -1
            index < previous.currentIndex -> previous.currentIndex - 1
            previous.currentIndex > nextEntries.lastIndex -> nextEntries.lastIndex
            else -> previous.currentIndex
        }
        return PlaybackQueue(previous.generation + 1, nextEntries, nextIndex)
    }

    fun move(previous: PlaybackQueue, from: Int, to: Int): PlaybackQueue {
        if (from !in previous.entries.indices || to !in previous.entries.indices || from == to) return previous
        val nextEntries = previous.entries.toMutableList()
        val moved = nextEntries.removeAt(from)
        nextEntries.add(to, moved)
        val current = previous.current
        val nextIndex = current?.let(nextEntries::indexOf) ?: -1
        return PlaybackQueue(previous.generation + 1, nextEntries, nextIndex)
    }

    fun select(previous: PlaybackQueue, index: Int): PlaybackQueue =
        if (index in previous.entries.indices) previous.copy(generation = previous.generation + 1, currentIndex = index)
        else previous

    private fun deduplicate(entries: List<QueueEntry>, policy: DuplicatePolicy): List<QueueEntry> {
        if (policy == DuplicatePolicy.PRESERVE) return entries
        val seen = mutableSetOf<Pair<SourceId, NodeId>>()
        return entries.filter { seen.add(it.track.sourceId to it.track.id) }
    }
}

/**
 * One fail-closed planning boundary for both clients. Partial discoveries remain
 * available for diagnostics but require a separate explicit acceptance command.
 * Keep the existing stable-ID policy, including deduplication against the queue.
 */
object FolderQueuePlan {
    fun apply(previous: PlaybackQueue, operation: QueueOperation, result: QueueBuildResult): PlaybackQueue {
        if (result.isPartial || result.entries.isEmpty()) return previous
        if (operation != QueueOperation.APPEND) return QueueReducer.apply(previous, operation, result.entries)
        val seen = previous.entries.mapTo(mutableSetOf()) { it.track.sourceId to it.track.id }
        val added = result.entries.filter { seen.add(it.track.sourceId to it.track.id) }
        if (added.isEmpty()) return previous
        return previous.copy(
            generation = previous.generation + 1,
            entries = previous.entries + added,
            currentIndex = if (previous.entries.isEmpty()) 0 else previous.currentIndex,
        )
    }
}

class FolderQueueAssembler(
    private val source: AudioSource,
    private val sortPolicy: TrackSortPolicy = TrackSortPolicy(),
    private val maxFolders: Int = 10_000,
) {
    /**
     * [keepSubfolders] queues each direct subfolder as a folder entry (after the tracks) instead of
     * listing it now; it only applies to a non-recursive build.
     */
    suspend fun build(folderId: NodeId, recursive: Boolean = true, keepSubfolders: Boolean = false): QueueBuildResult {
        val pending = ArrayDeque<NodeId>().apply { add(folderId) }
        val visited = linkedSetOf<NodeId>()
        val tracks = mutableListOf<QueueEntry>()
        val omissions = mutableListOf<QueueOmission>()

        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val current = pending.removeFirst()
            if (current in visited) continue
            if (visited.size >= maxFolders) {
                omissions += QueueOmission(current, "folder limit exceeded")
                break
            }
            visited.add(current)

            val children = try {
                source.list(current)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                omissions += QueueOmission(current, error::class.simpleName ?: "listing failed")
                continue
            }
            currentCoroutineContext().ensureActive()
            if (children.any { it.sourceId != source.id }) {
                omissions += QueueOmission(current, "source identity mismatch")
                continue
            }
            val sorted = FolderQueueBuilder.sortNodes(children, sortPolicy)
            tracks += sorted.filterIsInstance<AudioTrack>().map { QueueEntry(it, current) }
            if (recursive) {
                sorted.filterIsInstance<AudioFolder>().forEach { pending.addLast(it.id) }
            } else if (keepSubfolders) {
                tracks += sorted.filterIsInstance<AudioFolder>().map(QueueEntry::folder)
            }
        }

        currentCoroutineContext().ensureActive()
        val seenTracks = mutableSetOf<Pair<SourceId, NodeId>>()
        return QueueBuildResult(
            entries = tracks.filter { seenTracks.add(it.track.sourceId to it.track.id) },
            visitedFolders = visited.size,
            omissions = omissions,
        )
    }
}

object MediaIdentity {
    private const val separator = "\u001f"

    fun encode(sourceId: SourceId, nodeId: NodeId): String = sourceId.value + separator + nodeId.value

    fun decode(value: String): Pair<SourceId, NodeId> {
        val parts = value.split(separator, limit = 2)
        require(parts.size == 2) { "invalid media identity" }
        return SourceId(parts[0]) to NodeId(parts[1])
    }
}
