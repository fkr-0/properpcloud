package dev.fkr.properpcloud.desktop

import dev.fkr.properpcloud.core.model.AudioFolder
import dev.fkr.properpcloud.core.model.AudioTrack
import dev.fkr.properpcloud.desktop.data.DesktopDemoAudioSource
import dev.fkr.properpcloud.desktop.platform.XdgPaths
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class DesktopQueueClearConcurrencyTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun clearWaitsForPlaybackLoadBeforePublishingEmptyQueueAndStopsOldStream() = runBlocking {
        val dir = temporary.root.toPath()
        val paths = XdgPaths(dir.resolve("cfg"), dir.resolve("data"), dir.resolve("cache"),
            dir.resolve("run")).create()
        val fake = dir.resolve("fake-mpv")
        requireNotNull(javaClass.getResourceAsStream("/dev/fkr/properpcloud/desktop/playback/fake-mpv.py")).use {
            Files.copy(it, fake)
        }
        check(fake.toFile().setExecutable(true))
        val source = DesktopDemoAudioSource(paths.cache.resolve("demo-media"))
        val folders = source.list(source.root.id).filterIsInstance<AudioFolder>()
        val seed = source.list(folders.first { it.name == "Field recordings" }.id)
            .filterIsInstance<AudioTrack>().first()
        val extra = source.list(folders.first { it.name == "Numbered tracks" }.id)
            .filterIsInstance<AudioTrack>().first()
        val gate = Mutex()
        val attempts = Channel<Unit>(Channel.UNLIMITED)
        val observed = object : Mutex by gate {
            override suspend fun lock(owner: Any?) {
                attempts.send(Unit)
                gate.lock(owner)
            }
        }
        DesktopController(paths = paths, initialSourceFactory = { source }, mpvExecutable = fake.toString(),
            playbackLoadMutex = observed).use { controller ->
            withTimeout(15_000) { controller.state.first { it.currentFolder?.id == source.root.id && !it.busy } }
            controller.play(seed).join()
            withTimeout(15_000) { controller.state.first { it.playback.running && !it.playback.idle } }
            withTimeout(4_000) { attempts.receive() }
            val before = controller.state.value.queue
            gate.lock()
            val clear = controller.clearQueue()
            try {
                withTimeout(4_000) { attempts.receive() }
                assertEquals("Clear must not publish an empty queue while the load gate is held",
                    before, controller.state.value.queue)
                controller.enqueue(extra).join()
                assertEquals(listOf(seed.id, extra.id), controller.state.value.queue.entries.map { it.track.id })
            } finally {
                gate.unlock()
            }
            withTimeout(10_000) { clear.join() }
            assertTrue(controller.state.value.queue.entries.isEmpty())
            controller.enqueue(extra).join()
            withTimeout(10_000) { controller.state.first { it.playback.idle } }
            assertEquals(listOf(extra.id), controller.state.value.queue.entries.map { it.track.id })
            assertTrue(Files.readString(paths.runtime.resolve("commands.jsonl")).contains("[\"stop\"]"))
        }
    }

    @Test
    fun seekingWithNothingLoadedNeverReachesMpvAsAFailingCommand() = runBlocking {
        val dir = temporary.root.toPath()
        val paths = XdgPaths(dir.resolve("cfg"), dir.resolve("data"), dir.resolve("cache"),
            dir.resolve("run")).create()
        val fake = dir.resolve("fake-mpv")
        requireNotNull(javaClass.getResourceAsStream("/dev/fkr/properpcloud/desktop/playback/fake-mpv.py")).use {
            Files.copy(it, fake)
        }
        check(fake.toFile().setExecutable(true))
        val source = DesktopDemoAudioSource(paths.cache.resolve("demo-media"))
        val track = source.list(source.list(source.root.id).filterIsInstance<AudioFolder>()
            .first { it.name == "Numbered tracks" }.id).filterIsInstance<AudioTrack>().first()
        DesktopController(paths = paths, initialSourceFactory = { source }, mpvExecutable = fake.toString()).use { controller ->
            withTimeout(15_000) { controller.state.first { it.currentFolder?.id == source.root.id && !it.busy } }
            controller.play(track).join()
            withTimeout(15_000) { controller.state.first { it.playback.running && !it.playback.idle } }

            controller.stop().join()
            withTimeout(10_000) { controller.state.first { it.playback.idle } }
            controller.seek(30_000).join()
            assertEquals("", controller.state.value.status)

            controller.seek(-30_000).join()
            withTimeout(10_000) { controller.state.first { !it.playback.idle } }
            assertTrue(controller.state.value.playback.paused)
            assertEquals("", controller.state.value.status)
        }
    }
}
