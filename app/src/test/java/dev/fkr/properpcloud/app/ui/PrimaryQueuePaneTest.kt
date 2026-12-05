package dev.fkr.properpcloud.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.fkr.properpcloud.core.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp")
class PrimaryQueuePaneTest {
    @get:Rule val compose = createComposeRule()

    private fun track(index: Int) = AudioTrack(
        sourceId = SourceId("fixture"), id = NodeId("track-$index"), parentId = NodeId("folder"),
        name = "Track $index.wav",
    )

    private fun state(count: Int) = AppUiState(
        loading = false,
        queue = PlaybackQueue(entries = (0 until count).map { QueueEntry(track(it)) },
            currentIndex = if (count > 0) 0 else -1),
    )

    @Test fun playerShowsQueueWithoutNavigation() {
        var navigation = 0
        compose.setContent {
            NowPlayingScreen(state(3), noOpActions().copy(selectDestination = { navigation++ }))
        }
        compose.onNodeWithTag("primary-queue-pane").assertIsDisplayed()
        compose.onNodeWithTag("primary-queue-list").assertIsDisplayed()
        compose.onNodeWithContentDescription("Open queue").assertDoesNotExist()
        assertEquals(0, navigation)
    }

    @Test
    @Config(qualifiers = "w900dp-h700dp")
    fun widePlayerShowsQueueAndTransportWithoutNavigation() {
        var back = 0
        compose.setContent {
            NowPlayingScreen(state(3), noOpActions(), onBack = { back++ })
        }
        compose.onNodeWithTag("primary-queue-list").assertIsDisplayed()
        compose.onNodeWithTag("primary-queue-item-0").assertIsDisplayed()
        compose.onNodeWithTag("player-seek").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to library").performClick()
        assertEquals(1, back)
    }

    @Test fun directQueueRoutesSelectionMoveRemoveAndClearToController() {
        val ui = mutableStateOf(state(3))
        val commands = mutableListOf<String>()
        val actions = noOpActions().copy(
            selectQueueItem = { commands.add("select:$it"); ui.value = ui.value.copy(queue = ui.value.queue.copy(currentIndex = it)) },
            moveQueueItem = { from, to -> commands.add("move:$from:$to"); ui.value = ui.value.copy(queue = QueueReducer.move(ui.value.queue, from, to)) },
            removeQueueItem = { commands.add("remove:$it"); ui.value = ui.value.copy(queue = QueueReducer.remove(ui.value.queue, it)) },
            clearQueue = { commands.add("clear"); ui.value = ui.value.copy(queue = PlaybackQueue()) },
        )
        compose.setContent { PrimaryQueuePane(ui.value, actions) }
        compose.onNodeWithTag("primary-queue-item-1").performClick()
        compose.onNodeWithContentDescription("Queue actions for item 2").performClick()
        compose.onNodeWithText("Move up").performClick()
        compose.onNodeWithContentDescription("Queue actions for item 1").performClick()
        compose.onNodeWithText("Move up").assertIsNotEnabled()
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithTag("primary-queue-clear").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertFalse(commands.contains("clear"))
        compose.onNodeWithTag("primary-queue-clear").performClick()
        compose.onNodeWithText("Clear queue").performClick()
        compose.onNodeWithText("The queue is empty").assertIsDisplayed()
        compose.onNodeWithTag("primary-queue-clear").assertIsNotEnabled()
        assertEquals(listOf("select:1", "move:1:0", "remove:0", "clear"), commands)
    }

    @Test fun longQueueAndRepeatedStableIdentityRemainScrollable() {
        val original = state(40)
        val repeated = original.queue.entries.first()
        val ui = original.copy(queue = original.queue.copy(entries = original.queue.entries + repeated))
        var selected = -1
        compose.setContent { PrimaryQueuePane(ui, noOpActions().copy(selectQueueItem = { selected = it })) }
        compose.onNodeWithTag("primary-queue-list").performScrollToNode(hasTestTag("primary-queue-item-40"))
        compose.onNodeWithTag("primary-queue-item-40").performClick()
        assertEquals(40, selected)
    }

    @Test fun pendingBuildDoesNotMasqueradeAsEmptyQueue() {
        var cancelled = false
        compose.setContent { PrimaryQueuePane(state(0).copy(queueBuilding = true),
            noOpActions().copy(cancelQueueBuild = { cancelled = true })) }
        compose.onNodeWithText("Building queue…").assertIsDisplayed()
        compose.onNodeWithText("The queue is empty").assertDoesNotExist()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(cancelled)
    }

    private fun noOpActions() = AppActions(
        selectDestination = {},
        openFolder = {},
        navigateBreadcrumb = {},
        toggleDirectoryBookmark = {},
        openDirectoryBookmark = {},
        refresh = {},
        toggleLibrarySearch = {},
        updateLibrarySearchQuery = {},
        toggleSearchMatchType = {},
        setSort = {},
        switchAudioTab = {},
        addAudioTab = { _, _ -> },
        updateAudioTab = { _, _, _ -> },
        removeAudioTab = {},
        playTrack = {},
        resumeTrack = {},
        enqueueTrack = { _, _: QueueOperation -> },
        enqueueFolder = { _, _, _ -> },
        cancelQueueBuild = {},
        selectQueueItem = {},
        removeQueueItem = {},
        moveQueueItem = { _, _ -> },
        clearQueue = {},
        saveCurrentPlaylist = {},
        loadSavedPlaylist = {},
        openContainingFolder = {},
        inspect = {},
        closeInspection = {},
        openMetadataEditor = {},
        toggleMetadataSelection = {},
        clearMetadataSelection = {},
        openBatchMetadataEditor = {},
        closeMetadataEditor = {},
        updateMetadataField = { _, _ -> },
        resetMetadataField = {},
        searchMetadata = {},
        selectMetadataCandidate = {},
        toggleMetadataCandidateField = {},
        applyMetadataCandidate = {},
        stageMetadata = {},
        updateBatchField = { _, _ -> },
        updateBatchSequence = { _, _, _ -> },
        updateBatchPlaylist = { _, _ -> },
        searchBatchMetadata = {},
        selectBatchCandidate = { _, _ -> },
        toggleBatchCandidateField = { _, _ -> },
        stageBatchMetadata = {},
        shareMetadataArtifact = {},
        signInWithPCloudPassword = { _, _, _ -> },
        updateClientId = {},
        openPCloudDeveloperConsole = {},
        selectSource = {},
        disconnectPCloud = {},
        connectServer = { _, _ -> },
        disconnectServer = {},
        setPlaybackHistoryEnabled = {},
        setPlaybackHistoryRetention = {},
        consumeMessage = {},
        playPause = {},
        skipNext = {},
        skipPrevious = {},
        seekBy = {},
        seekTo = {},
        setPlaybackSpeed = {},
        setVolume = {},
        toggleShuffle = {},
        cycleRepeatMode = {},
        setSleepTimer = {},
    )
}
