package dev.fkr.properpcloud.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import dev.fkr.properpcloud.core.model.AudioTrack
import dev.fkr.properpcloud.core.model.SourceId
import dev.fkr.properpcloud.core.model.NodeId
import dev.fkr.properpcloud.core.model.PlaybackQueue
import dev.fkr.properpcloud.core.model.QueueEntry
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fkr.properpcloud.core.model.PlaybackContentMode
import dev.fkr.properpcloud.core.model.PlayerRepeatMode

/** Bounded queue workspace; the controller owns all queue mutations. */
@Composable
fun PrimaryQueuePane(state: AppUiState, actions: AppActions, modifier: Modifier = Modifier) {
    QueueContent(state, QueueCommands(
        actions.clearQueue, actions.toggleShuffle, actions.cycleRepeatMode, actions.cancelQueueBuild,
        { actions.selectDestination(AppDestination.LIBRARY) }, actions.selectQueueItem,
        actions.moveQueueItem, actions.removeQueueItem, actions.openContainingFolder,
        actions.openMetadataEditor, actions.inspect, actions.saveCurrentPlaylist, actions.loadSavedPlaylist,
    ), modifier)
}

private data class QueueCommands(
    val clearQueue: () -> Unit,
    val toggleShuffle: () -> Unit,
    val cycleRepeatMode: () -> Unit,
    val cancelQueueBuild: () -> Unit,
    val browse: () -> Unit,
    val selectQueueItem: (Int) -> Unit,
    val moveQueueItem: (Int, Int) -> Unit,
    val removeQueueItem: (Int) -> Unit,
    val openContainingFolder: (AudioTrack) -> Unit,
    val openMetadataEditor: (AudioTrack) -> Unit,
    val inspect: (AudioTrack) -> Unit,
    val saveCurrentPlaylist: (String) -> Unit,
    val loadSavedPlaylist: (String) -> Unit,
)

@Composable
private fun QueueContent(state: AppUiState, actions: QueueCommands, modifier: Modifier) {
    val queue = state.queue
    var confirmClear by remember(queue) { mutableStateOf(false) }
    var playlistMenu by remember { mutableStateOf(false) }
    var savePlaylist by remember { mutableStateOf(false) }
    val tab = state.audioTabs.active
    Column(modifier.fillMaxSize().testTag("primary-queue-pane")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Queue · ${queue.entries.size}", Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { confirmClear = true }, enabled = queue.entries.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("primary-queue-clear")) { Text("Clear") }
            Box {
                IconButton(onClick = { playlistMenu = true }) { Icon(Icons.Default.MoreVert, "Playlist actions") }
                DropdownMenu(expanded = playlistMenu, onDismissRequest = { playlistMenu = false }) {
                    DropdownMenuItem(text = { Text("Save playlist") }, enabled = queue.entries.isNotEmpty(),
                        onClick = { playlistMenu = false; savePlaylist = true })
                    state.audioTabs.playlists.forEach { playlist ->
                        DropdownMenuItem(text = { Text("Load ${playlist.name} · ${playlist.entries.size}") },
                            onClick = { playlistMenu = false; actions.loadSavedPlaylist(playlist.name) })
                    }
                }
            }
        }
        queue.current?.track?.let {
            Text("Current · ${it.taggedTitle ?: it.filenameStem}", Modifier.padding(horizontal = 12.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        }
        val next = when {
            queue.currentIndex == -1 -> queue.entries.firstOrNull()
            tab.repeatMode == PlayerRepeatMode.ONE && !tab.shuffle -> queue.current
            else -> queue.entries.getOrNull(queue.currentIndex + 1)
                ?: queue.entries.firstOrNull().takeIf { tab.repeatMode == PlayerRepeatMode.ALL && !tab.shuffle }
        }
        next?.track?.let {
            val label = when {
                queue.currentIndex == -1 -> "First queued"
                tab.shuffle -> "Next in queue order"
                else -> "Up next"
            }
            Text("$label · ${it.taggedTitle ?: it.filenameStem}", Modifier.padding(horizontal = 12.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
        if (tab.definition.contentMode != PlaybackContentMode.AUDIOBOOK) {
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tab.shuffle, onClick = actions.toggleShuffle, label = { Text("Shuffle") })
                FilterChip(selected = tab.repeatMode != PlayerRepeatMode.OFF, onClick = actions.cycleRepeatMode,
                    label = { Text("Repeat ${tab.repeatMode.name.lowercase()}") })
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("primary-queue-list")) {
            if (state.queueBuilding) item {
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Building queue…", Modifier.weight(1f))
                    TextButton(onClick = actions.cancelQueueBuild) { Text("Cancel") }
                }
            }
            state.queueBuildReport?.takeIf { it.isPartial }?.let { report ->
                item { Text("Partial queue · ${report.omissions.size} folder(s) could not be read",
                    Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }
            }
            state.playback.error?.let { error ->
                item { Text(error, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }
            }
            if (queue.entries.isEmpty() && !state.queueBuilding) item {
                Text("The queue is empty", Modifier.padding(12.dp))
                TextButton(onClick = actions.browse) { Text("Browse library") }
            }
            // Entries may repeat; positional slots avoid duplicate lazy keys.
            itemsIndexed(queue.entries) { index, entry ->
                val track = entry.track
                var menu by remember(queue, index) { mutableStateOf(false) }
                val current = index == queue.currentIndex
                val moveItem by rememberUpdatedState(actions.moveQueueItem)
                ListItem(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable { actions.selectQueueItem(index) }
                        .semantics { stateDescription = if (current) "Current track" else "Queued track" }
                        .testTag("primary-queue-item-$index"),
                    colors = ListItemDefaults.colors(containerColor = if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
                    headlineContent = {
                        Text(track.taggedTitle ?: track.filenameStem, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    },
                    supportingContent = {
                        Text(if (index == queue.currentIndex) "Current · ${track.name}" else track.name,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    leadingContent = { Text("${index + 1}") },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(48.dp)
                                    .pointerInput(queue, index) {
                                        var dy = 0f
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { dy = 0f },
                                            onDragCancel = { dy = 0f },
                                            onDragEnd = {
                                                val target = (index + (dy / 48.dp.toPx()).toInt())
                                                    .coerceIn(0, queue.entries.lastIndex)
                                                if (target != index) moveItem(index, target)
                                                dy = 0f
                                            },
                                        ) { change, amount ->
                                            change.consume()
                                            dy += amount.y
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Default.DragHandle, "Drag to reorder item ${index + 1}") }
                            Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Default.MoreVert, "Queue actions for item ${index + 1}")
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Move up") }, enabled = index > 0,
                                    onClick = { menu = false; actions.moveQueueItem(index, index - 1) })
                                DropdownMenuItem(text = { Text("Move down") }, enabled = index < queue.entries.lastIndex,
                                    onClick = { menu = false; actions.moveQueueItem(index, index + 1) })
                                DropdownMenuItem(text = { Text("Remove") },
                                    onClick = { menu = false; actions.removeQueueItem(index) })
                                DropdownMenuItem(text = { Text("Open containing folder") },
                                    onClick = { menu = false; actions.openContainingFolder(track) })
                                DropdownMenuItem(text = { Text("Edit tags") },
                                    onClick = { menu = false; actions.openMetadataEditor(track) })
                                DropdownMenuItem(text = { Text("Inspect metadata") },
                                    onClick = { menu = false; actions.inspect(track) })
                            }
                            }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear queue?") },
            text = { Text("Remove all ${queue.entries.size} queued items from this tab.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; actions.clearQueue() }) { Text("Clear queue") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
    if (savePlaylist) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { savePlaylist = false },
            title = { Text("Save playlist") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Playlist name") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { savePlaylist = false; actions.saveCurrentPlaylist(name) }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { savePlaylist = false }) { Text("Cancel") } },
        )
    }
}

@Preview(name = "Compact queue", widthDp = 360, heightDp = 420, showBackground = true)
@Preview(name = "Wide queue pane", widthDp = 420, heightDp = 720, showBackground = true)
@Composable
private fun QueuePanePreview() {
    val source = SourceId("preview")
    val tracks = listOf("Rustwater Junction", "Night Transit", "A Door in the Rain", "Afterglow")
        .mapIndexed { index, name ->
            QueueEntry(AudioTrack(source, NodeId("preview-$index"), NodeId("folder"), "$name.flac", taggedTitle = name))
        }
    MaterialTheme {
        Surface {
            QueueContent(
                AppUiState(loading = false, queue = PlaybackQueue(entries = tracks, currentIndex = 0)),
                QueueCommands({}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}),
                Modifier.fillMaxSize(),
            )
        }
    }
}
