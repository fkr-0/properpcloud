package dev.fkr.properpcloud.desktop.playback

import com.google.gson.JsonParser
import dev.fkr.properpcloud.core.model.StreamHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Exercise the real controller's Unix socket protocol without requiring an audio device. */
class MpvLoadIpcTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun replacementIsPausedBeforeLoadAndFailedSeekStopsOwnedEntry() = runBlocking {
        val root = temporary.root.toPath()
        val fake = root.resolve("fake-mpv")
        requireNotNull(javaClass.getResourceAsStream("/dev/fkr/properpcloud/desktop/playback/fake-mpv.py")).use {
            java.nio.file.Files.copy(it, fake)
        }
        check(fake.toFile().setExecutable(true))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = MpvController(root, scope, executable = fake.toString())
        try {
            controller.load(StreamHandle("file:///synthetic-first"), play = true)
            controller.load(StreamHandle("file:///synthetic-second"), play = false)
            assertTrue(controller.state.value.paused)
            val failure = runCatching {
                controller.load(StreamHandle("file:///synthetic-seek-failure"), resumeMillis = 1000, play = true)
            }
            assertTrue("fixture must reject the seek", failure.isFailure)
            val commands = root.resolve("commands.jsonl").toFile().readLines()
                .map { JsonParser.parseString(it).asJsonObject }
            val loads = commands.filter { it.getAsJsonArray("command")[0].asString == "loadfile" }
            assertEquals(3, loads.size)
            assertTrue("every loadfile must inherit pause=true", loads.all { it.get("paused").asBoolean })
            val failedSeek = commands.indexOfLast { it.getAsJsonArray("command")[0].asString == "seek" }
            assertTrue(failedSeek >= 0)
            val afterFailure = commands.drop(failedSeek + 1).map { it.getAsJsonArray("command") }
            assertTrue("failed preparation must stop its entry", afterFailure.any { it[0].asString == "stop" })
            assertFalse("failed preparation must not unpause", afterFailure.any {
                it.size() == 3 && it[0].asString == "set_property" && it[1].asString == "pause" && !it[2].asBoolean
            })
        } finally {
            controller.close()
            scope.cancel()
        }
    }

    @Test
    fun finishedTrackStaysCompletedAcrossPollsWithoutLookingLikeAFailure() = runBlocking {
        val root = temporary.root.toPath()
        val fake = root.resolve("fake-mpv")
        requireNotNull(javaClass.getResourceAsStream("/dev/fkr/properpcloud/desktop/playback/fake-mpv.py")).use {
            java.nio.file.Files.copy(it, fake)
        }
        check(fake.toFile().setExecutable(true))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = MpvController(root, scope, executable = fake.toString())
        try {
            controller.load(StreamHandle("file:///synthetic-ends-by-itself"), play = true)
            withTimeout(5_000) { controller.state.first { it.eofReached && it.idle } }
            delay(1_200) // at least two polls of the idle player

            val finished = controller.state.value
            assertTrue(finished.eofReached && finished.idle)
            assertEquals(null, finished.error)
            assertFalse(finished.streamFailure)

            controller.acknowledgeCompletion()
            assertFalse(controller.state.value.eofReached)
        } finally {
            controller.close()
            scope.cancel()
        }
    }
}
