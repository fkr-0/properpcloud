package dev.fkr.properpcloud.core.model

import org.junit.Assert.*
import org.junit.Test

class PlaybackMediaManifestTest {
    private val item = PlaybackMediaItemId(SourceId("pcloud"), NodeId("file:9"))
    private fun stream(key: String, kind: PlaybackStreamKind = PlaybackStreamKind.AUDIO) =
        PlaybackMediaStream(PlaybackStreamKey(key), kind)

    private inline fun invalid(block: () -> Unit) {
        try { block(); fail("expected IllegalArgumentException") }
        catch (_: IllegalArgumentException) { }
    }

    @Test fun multiAudioTextAndIndependentObservations() {
        val manifest = PlaybackMediaManifest(item, streams = listOf(
            stream("audio-en").copy(language = "en", label = "English", isDefault = true,
                observation = PlaybackStreamObservation(PlaybackSupport.SUPPORTED, PlaybackSelection.UNSELECTED)),
            stream("audio-de").copy(language = "de", label = "Deutsch",
                observation = PlaybackStreamObservation(PlaybackSupport.UNSUPPORTED, PlaybackSelection.SELECTED)),
            stream("sub").copy(kind = PlaybackStreamKind.TEXT, language = null, isForced = true),
            stream("unknown").copy(kind = PlaybackStreamKind.UNKNOWN),
        ))
        assertEquals(4, manifest.streams.size)
        assertEquals(PlaybackSelection.SELECTED, manifest.streams[1].observation.selection)
        assertEquals(PlaybackSupport.UNSUPPORTED, manifest.streams[1].observation.support)
        assertNull(manifest.streams[2].language)
        assertNull(manifest.streams[3].codecHint)
    }

    @Test fun missingFieldsAndEmptyChaptersAreValid() {
        val manifest = PlaybackMediaManifest(item)
        assertNull(manifest.durationMillis)
        assertTrue(manifest.tags.isEmpty())
        assertTrue(manifest.streams.isEmpty())
        assertTrue(manifest.chapters.isEmpty())
    }

    @Test fun rejectsDuplicateKeysAndBadTimes() {
        invalid { PlaybackStreamKey(" ") }
        invalid { PlaybackMediaManifest(item, streams = listOf(stream("x"), stream("x"))) }
        invalid { PlaybackMediaManifest(item, durationMillis = -1) }
        invalid { PlaybackContainerChapter(0, -1) }
        invalid { PlaybackContainerChapter(0, Long.MAX_VALUE, durationMillis = 1) }
        invalid { PlaybackMediaManifest(item, durationMillis = 10, chapters = listOf(PlaybackContainerChapter(0, 11))) }
    }

    @Test fun chaptersRequireContiguousIndicesStrictOrderAndNonOverlap() {
        val chapters = listOf(PlaybackContainerChapter(0, 0, "Intro", 500),
            PlaybackContainerChapter(1, 500, "Main", 500))
        assertEquals(chapters, PlaybackMediaManifest(item, durationMillis = 1000, chapters = chapters).chapters)
        invalid { PlaybackMediaManifest(item, chapters = listOf(PlaybackContainerChapter(1, 0))) }
        invalid { PlaybackMediaManifest(item, chapters = listOf(PlaybackContainerChapter(0, 0), PlaybackContainerChapter(1, 0))) }
        invalid { PlaybackMediaManifest(item, chapters = listOf(PlaybackContainerChapter(0, 0, durationMillis = 501), PlaybackContainerChapter(1, 500))) }
        invalid { PlaybackMediaManifest(item, durationMillis = 1000, chapters = listOf(PlaybackContainerChapter(0, 900, durationMillis = 101))) }
    }

    @Test fun containerChapterIsNotAudiobookFolderNodeIdentity() {
        val book = AudiobookBookId(item.sourceId, NodeId("book:1"))
        val folderChapterNode = NodeId("chapter-file:1")
        val embedded = PlaybackContainerChapter(0, 0)
        assertEquals(NodeId("book:1"), book.bookNodeId)
        assertEquals(NodeId("chapter-file:1"), folderChapterNode)
        assertEquals(0, embedded.index)
        assertEquals(NodeId("file:9"), item.nodeId)
    }
}
