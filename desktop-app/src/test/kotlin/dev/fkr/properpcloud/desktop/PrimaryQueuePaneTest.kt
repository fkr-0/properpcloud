package dev.fkr.properpcloud.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.fkr.properpcloud.core.model.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.Before
import org.junit.Assume.assumeTrue

/** Headless Linux Compose/Skia rendering with actual semantics actions, not a mock view tree. */
@OptIn(ExperimentalComposeUiApi::class)
class PrimaryQueuePaneTest {
    @Before
    fun requireNativeRenderRuntime() {
        assumeTrue("Set PROPERPCLOUD_QUEUE_RENDER=1 in a container with Skiko runtime libraries", System.getenv("PROPERPCLOUD_QUEUE_RENDER") == "1")
    }

    private fun track(index: Int) = AudioTrack(
        SourceId("fixture"), NodeId("track-$index"), NodeId("folder"),
        "Track $index.flac", taggedTitle = "Track $index",
    )

    private fun state(count: Int) = DesktopUiState(
        queue = PlaybackQueue(
            entries = (0 until count).map { QueueEntry(track(it)) },
            currentIndex = if (count > 0) 0 else -1,
        ),
        status = "Fixture",
    )

    private fun SemanticsNode.flatten(): List<SemanticsNode> = listOf(this) + children.flatMap { it.flatten() }

    private fun ImageComposeScene.nodes(): List<SemanticsNode> =
        semanticsOwners.flatMap { it.rootSemanticsNode.flatten() }

    private fun ImageComposeScene.node(tag: String): SemanticsNode =
        nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

    private fun ImageComposeScene.click(tag: String) {
        val node = node(tag)
        assertFalse("Disabled node: $tag", node.config.contains(SemanticsProperties.Disabled))
        assertTrue("No click semantics: $tag", node.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke() == true)
        render().close()
    }

    private fun ImageComposeScene.savePreview(name: String) {
        val output = File("build/reports/queue-ui/$name.png")
        output.parentFile.mkdirs()
        val image = render()
        try {
            val encoded = image.encodeToData() ?: error("Compose scene could not encode PNG")
            try { output.writeBytes(encoded.bytes) } finally { encoded.close() }
        } finally { image.close() }
        assertTrue(output.length() > 0)
    }

    @Test
    fun visibleQueueDispatchesMutationsAndClearIsConfirmed() {
        val ui = mutableStateOf(state(4))
        val selected = mutableStateOf(0)
        val calls = mutableListOf<String>()
        val actions = DesktopQueueCommands(
            play = { calls.add("play:$it"); ui.value = ui.value.copy(queue = ui.value.queue.copy(currentIndex = it)) },
            move = { from, delta ->
                calls.add("move:$from:$delta")
                ui.value = ui.value.copy(queue = QueueReducer.move(ui.value.queue, from, from + delta))
            },
            remove = { calls.add("remove:$it"); ui.value = ui.value.copy(queue = QueueReducer.remove(ui.value.queue, it)) },
            save = {}, load = {}, reveal = {},
            clear = { calls.add("clear"); ui.value = ui.value.copy(queue = PlaybackQueue()) },
            toggleShuffle = {}, cycleRepeat = {},
        )
        val scene = ImageComposeScene(width = 440, height = 720) {
            MaterialTheme {
                Surface {
                    DesktopQueueContent(ui.value, selected.value, true, { selected.value = it },
                        Modifier.fillMaxSize(), actions)
                }
            }
        }
        try {
            scene.render().close()
            assertTrue(scene.node("primary-desktop-queue").boundsInRoot.width > 0)
            assertTrue(scene.node("desktop-queue-item-0").boundsInRoot.height > 0)
            assertTrue(scene.node("desktop-queue-up-0").config.contains(SemanticsProperties.Disabled))
            scene.savePreview("desktop-queue-populated")
            scene.click("desktop-queue-item-1")
            scene.click("desktop-queue-up-1")
            scene.click("desktop-queue-remove-0")
            scene.click("desktop-queue-clear")
            scene.click("desktop-queue-cancel-clear")
            assertFalse(calls.contains("clear"))
            scene.click("desktop-queue-clear")
            scene.click("desktop-queue-confirm-clear")
            assertTrue(ui.value.queue.entries.isEmpty())
            assertTrue(scene.node("desktop-queue-clear").config.contains(SemanticsProperties.Disabled))
            scene.savePreview("desktop-queue-empty")
            assertEquals(listOf("play:1", "move:1:-1", "remove:0", "clear"), calls)
        } finally { scene.close() }
    }

    @Test
    fun missingClearAuthorityDoesNotAdvertiseAClearActionAndDuplicateEntriesRender() {
        val initial = state(4)
        val ui = initial.copy(queue = initial.queue.copy(entries = initial.queue.entries + initial.queue.entries.first()))
        val scene = ImageComposeScene(width = 360, height = 720) {
            MaterialTheme {
                Surface {
                    DesktopQueueContent(ui, 0, false, {}, Modifier.fillMaxSize(),
                        DesktopQueueCommands({}, { _, _ -> }, {}, {}, {}, {}, null, {}, {}))
                }
            }
        }
        try {
            scene.render().close()
            assertFalse(scene.nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == "desktop-queue-clear" })
            assertTrue(scene.node("desktop-queue-item-4").boundsInRoot.height > 0)
            scene.savePreview("desktop-queue-compact")
        } finally { scene.close() }
    }
}
