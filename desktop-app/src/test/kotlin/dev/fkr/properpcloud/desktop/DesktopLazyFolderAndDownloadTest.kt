package dev.fkr.properpcloud.desktop

import dev.fkr.properpcloud.core.model.AudioFolder
import dev.fkr.properpcloud.core.model.AudioSource
import dev.fkr.properpcloud.core.model.AudioTrack
import dev.fkr.properpcloud.core.model.MediaNode
import dev.fkr.properpcloud.core.model.NodeId
import dev.fkr.properpcloud.core.model.NodeInspection
import dev.fkr.properpcloud.core.model.QueueOperation
import dev.fkr.properpcloud.core.model.SourceId
import dev.fkr.properpcloud.core.model.StreamHandle
import dev.fkr.properpcloud.desktop.platform.XdgPaths
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.nio.file.Files

/** An in-memory tree: folder names end in "/", everything else is a track. */
private class TreeSource(private val tree: Map<String, List<String>>) : AudioSource {
    override val id = SourceId("tree")
    override val root = AudioFolder(id, NodeId("/"), null, "Tree")
    val listed = mutableListOf<String>()

    private fun node(parent: String, name: String): MediaNode = if (name.endsWith("/")) {
        AudioFolder(id, NodeId(parent + name), NodeId(parent), name.removeSuffix("/"))
    } else {
        AudioTrack(id, NodeId(parent + name), NodeId(parent), name)
    }

    override suspend fun list(folderId: NodeId): List<MediaNode> {
        synchronized(listed) { listed += folderId.value }
        return tree[folderId.value].orEmpty().map { node(folderId.value, it) }
    }

    override suspend fun load(nodeId: NodeId): MediaNode {
        if (nodeId == root.id) return root
        val path = nodeId.value
        val parent = path.removeSuffix("/").substringBeforeLast('/') + "/"
        return node(parent, path.removePrefix(parent))
    }

    override suspend fun resolveStream(trackId: NodeId) = StreamHandle("file://${trackId.value}")
    override suspend fun inspect(nodeId: NodeId) = NodeInspection(emptyMap())
}

class DesktopLazyFolderAndDownloadTest {
    @get:Rule val temporary = TemporaryFolder()

    private val tree = mapOf(
        "/" to listOf("album/"),
        "/album/" to listOf("empty/", "more/", "a.wav"),
        "/album/more/" to listOf("deeper/", "b.wav"),
        "/album/more/deeper/" to listOf("c.wav"),
    )

    private fun controller(source: AudioSource, paths: XdgPaths): DesktopController {
        val fake = temporary.root.toPath().resolve("fake-mpv")
        if (!Files.exists(fake)) {
            requireNotNull(javaClass.getResourceAsStream("/dev/fkr/properpcloud/desktop/playback/fake-mpv.py")).use {
                Files.copy(it, fake)
            }
            check(fake.toFile().setExecutable(true))
        }
        return DesktopController(paths = paths, initialSourceFactory = { source }, mpvExecutable = fake.toString())
    }

    private fun DesktopController.names() = state.value.queue.entries.map { it.track.name }

    private suspend fun DesktopController.awaitCurrent(name: String) = withTimeout(10_000) {
        state.first { it.queue.current?.track?.name == name && !it.playbackLoading }
    }

    @Test
    fun subfoldersAreListedOnlyWhenPlaybackReachesThemAndSurviveARestart() = runBlocking {
        val dir = temporary.root.toPath()
        val paths = XdgPaths(dir.resolve("cfg"), dir.resolve("data"), dir.resolve("cache"), dir.resolve("run")).create()
        val source = TreeSource(tree)
        val album = AudioFolder(source.id, NodeId("/album/"), source.root.id, "album")

        controller(source, paths).use { controller ->
            withTimeout(10_000) { controller.state.first { it.currentFolder != null && !it.busy } }
            source.listed.clear()
            controller.queueFolder(album, QueueOperation.REPLACE).join()
            assertEquals(listOf("a.wav", "empty", "more"), controller.names())
            assertEquals(listOf("/album/"), source.listed)
            controller.awaitCurrent("a.wav")

            // The empty folder is dropped on the way into the next one.
            controller.next().join()
            controller.awaitCurrent("b.wav")
            assertEquals(listOf("a.wav", "b.wav", "deeper"), controller.names())
            assertEquals(listOf("/album/", "/album/empty/", "/album/more/"), source.listed)
        }

        controller(source, paths).use { controller ->
            withTimeout(10_000) { controller.state.first { !it.restoringSession } }
            assertEquals(listOf("a.wav", "b.wav", "deeper"), controller.names())
            assertEquals(listOf(false, false, true), controller.state.value.queue.entries.map { it.isFolder })

            controller.playIndex(2).join()
            controller.awaitCurrent("c.wav")
            assertFalse(controller.state.value.queue.entries.any { it.isFolder })
        }
    }

    @Test
    fun aLongRunOfFoldersWithoutAudioStops() = runBlocking {
        val dir = temporary.root.toPath()
        val paths = XdgPaths(dir.resolve("cfg"), dir.resolve("data"), dir.resolve("cache"), dir.resolve("run")).create()
        // Every folder holds just another folder, without end.
        val source = object : AudioSource by TreeSource(emptyMap()) {
            var listings = 0
            override suspend fun list(folderId: NodeId): List<MediaNode> {
                listings++
                return listOf(AudioFolder(id, NodeId(folderId.value + "x/"), folderId, "x"))
            }
        }
        controller(source, paths).use { controller ->
            withTimeout(10_000) { controller.state.first { !it.restoringSession && !it.busy } }
            controller.queueFolder(AudioFolder(source.id, NodeId("/x/"), source.root.id, "x"), QueueOperation.APPEND).join()
            source.listings = 0
            controller.playIndex(0).join()
            assertEquals(64, source.listings)
            assertEquals("No audio in 64 folders in a row. Press play to keep looking.", controller.state.value.status)
        }
    }

    @Test
    fun downloadMirrorsTheFolderKeepsExistingFilesAndIsBounded() = runBlocking {
        val target = temporary.newFolder("downloads").toPath()
        val source = TreeSource(tree)
        val album = AudioFolder(source.id, NodeId("/album/"), source.root.id, "album")
        Files.createDirectory(target.resolve("album"))
        Files.writeString(target.resolve("album/a.wav"), "mine")

        val result = MediaDownloader(source, maxDepth = 2, open = { ByteArrayInputStream(it.toByteArray()) })
            .download(album, target)

        assertEquals(DownloadResult(saved = 1, existing = 1, failed = 0, truncated = true), result)
        assertEquals("mine", Files.readString(target.resolve("album/a.wav")))
        assertEquals("file:///album/more/b.wav", Files.readString(target.resolve("album/more/b.wav")))
        assertFalse(Files.exists(target.resolve("album/more/deeper")))
        assertEquals(0L, Files.walk(target).use { paths -> paths.filter { it.toString().endsWith(".part") }.count() })
    }
}
