package dev.fkr.properpcloud.core.model

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueModelTest {
    private val sourceId = SourceId("test")
    private val root = AudioFolder(sourceId, NodeId("root"), null, "Root")
    private val folder = AudioFolder(sourceId, NodeId("folder"), root.id, "Folder")
    private val nested = AudioFolder(sourceId, NodeId("nested"), folder.id, "Nested")

    @Test
    fun expandingAFolderEntryReplacesItInPlaceAndSkipsAlreadyQueuedEntries() {
        val queue = PlaybackQueue(
            entries = listOf(entry("1.mp3"), QueueEntry.folder(folder), entry("4.mp3")), currentIndex = 1,
        )
        val contents = listOf(entry("1.mp3"), entry("2.mp3"), QueueEntry.folder(folder), QueueEntry.folder(nested))

        val forward = QueueReducer.expandCurrentFolder(queue, contents)
        assertFalse(forward.exhausted)
        assertEquals(listOf("1.mp3", "2.mp3", "Nested", "4.mp3"), forward.queue.entries.map { it.track.name })
        assertEquals("2.mp3", forward.queue.current?.track?.name)

        val backward = QueueReducer.expandCurrentFolder(queue, contents, backward = true)
        assertEquals("Nested", backward.queue.current?.track?.name)
    }

    @Test
    fun emptyFolderEntriesAreDroppedAndReportTheEndOfTheQueue() {
        val trailing = PlaybackQueue(entries = listOf(entry("1.mp3"), QueueEntry.folder(folder)), currentIndex = 1)
        val end = QueueReducer.expandCurrentFolder(trailing, emptyList())
        assertTrue(end.exhausted)
        assertEquals(listOf("1.mp3"), end.queue.entries.map { it.track.name })
        assertEquals(0, end.queue.currentIndex)

        val only = PlaybackQueue(entries = listOf(QueueEntry.folder(folder)), currentIndex = 0)
        val empty = QueueReducer.expandCurrentFolder(only, emptyList())
        assertTrue(empty.exhausted)
        assertEquals(-1, empty.queue.currentIndex)
    }

    @Test
    fun emptyReplacementPreservesExistingQueue() {
        val previous = PlaybackQueue(entries = listOf(entry("1.mp3")), currentIndex = 0)
        assertSame(previous, QueueReducer.apply(previous, QueueOperation.REPLACE, emptyList()))
    }

    @Test
    fun playNextInsertsAfterCurrentAndKeepsSelection() {
        val previous = PlaybackQueue(entries = listOf(entry("1.mp3"), entry("4.mp3")), currentIndex = 0)
        val result = QueueReducer.apply(previous, QueueOperation.PLAY_NEXT, listOf(entry("2.mp3"), entry("3.mp3")))
        assertEquals(listOf("1.mp3", "2.mp3", "3.mp3", "4.mp3"), result.entries.map { it.track.name })
        assertEquals("1.mp3", result.current?.track?.name)
    }

    @Test
    fun stableIdentityDeduplicationPreservesFirstOccurrence() {
        val duplicate = entry("1.mp3")
        val result = QueueReducer.apply(PlaybackQueue(), QueueOperation.REPLACE, listOf(duplicate, duplicate))
        assertEquals(1, result.entries.size)
    }

    @Test
    fun recursiveAssemblerSortsAndTraversesFolders() = runTest {
        val source = FakeAudioSource(
            mapOf(
                root.id to listOf(folder),
                folder.id to listOf(track("10.mp3", folder.id), nested, track("2.mp3", folder.id)),
                nested.id to listOf(track("1.mp3", nested.id)),
            ),
        )
        val result = FolderQueueAssembler(source).build(folder.id, recursive = true)
        assertEquals(listOf("2.mp3", "10.mp3", "1.mp3"), result.entries.map { it.track.name })
        assertEquals(2, result.visitedFolders)
        assertFalse(result.isPartial)
    }

    @Test
    fun assemblerRecursesByDefault() = runTest {
        val source = FakeAudioSource(
            mapOf(
                folder.id to listOf(nested),
                nested.id to listOf(track("nested.mp3", nested.id)),
            ),
        )

        val result = FolderQueueAssembler(source).build(folder.id)

        assertEquals(listOf("nested.mp3"), result.entries.map { it.track.name })
        assertEquals(2, result.visitedFolders)
    }

    @Test
    fun recursiveAssemblerFindsPlayableDescendantsWhenTopLevelHasNoTracks() = runTest {
        val source = FakeAudioSource(
            mapOf(
                folder.id to listOf(nested),
                nested.id to listOf(track("1.mp3", nested.id)),
            ),
        )

        val result = FolderQueueAssembler(source).build(folder.id, recursive = true)

        assertEquals(listOf("1.mp3"), result.entries.map { it.track.name })
        assertEquals(2, result.visitedFolders)
        assertFalse(result.isPartial)
    }

    @Test
    fun assemblerReportsPartialFailureWithoutDiscardingSuccessfulTracks() = runTest {
        val source = FakeAudioSource(mapOf(folder.id to listOf(track("1.mp3", folder.id), nested)), failOn = nested.id)
        val result = FolderQueueAssembler(source).build(folder.id, recursive = true)
        assertEquals(listOf("1.mp3"), result.entries.map { it.track.name })
        assertTrue(result.isPartial)
        assertEquals(nested.id, result.omissions.single().folderId)
    }

    @Test
    fun folderPlanParityWithSeededQueueAndDirectOnly() = runTest {
        val source = FakeAudioSource(mapOf(
            root.id to listOf(folder),
            folder.id to listOf(nested, track("10.mp3", folder.id), track("2.mp3", folder.id)),
            nested.id to listOf(track("1.mp3", nested.id)),
        ))
        val seed = PlaybackQueue(7, listOf(entry("seed-a.mp3"), entry("seed-b.mp3")), 1)
        val result = FolderQueueAssembler(source).build(root.id)
        val play = FolderQueuePlan.apply(seed, QueueOperation.REPLACE, result)
        val append = FolderQueuePlan.apply(seed, QueueOperation.APPEND, result)
        assertEquals(listOf("2.mp3", "10.mp3", "1.mp3"), play.entries.map { it.track.name })
        assertEquals(play.entries, append.entries.drop(seed.entries.size))
        assertEquals(seed.entries, append.entries.take(seed.entries.size))
        assertEquals(seed.currentIndex, append.currentIndex)
        assertEquals(0, play.currentIndex)
        assertSame(seed, FolderQueuePlan.apply(seed, QueueOperation.REPLACE,
            FolderQueueAssembler(source).build(root.id, recursive = false)))
        assertEquals(listOf("2.mp3", "10.mp3"),
            FolderQueueAssembler(source).build(folder.id, recursive = false).entries.map { it.track.name })
        assertSame(append, FolderQueuePlan.apply(append, QueueOperation.APPEND, result))
    }

    @Test
    fun partialAndEmptyScanCannotReplaceOrAppend() = runTest {
        val seed = PlaybackQueue(9, listOf(entry("seed.mp3")), 0)
        val partial = FolderQueueAssembler(FakeAudioSource(
            mapOf(folder.id to listOf(track("1.mp3", folder.id), nested)), failOn = nested.id
        )).build(folder.id)
        val empty = FolderQueueAssembler(FakeAudioSource(emptyMap())).build(folder.id)
        assertTrue(partial.entries.isNotEmpty())
        assertTrue(partial.isPartial)
        for (operation in listOf(QueueOperation.REPLACE, QueueOperation.APPEND)) {
            assertSame(seed, FolderQueuePlan.apply(seed, operation, partial))
            assertSame(seed, FolderQueuePlan.apply(seed, operation, empty))
        }
    }

    @Test
    fun providerCancellationIsNotAnOmissionEvenAtLastFolder() = runTest {
        val delegate = FakeAudioSource(emptyMap())
        val source = object : AudioSource by delegate {
            override suspend fun list(folderId: NodeId): List<MediaNode> {
                throw kotlinx.coroutines.CancellationException("fixture cancellation")
            }
        }
        try {
            FolderQueueAssembler(source).build(root.id)
            throw AssertionError("Cancellation was swallowed")
        } catch (_: kotlinx.coroutines.CancellationException) {
            // Expected: no QueueBuildResult can be applied.
        }
    }

    @Test
    fun traversalLimitAndCyclesAreBounded() = runTest {
        val source = FakeAudioSource(mapOf(root.id to listOf(folder), folder.id to listOf(root, nested)))
        val limited = FolderQueueAssembler(source, maxFolders = 1).build(root.id)
        assertEquals(1, limited.visitedFolders)
        assertTrue(limited.isPartial)
        val complete = FolderQueueAssembler(source).build(root.id)
        assertEquals(3, complete.visitedFolders)
        assertFalse(complete.isPartial)
    }

    @Test
    fun mediaIdentityRoundTripsOpaqueIds() {
        val encoded = MediaIdentity.encode(SourceId("pcloud"), NodeId("pcloud:file:42"))
        assertEquals(SourceId("pcloud") to NodeId("pcloud:file:42"), MediaIdentity.decode(encoded))
    }

    @Test
    fun queueRestorationPreservesSelectedItemWhenEarlierEntryIsMissing() {
        val selected = entry("2.mp3")
        val result = QueueRestoration.repair(listOf(null, selected), storedCurrentIndex = 1)

        assertEquals(listOf("2.mp3"), result.queue.entries.map { it.track.name })
        assertEquals(selected, result.queue.current)
        assertEquals(1, result.omittedCount)
        assertTrue(result.requiresRewrite)
    }

    @Test
    fun playerTimelineCompactionRemovesOnlyProvenUnavailableEntriesAndReindexesSelection() {
        val bad = entry("bad.mp3")
        val good = entry("good.mp3")
        val later = entry("later.mp3")
        val queue = PlaybackQueue(entries = listOf(bad, good, later), currentIndex = 0)
        val goodId = MediaIdentity.encode(good.track.sourceId, good.track.id)
        val laterId = MediaIdentity.encode(later.track.sourceId, later.track.id)

        val reconciled = QueueTimelineReconciliation.reconcile(
            queue = queue,
            timelineMediaIds = listOf(goodId, laterId),
            currentMediaId = goodId,
        )

        assertEquals(listOf("good.mp3", "later.mp3"), reconciled.entries.map { it.track.name })
        assertEquals(0, reconciled.currentIndex)
        assertEquals(good, reconciled.current)
    }

    @Test
    fun emptyOrUnrelatedPlayerTimelineCannotDestructivelyRewriteDurableQueue() {
        val queue = PlaybackQueue(entries = listOf(entry("one.mp3"), entry("two.mp3")), currentIndex = 1)

        assertSame(queue, QueueTimelineReconciliation.reconcile(queue, emptyList(), currentMediaId = null))
        assertSame(
            queue,
            QueueTimelineReconciliation.reconcile(queue, listOf("other\u001ftrack:unknown"), currentMediaId = null),
        )
    }

    @Test
    fun queueRestorationSelectsNearestFollowingItemWhenSelectionIsMissing() {
        val before = entry("1.mp3")
        val after = entry("3.mp3")
        val result = QueueRestoration.repair(listOf(before, null, after), storedCurrentIndex = 1)

        assertEquals(after, result.queue.current)
        assertEquals(1, result.queue.currentIndex)
    }

    @Test
    fun queueRestorationFallsBackToPreviousItemAtEnd() {
        val before = entry("1.mp3")
        val result = QueueRestoration.repair(listOf(before, null), storedCurrentIndex = 1)

        assertEquals(before, result.queue.current)
        assertEquals(0, result.queue.currentIndex)
    }

    @Test
    fun queueRestorationClearsFullyUnavailableQueue() {
        val result = QueueRestoration.repair(listOf(null, null), storedCurrentIndex = 1)

        assertTrue(result.queue.entries.isEmpty())
        assertEquals(-1, result.queue.currentIndex)
        assertEquals(2, result.omittedCount)
        assertTrue(result.requiresRewrite)
    }

    private fun entry(name: String): QueueEntry = QueueEntry(track(name, folder.id))

    private fun track(name: String, parentId: NodeId): AudioTrack = AudioTrack(
        sourceId = sourceId,
        id = NodeId("track:$name"),
        parentId = parentId,
        name = name,
    )

    private class FakeAudioSource(
        private val children: Map<NodeId, List<MediaNode>>,
        private val failOn: NodeId? = null,
    ) : AudioSource {
        override val id = SourceId("test")
        override val root = AudioFolder(id, NodeId("root"), null, "Root")

        override suspend fun list(folderId: NodeId): List<MediaNode> {
            if (folderId == failOn) error("fixture failure")
            return children[folderId].orEmpty()
        }

        override suspend fun load(nodeId: NodeId): MediaNode =
            (sequenceOf(root) + children.values.asSequence().flatten()).first { it.id == nodeId }

        override suspend fun resolveStream(trackId: NodeId) = StreamHandle("https://example.invalid/$trackId")
        override suspend fun inspect(nodeId: NodeId) = NodeInspection(mapOf("id" to nodeId.value))
    }
}
