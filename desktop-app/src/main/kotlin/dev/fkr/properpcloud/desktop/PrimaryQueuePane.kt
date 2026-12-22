package dev.fkr.properpcloud.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fkr.properpcloud.core.model.PlaybackContentMode
import dev.fkr.properpcloud.core.model.PlayerRepeatMode

@Composable
internal fun PrimaryQueuePane(
    state: DesktopUiState,
    controller: DesktopController,
    selectedIndex: Int,
    keyboardFocused: Boolean,
    onSelected: (Int) -> Unit,
    modifier: Modifier,
    onClear: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
) {
    DesktopQueueContent(
        state, selectedIndex, keyboardFocused, onSelected, modifier,
        DesktopQueueCommands(
            play = { controller.playIndex(it) },
            move = { index, delta -> controller.moveQueue(index, delta) },
            remove = { controller.removeQueue(it) },
            save = { controller.saveCurrentPlaylist(it) },
            load = { controller.loadSavedPlaylist(it) },
            reveal = { controller.revealContainingFolder() },
            clear = onClear,
            toggleShuffle = { controller.toggleShuffle() },
            cycleRepeat = { controller.cycleRepeatMode() },
        ),
        listState,
    )
}

internal data class DesktopQueueCommands(
    val play: (Int) -> Unit,
    val move: (Int, Int) -> Unit,
    val remove: (Int) -> Unit,
    val save: (String) -> Unit,
    val load: (String) -> Unit,
    val reveal: () -> Unit,
    val clear: (() -> Unit)?,
    val toggleShuffle: () -> Unit,
    val cycleRepeat: () -> Unit,
)

@Composable
internal fun DesktopQueueContent(
    state: DesktopUiState,
    selectedIndex: Int,
    keyboardFocused: Boolean,
    onSelected: (Int) -> Unit,
    modifier: Modifier,
    actions: DesktopQueueCommands,
    listState: LazyListState = rememberLazyListState(),
) {
    var confirmClear by remember(state.queue) { mutableStateOf(false) }
    var saveDialogOpen by remember { mutableStateOf(false) }
    var loadMenuOpen by remember { mutableStateOf(false) }
    Column(modifier.padding(12.dp).testTag("primary-desktop-queue")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val folders = state.queue.entries.count { it.isFolder }
            Text(if (folders == 0) "Queue · ${state.queue.entries.size}" else "Queue · ${state.queue.entries.size - folders} · $folders folders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
            if (actions.clear != null) TextButton(onClick = { confirmClear = true }, enabled = state.queue.entries.isNotEmpty(), modifier = Modifier.testTag("desktop-queue-clear")) { Text("Clear") }
            TextButton(onClick = { saveDialogOpen = true }, enabled = state.queue.entries.isNotEmpty()) { Text("Save") }
            Box {
                TextButton(onClick = { loadMenuOpen = true }, enabled = state.audioTabs.playlists.isNotEmpty()) { Text("Load") }
                DropdownMenu(expanded = loadMenuOpen, onDismissRequest = { loadMenuOpen = false }) {
                    state.audioTabs.playlists.forEach { playlist ->
                        DropdownMenuItem(
                            text = { Text("${playlist.name} · ${playlist.entries.size}") },
                            onClick = { loadMenuOpen = false; actions.load(playlist.name) },
                        )
                    }
                }
            }

        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val tab = state.audioTabs.active
            if (tab.definition.contentMode != PlaybackContentMode.AUDIOBOOK) {
                FilterChip(selected = tab.shuffle, onClick = actions.toggleShuffle, label = { Text("Shuffle") })
                FilterChip(selected = tab.repeatMode != PlayerRepeatMode.OFF, onClick = actions.cycleRepeat,
                    label = { Text("Repeat ${tab.repeatMode.name.lowercase()}") })
            }
            TextButton(onClick = actions.reveal, enabled = state.queue.current != null) { Text("Folder") }
        }
        if (keyboardFocused) Text("Keyboard focus · Ctrl+↑/↓ select · Enter play · Alt+↑/↓ move · Delete remove", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        val queue = state.queue
        val tab = state.audioTabs.active
        queue.current?.track?.let {
            Text("Current · ${it.taggedTitle ?: it.filenameStem}", style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            Text("$label · ${it.taggedTitle ?: it.filenameStem}", style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (state.playbackLoading) Text("Preparing playback…", style = MaterialTheme.typography.labelSmall)
        if (state.playback.streamFailure || state.playback.unexpectedExit) {
            Text(state.status, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(8.dp))
        FollowSelection(listState, selectedIndex, state.queue.entries.size)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp).testTag("desktop-queue-list"), state = listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(state.queue.entries) { index, entry ->
                    val keyboardSelected = keyboardFocused && index == selectedIndex
                    val currentTrack = index == state.queue.currentIndex
                    Surface(
                        tonalElevation = if (currentTrack) 3.dp else 0.dp,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                            .semantics {
                                selected = keyboardSelected
                                stateDescription = when {
                                    currentTrack && keyboardSelected -> "Current track and keyboard selected"
                                    currentTrack -> "Current track"
                                    keyboardSelected -> "Keyboard selected"
                                    entry.isFolder -> "Queued folder"
                                    else -> "Queued track"
                                }
                                contentDescription = "${if (entry.isFolder) "Queued folder" else "Queued track"} ${entry.track.name}"
                            }
                            .clickable { onSelected(index); actions.play(index) }.testTag("desktop-queue-item-$index"),
                    ) {
                        Row(
                            Modifier.fillMaxWidth()
                                .background(if (keyboardFocused && index == selectedIndex) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when {
                                entry.isFolder -> Icon(Icons.Default.Folder, null)
                                currentTrack -> Icon(Icons.Default.PlayArrow, null)
                                else -> Text("${index + 1}", style = MaterialTheme.typography.labelSmall)
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                                Text(entry.track.taggedTitle ?: entry.track.filenameStem, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                Text(if (entry.isFolder) "Folder · opens when reached" else entry.track.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                if (currentTrack || keyboardSelected) {
                                    Text(
                                        listOfNotNull(
                                            "Current".takeIf { currentTrack },
                                            "Selected".takeIf { keyboardSelected },
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            val move by rememberUpdatedState(actions.move)
                            Box(Modifier.size(36.dp).pointerInput(state.queue, index) {
                                var dy = 0f
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dy = 0f },
                                    onDragCancel = { dy = 0f },
                                    onDragEnd = {
                                        val target = (index + (dy / 48.dp.toPx()).toInt()).coerceIn(0, state.queue.entries.lastIndex)
                                        if (target != index) move(index, target - index)
                                        dy = 0f
                                    },
                                ) { change, amount -> change.consume(); dy += amount.y }
                            }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.DragHandle, "Drag to reorder item ${index + 1}")
                            }
                            IconButton(onClick = { actions.move(index, -1) }, enabled = index > 0, modifier = Modifier.testTag("desktop-queue-up-$index")) { Icon(Icons.Default.ArrowUpward, "Move up") }
                            IconButton(onClick = { actions.move(index, 1) }, enabled = index < state.queue.entries.lastIndex, modifier = Modifier.testTag("desktop-queue-down-$index")) { Icon(Icons.Default.ArrowDownward, "Move down") }
                            IconButton(onClick = { actions.remove(index) }, modifier = Modifier.testTag("desktop-queue-remove-$index")) { Icon(Icons.Default.Delete, "Remove") }
                        }
                    }
                }
            }
            ListScrollbar(listState)
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear queue?") },
            text = { Text("Remove all ${state.queue.entries.size} queued items from this tab.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; actions.clear?.invoke() }, modifier = Modifier.testTag("desktop-queue-confirm-clear")) { Text("Clear queue") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }, modifier = Modifier.testTag("desktop-queue-cancel-clear")) { Text("Cancel") } },
        )
    }
    if (saveDialogOpen) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { saveDialogOpen = false },
            title = { Text("Save playlist") },
            text = {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = { saveDialogOpen = false; actions.save(name) },
                    enabled = name.isNotBlank(),
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { saveDialogOpen = false }) { Text("Cancel") } },
        )
    }
}
