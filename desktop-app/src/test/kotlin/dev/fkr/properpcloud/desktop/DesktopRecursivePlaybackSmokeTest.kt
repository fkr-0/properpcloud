package dev.fkr.properpcloud.desktop

import dev.fkr.properpcloud.core.model.AudioFolder
import dev.fkr.properpcloud.core.model.AudioTrack
import dev.fkr.properpcloud.core.model.QueueOperation
import dev.fkr.properpcloud.desktop.data.DesktopDemoAudioSource
import dev.fkr.properpcloud.desktop.platform.XdgPaths
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Explicit native qualification: requires real host mpv, never substitutes a fake IPC peer. */
class DesktopRecursivePlaybackSmokeTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun recursiveFolderAppendPreservesPlaybackAndPlayReplacesWithSameTracks() = runBlocking {
        assumeTrue("Run scripts/desktop-recursive-playback-smoke.sh for native qualification",
            System.getProperty("properpcloud.realMpvSmoke") == "true")
        val dir = temporary.root.toPath()
        val paths = XdgPaths(dir.resolve("cfg"), dir.resolve("data"), dir.resolve("cache"),
            dir.resolve("run")).create()
        val source = DesktopDemoAudioSource(paths.cache.resolve("demo-media"))
        val folders = source.list(source.root.id).filterIsInstance<AudioFolder>()
        val parent = folders.first { it.name == "Audiobooks" }
        val nested = source.list(parent.id).filterIsInstance<AudioFolder>().single()
        assertTrue(source.list(parent.id).none { it is AudioTrack })
        val expected = source.list(nested.id).filterIsInstance<AudioTrack>().map { it.id }
        assertEquals(3, expected.size)
        val seed = source.list(folders.first { it.name == "Field recordings" }.id)
            .filterIsInstance<AudioTrack>().first()
        DesktopController(paths = paths, initialSourceFactory = { source },
            mpvExtraArguments = listOf("--ao=null")).use { controller ->
            withTimeout(15_000) {
                controller.state.first { it.currentFolder?.id == source.root.id && !it.busy }
            }
            controller.play(seed).join()
            val before = withTimeout(15_000) {
                controller.state.first {
                    it.queue.current?.track?.id == seed.id && it.playback.running &&
                        !it.playback.idle && !it.playback.paused && it.playback.positionMillis >= 200
                }
            }
            controller.enqueueFolder(parent, recursive = false, operation = QueueOperation.APPEND).join()
            assertEquals(before.queue, controller.state.value.queue)
            controller.enqueueFolder(parent, operation = QueueOperation.APPEND).join()
            val appended = controller.state.value
            assertEquals(listOf(seed.id) + expected, appended.queue.entries.map { it.track.id })
            assertEquals(before.queue.currentIndex, appended.queue.currentIndex)
            withTimeout(4_000) {
                controller.state.first {
                    it.queue.current?.track?.id == seed.id && !it.playback.idle && !it.playback.paused &&
                        it.playback.positionMillis > before.playback.positionMillis
                }
            }
            controller.enqueueFolder(parent, operation = QueueOperation.REPLACE).join()
            val replaced = withTimeout(15_000) {
                controller.state.first {
                    it.queue.current?.track?.id == expected.first() && it.playback.running &&
                        !it.playback.idle && !it.playback.paused && it.playback.positionMillis >= 200 &&
                        it.playback.durationMillis?.let { duration -> duration in 7900L..8100L } == true
                }
            }
            assertEquals(expected, replaced.queue.entries.map { it.track.id })
            assertEquals(0, replaced.queue.currentIndex)
            assertFalse(replaced.playback.streamFailure)
        }
    }
}
