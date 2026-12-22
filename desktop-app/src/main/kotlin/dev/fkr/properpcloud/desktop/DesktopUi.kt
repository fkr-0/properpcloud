package dev.fkr.properpcloud.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.LightDefaultContextMenuRepresentation
import androidx.compose.foundation.DarkDefaultContextMenuRepresentation
import androidx.compose.foundation.LocalContextMenuRepresentation
import dev.fkr.properpcloud.core.model.PlaybackProgress
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.pointer.PointerEventPass
import dev.fkr.properpcloud.core.model.BackAction
import dev.fkr.properpcloud.core.model.BackNavigation
import kotlinx.coroutines.delay
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.fkr.properpcloud.core.model.AudioFolder
import dev.fkr.properpcloud.core.model.AudioTabId
import dev.fkr.properpcloud.core.model.AudioTrack
import dev.fkr.properpcloud.core.model.LibraryFile
import dev.fkr.properpcloud.core.model.LibraryFileKind
import dev.fkr.properpcloud.core.model.MAX_AUDIO_TABS
import dev.fkr.properpcloud.core.model.MediaNode
import dev.fkr.properpcloud.core.model.QueueOperation
import dev.fkr.properpcloud.core.model.SearchMatchType
import dev.fkr.properpcloud.core.model.TrackSortKey
import dev.fkr.properpcloud.metadata.tags.FolderPlaylistOrder
import dev.fkr.properpcloud.metadata.tags.FolderTagReviewTransition
import dev.fkr.properpcloud.metadata.tags.FolderTagReviewValue
import dev.fkr.properpcloud.metadata.tags.FolderTagReviewValueKind
import dev.fkr.properpcloud.metadata.tags.LocalFolderWorkbenchWatchState
import dev.fkr.properpcloud.source.pcloud.PCloudAccountRegion
import java.awt.SystemColor
import java.text.DateFormat
import java.util.Date

private fun playlistOrderLabel(order: FolderPlaylistOrder): String = when (order) {
    FolderPlaylistOrder.NATURAL_FILENAME -> "natural filename"
    FolderPlaylistOrder.TAG_TRACK_NUMBER -> "disc and track tags"
    FolderPlaylistOrder.TAGGED_TITLE -> "tagged title"
    FolderPlaylistOrder.TITLE_NUMBER -> "title number"
    FolderPlaylistOrder.MODIFICATION_TIME -> "modification time"
}

private fun desktopSortLabel(key: TrackSortKey): String = when (key) {
    TrackSortKey.NATURAL_FILENAME -> "Name"
    TrackSortKey.DISC_THEN_TRACK -> "Disc/track"
    TrackSortKey.TAGGED_TITLE -> "Title"
    TrackSortKey.MODIFIED_TIME -> "Date"
    TrackSortKey.SIZE -> "Size"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatLastPlayed(epochMillis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(epochMillis))

private fun desktopVisibleNodes(state: DesktopUiState): List<MediaNode> =
    if (state.searchExpanded && state.searchQuery.trim().length >= 3) state.searchResults else state.nodes

private fun desktopSearchTypeLabel(type: SearchMatchType): String = when (type) {
    SearchMatchType.DIRECTORIES -> "Dirs"
    SearchMatchType.FILES -> "Files"
    SearchMatchType.AUDIO_FILES -> "Audio"
    SearchMatchType.PLAYLIST_FILES -> "Playlists"
}

private fun tagReviewValueLabel(value: FolderTagReviewValue): String = when (value.kind) {
    FolderTagReviewValueKind.EMPTY -> "Empty"
    FolderTagReviewValueKind.PRESENT -> value.value!!
}

private fun tagTransitionLabel(transition: FolderTagReviewTransition): String = when (transition) {
    FolderTagReviewTransition.CHANGED -> "Changed value"
    FolderTagReviewTransition.ADDED_FROM_EMPTY -> "Added from empty"
    FolderTagReviewTransition.REMOVAL_TO_EMPTY -> "Removal to empty — destructive"
    FolderTagReviewTransition.UNCHANGED -> "No byte-level value change"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopApp(
    controller: DesktopController,
    navigation: DesktopBackNavigation? = null,
    onExit: () -> Unit = {},
) {
    val localNavigation = remember { DesktopBackNavigation() }
    val backNavigation = navigation ?: localNavigation
    val state by controller.state.collectAsState()
    var accountDialog by remember { mutableStateOf(false) }
    var startupLoginOffered by remember { mutableStateOf(false) }
    var loginWasConnected by remember { mutableStateOf(false) }
    LaunchedEffect(state.restoringSession, state.connectedToPCloud) {
        if (!state.restoringSession && !startupLoginOffered) {
            startupLoginOffered = true
            accountDialog = !state.connectedToPCloud
        }
        if (state.connectedToPCloud && !loginWasConnected) accountDialog = false
        loginWasConnected = state.connectedToPCloud
    }
    var keyboardHelp by remember {
        mutableStateOf(System.getenv("PROPERPCLOUD_SHOW_KEYBOARD_HELP") == "1")
    }
    var focusTarget by remember { mutableStateOf(DesktopFocusTarget.LIBRARY) }
    var librarySelection by remember { mutableStateOf(0) }
    var queueSelection by remember { mutableStateOf(0) }
    var keyBindings by remember { mutableStateOf(controller.keyBindingsStore.load()) }
    val libraryList = rememberLazyListState()
    val queueList = rememberLazyListState()
    val shortcutFocus = remember { FocusRequester() }
    var typing by remember { mutableStateOf(false) }
    // Key events only travel along the focus path, so something here must hold focus from the start.
    LaunchedEffect(Unit) { shortcutFocus.requestFocus() }
    LaunchedEffect(state.searchExpanded) { if (!state.searchExpanded) typing = false }
    LaunchedEffect(state.currentFolder?.id) {
        librarySelection = 0
        libraryList.scrollToItem(0)
    }
    var warningSerial by remember { mutableStateOf(0) }
    var exitWarning by remember { mutableStateOf(false) }
    SideEffect { backNavigation.observe(state, accountDialog || keyboardHelp) }
    LaunchedEffect(warningSerial) {
        if (warningSerial != 0) {
            delay(BackNavigation.EXIT_INTERVAL_MILLIS)
            exitWarning = false
        }
    }
    val back: () -> Unit = {
        val current = controller.state.value
        when (backNavigation.back(current, accountDialog || keyboardHelp, System.nanoTime() / 1_000_000L)) {
            BackAction.DismissOverlay -> {
                exitWarning = false
                when {
                    keyboardHelp -> keyboardHelp = false
                    accountDialog -> { controller.cancelPCloudLogin(); accountDialog = false }
                    else -> controller.dismissInspection()
                }
            }
            BackAction.CloseSearch -> controller.toggleSearch()
            BackAction.Parent -> current.breadcrumbs.getOrNull(current.breadcrumbs.lastIndex - 1)
                ?.let(controller::navigateTo)
            BackAction.WarnExit -> { exitWarning = true; warningSerial++ }
            BackAction.Exit -> onExit()
            BackAction.Stay, is BackAction.ReturnTo -> Unit
        }
    }
    val backPointerModifier = Modifier.pointerInput(backNavigation) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                event.changes.filter { !it.previousPressed && it.pressed }.forEach {
                    backNavigation.markBackPointer(it.id.value, it.uptimeMillis)
                }
            }
        }
    }
    val dark = SystemColor.window.rgb and 0xff < 128
    val highContrast = System.getenv("PROPERPCLOUD_HIGH_CONTRAST") == "1" ||
        System.getenv("GTK_THEME").orEmpty().contains("HighContrast", ignoreCase = true)
    MaterialTheme(colorScheme = desktopColorScheme(dark, highContrast)) {
        CompositionLocalProvider(
            LocalContextMenuRepresentation provides if (dark) DarkDefaultContextMenuRepresentation else LightDefaultContextMenuRepresentation,
        ) {
        Scaffold(
            modifier = Modifier.fillMaxSize().pointerInput(backNavigation) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        event.changes.filter { !it.previousPressed && it.pressed }.forEach {
                            backNavigation.pointerDown(it.id.value, it.uptimeMillis)
                        }
                    }
                }
            }.focusRequester(shortcutFocus).onPreviewKeyEvent { event ->
                // Commit only on release: holding Alt+Left cannot count as two backs.
                if (event.key == Key.DirectionLeft && event.isAltPressed) {
                    if (event.type == KeyEventType.KeyUp) back()
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (event.key != Key.AltLeft && event.key != Key.AltRight) {
                    backNavigation.interacted()
                    exitWarning = false
                }
                val shortcut = resolveDesktopShortcut(event, focusTarget, accountDialog || keyboardHelp, keyBindings, typing)
                when (shortcut) {
                    DesktopShortcut.PlayPause -> controller.playPause()
                    DesktopShortcut.Next -> controller.next()
                    DesktopShortcut.Previous -> controller.previous()
                    is DesktopShortcut.Seek -> controller.seek(shortcut.deltaMillis)
                    is DesktopShortcut.AdjustVolume -> controller.adjustVolume(shortcut.delta)
                    DesktopShortcut.FocusLibrary -> focusTarget = DesktopFocusTarget.LIBRARY
                    DesktopShortcut.FocusQueue -> focusTarget = DesktopFocusTarget.QUEUE
                    DesktopShortcut.ShowHelp -> keyboardHelp = true
                    is DesktopShortcut.SelectLibrary -> {
                        focusTarget = DesktopFocusTarget.LIBRARY
                        librarySelection = moveSelection(librarySelection, shortcut.delta, desktopVisibleNodes(state).size)
                    }
                    is DesktopShortcut.OpenLibrary -> {
                        val node = desktopVisibleNodes(state).getOrNull(librarySelection) ?: return@onPreviewKeyEvent true
                        when (shortcut.operation) {
                            LibraryKeyboardOperation.OPEN_OR_PLAY -> controller.open(node)
                            LibraryKeyboardOperation.APPEND -> when (node) {
                                is AudioTrack -> controller.enqueue(node)
                                is AudioFolder -> controller.queueFolder(node, QueueOperation.APPEND)
                                is LibraryFile -> controller.inspect(node)
                            }
                            LibraryKeyboardOperation.PLAY_REPLACE -> when (node) {
                                is AudioTrack -> controller.play(node)
                                is AudioFolder -> controller.queueFolder(node, QueueOperation.REPLACE)
                                is LibraryFile -> controller.inspect(node)
                            }
                            LibraryKeyboardOperation.INSPECT -> controller.inspect(node)
                        }
                    }
                    is DesktopShortcut.SelectQueue -> {
                        focusTarget = DesktopFocusTarget.QUEUE
                        queueSelection = moveSelection(queueSelection, shortcut.delta, state.queue.entries.size)
                    }
                    DesktopShortcut.PlayQueueSelection -> state.queue.entries.getOrNull(queueSelection)?.let {
                        controller.playIndex(queueSelection)
                    }
                    DesktopShortcut.RemoveQueueSelection -> if (state.queue.entries.getOrNull(queueSelection) != null) {
                        controller.removeQueue(queueSelection)
                        queueSelection = moveSelection(queueSelection, 0, state.queue.entries.size - 1)
                    }
                    is DesktopShortcut.MoveQueueSelection -> if (state.queue.entries.getOrNull(queueSelection) != null) {
                        val destination = (queueSelection + shortcut.delta).coerceIn(0, state.queue.entries.lastIndex)
                        controller.moveQueue(queueSelection, shortcut.delta)
                        queueSelection = destination
                    }
                    is DesktopShortcut.PageSelection -> if (focusTarget == DesktopFocusTarget.LIBRARY) {
                        librarySelection = moveSelection(
                            librarySelection, shortcut.direction * libraryList.pageSize(), desktopVisibleNodes(state).size,
                        )
                    } else {
                        queueSelection = moveSelection(
                            queueSelection, shortcut.direction * queueList.pageSize(), state.queue.entries.size,
                        )
                    }
                    is DesktopShortcut.SelectEdge -> {
                        val count = if (focusTarget == DesktopFocusTarget.LIBRARY) {
                            desktopVisibleNodes(state).size
                        } else {
                            state.queue.entries.size
                        }
                        val edge = moveSelection(0, if (shortcut.last) count else 0, count)
                        if (focusTarget == DesktopFocusTarget.LIBRARY) librarySelection = edge else queueSelection = edge
                    }
                    DesktopShortcut.ParentFolder -> state.breadcrumbs.getOrNull(state.breadcrumbs.lastIndex - 1)
                        ?.let(controller::navigateTo)
                    DesktopShortcut.LeaveTextField -> shortcutFocus.requestFocus()
                    null -> return@onPreviewKeyEvent false
                }
                true
            }.focusable(),
            topBar = {
                TopAppBar(
                    title = { Text("properpcloud", Modifier.semantics { heading() }) },
                    navigationIcon = {
                        IconButton(onClick = back, modifier = backPointerModifier) {
                            Icon(Icons.Default.KeyboardArrowLeft, "Back (Alt+Left)")
                        }
                    },
                    actions = {
                        TextButton(onClick = { if (state.connectedToPCloud) controller.usePCloud() else accountDialog = true }) { Text("pCloud") }
                        TextButton(onClick = { controller.chooseLocalFolder(recursive = false) }) { Text("Local") }
                        TextButton(onClick = { controller.chooseLocalFolder(recursive = true) }) { Text("Local tree") }
                        IconButton(onClick = { accountDialog = true }) {
                            Icon(if (state.connectedToPCloud) Icons.Default.Logout else Icons.Default.Login, "Account")
                        }
                        IconButton(onClick = controller::openDocumentation) { Icon(Icons.Default.Info, "Documentation") }
                    },
                )
            },
            bottomBar = { PlayerBar(state, controller) },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (state.busy) CircularProgressIndicator(Modifier.fillMaxWidth().height(3.dp))
                AudioTabStrip(state, controller)
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    NavigationPane(state, controller, Modifier.width(250.dp).fillMaxHeight())
                    Divider(Modifier.fillMaxHeight().width(1.dp))
                    LibraryPane(
                        state = state,
                        controller = controller,
                        selectedIndex = librarySelection,
                        keyboardFocused = focusTarget == DesktopFocusTarget.LIBRARY,
                        onSelected = { librarySelection = it; focusTarget = DesktopFocusTarget.LIBRARY; shortcutFocus.requestFocus() },
                        listState = libraryList,
                        onTypingChanged = { typing = it },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    Divider(Modifier.fillMaxHeight().width(1.dp))
                    PrimaryQueuePane(
                        state = state,
                        controller = controller,
                        selectedIndex = queueSelection,
                        keyboardFocused = focusTarget == DesktopFocusTarget.QUEUE,
                        onSelected = { queueSelection = it; focusTarget = DesktopFocusTarget.QUEUE; shortcutFocus.requestFocus() },
                        listState = queueList,
                        modifier = Modifier.widthIn(min = 320.dp, max = 440.dp).fillMaxHeight(),
                        onClear = { controller.clearQueue() },
                    )
                }
                if (state.localWorkbench.active) {
                    Divider()
                    LocalWorkbenchPane(state.localWorkbench, controller)
                }
                if (exitWarning || state.status.isNotBlank()) Surface(tonalElevation = 2.dp) {
                    Text(if (exitWarning) BackNavigation.EXIT_WARNING else state.status, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (accountDialog) AccountDialog(state, controller, onDismiss = { controller.cancelPCloudLogin(); accountDialog = false })
        if (keyboardHelp) {
            KeyboardHelpDialog(
                bindings = keyBindings,
                file = controller.keyBindingsStore.file.toString(),
                onPreset = { keyBindings = controller.keyBindingsStore.selectPreset(it) },
                onDismiss = { keyboardHelp = false },
            )
        }
        }
    }
}

@Composable
private fun AudioTabStrip(state: DesktopUiState, controller: DesktopController) {
    var addDialogOpen by remember { mutableStateOf(false) }
    var editDialogOpen by remember { mutableStateOf(false) }
    val active = state.audioTabs.active
    Surface(tonalElevation = 1.dp) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.audioTabs.tabs.forEach { tab ->
                val playbackLabel = when {
                    tab.definition.id != state.audioTabs.activeTabId -> "stopped"
                    state.playbackLoading -> "loading"
                    state.playback.restartAvailable -> "stopped"
                    state.playback.running && !state.playback.idle && !state.playback.paused -> "playing"
                    state.playback.running && !state.playback.idle -> "paused"
                    else -> "stopped"
                }
                FilterChip(
                    selected = tab.definition.id == state.audioTabs.activeTabId,
                    onClick = { controller.switchAudioTab(tab.definition.id) },
                    label = {
                        Text(
                            buildString {
                                tab.definition.icon?.takeIf(String::isNotBlank)?.let { append(it).append(' ') }
                                append(tab.definition.name)
                                if (playbackLabel != "stopped") append(" · ").append(playbackLabel)
                                if (tab.queue.entries.isNotEmpty()) append(" · ${tab.queue.entries.size}")
                            },
                            maxLines = 1,
                        )
                    },
                )
            }
            IconButton(onClick = { addDialogOpen = true }, enabled = state.audioTabs.tabs.size < MAX_AUDIO_TABS) {
                Icon(Icons.Default.Add, "Add audio tab")
            }
            IconButton(onClick = { editDialogOpen = true }) { Icon(Icons.Default.Edit, "Edit ${active.definition.name} tab") }
            val activeIndex = state.audioTabs.tabs.indexOfFirst { it.definition.id == active.definition.id }
            IconButton(
                onClick = { controller.moveAudioTab(active.definition.id, -1) },
                enabled = activeIndex > 0,
            ) { Icon(Icons.Default.KeyboardArrowLeft, "Move ${active.definition.name} tab left") }
            IconButton(
                onClick = { controller.moveAudioTab(active.definition.id, 1) },
                enabled = activeIndex in 0 until state.audioTabs.tabs.lastIndex,
            ) { Icon(Icons.Default.KeyboardArrowRight, "Move ${active.definition.name} tab right") }
        }
    }
    if (addDialogOpen) {
        AudioTabEditorDialog(
            title = "Add audio tab",
            initialName = "",
            initialRoot = "",
            confirmLabel = "Add",
            onDismiss = { addDialogOpen = false },
            onConfirm = { name, root ->
                addDialogOpen = false
                controller.addAudioTab(name, root)
            },
        )
    }
    if (editDialogOpen) {
        AudioTabEditorDialog(
            title = "Edit ${active.definition.name}",
            initialName = active.definition.name,
            initialRoot = active.definition.rootPath,
            confirmLabel = "Save",
            canDelete = state.audioTabs.tabs.size > 1,
            onDelete = {
                editDialogOpen = false
                controller.removeAudioTab(active.definition.id)
            },
            onDismiss = { editDialogOpen = false },
            onConfirm = { name, root ->
                editDialogOpen = false
                controller.updateAudioTab(active.definition.id, name, root)
            },
        )
    }
}

@Composable
private fun AudioTabEditorDialog(
    title: String,
    initialName: String,
    initialRoot: String,
    confirmLabel: String,
    canDelete: Boolean = false,
    onDelete: () -> Unit = {},
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var root by remember(initialRoot) { mutableStateOf(initialRoot) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    root,
                    { root = it },
                    label = { Text("pCloud root path") },
                    supportingText = { Text("Relative path; leave blank for the library root") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(name, root) }, enabled = name.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = {
            Row {
                if (canDelete) TextButton(onClick = onDelete) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun LocalWorkbenchPane(
    state: DesktopLocalWorkbenchUiState,
    controller: DesktopController,
) {
    var selected by remember(state.sessionRevision, state.proposals) {
        mutableStateOf(
            state.proposals.filter(DesktopLocalTagProposal::autoPreselected).fold(emptySet<DesktopLocalTagProposal>()) { accepted, proposal ->
                accepted.filterNot { it.nodeId == proposal.nodeId && it.field == proposal.field }.toSet() + proposal
            },
        )
    }
    var recursiveTagOptIn by remember(state.sessionRevision) { mutableStateOf(false) }
    var recursivePlaylistOptIn by remember(state.sessionRevision) { mutableStateOf(false) }
    var onePlaylistPerAlbum by remember(state.sessionRevision) { mutableStateOf(false) }
    var playlistOrder by remember(state.sessionRevision) { mutableStateOf(FolderPlaylistOrder.TAG_TRACK_NUMBER) }
    var orderMenu by remember { mutableStateOf(false) }
    var confirmTagWrite by remember { mutableStateOf(false) }
    var confirmPlaylistWrite by remember { mutableStateOf(false) }
    var confirmTagRollback by remember { mutableStateOf(false) }
    val live = state.hostState == LocalFolderWorkbenchWatchState.LIVE && !state.recoveryRequired

    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).semantics {
                    stateDescription = if (state.recoveryRequired) {
                        "Recovery required before additional metadata writes"
                    } else {
                        "${state.hostState.name.lowercase().replace('_', ' ')} at revision ${state.sessionRevision}"
                    }
                },
            ) {
                Text(
                    "Local metadata workbench",
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "${state.hostState.name.lowercase().replace('_', '-')} · revision ${state.sessionRevision} · ${state.fileCount} audio file(s)",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (state.recoveryRequired) {
                    Text(
                        "Recovery required: further tag and playlist writes are disabled until the interrupted outcome is resolved or explicitly abandoned by closing this selected-root session.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(state.message, style = MaterialTheme.typography.labelSmall)
                state.operationLabel?.let { label ->
                    Text(
                        "$label · ${state.operationCompleted}/${state.operationTotal}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = controller::refreshLocalWorkbench) { Text("Reconcile") }
                if (state.rollbackAvailableCount > 0) {
                    OutlinedButton(onClick = { confirmTagRollback = true }) {
                        Text("Rollback latest (${state.rollbackAvailableCount})")
                    }
                }
            }
        }

        if (state.tagOutcomes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Tag apply and recovery results", Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
            LazyColumn(Modifier.fillMaxWidth().height(92.dp)) {
                itemsIndexed(
                    state.tagOutcomes,
                    key = { index, outcome -> "${outcome.filename}:${outcome.status}:$index" },
                ) { _, outcome ->
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).semantics(mergeDescendants = true) {
                            contentDescription = buildString {
                                append("Tag result ${outcome.filename}. ${outcome.status.name.lowercase().replace('_', ' ')}. ")
                                append(outcome.message)
                                if (outcome.rollbackAvailable) append(" Guarded rollback available.")
                            }
                            stateDescription = outcome.status.name.lowercase().replace('_', ' ')
                        },
                    ) {
                        Text("${outcome.filename} · ${outcome.status.name.lowercase().replace('_', '-')}", style = MaterialTheme.typography.bodySmall)
                        Text(outcome.message, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        if (state.proposals.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Review local proposals", Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
            LazyColumn(Modifier.fillMaxWidth().height(120.dp)) {
                itemsIndexed(
                    state.proposals,
                    key = { _, proposal -> "${proposal.nodeId.value}:${proposal.field}:${proposal.ruleId}" },
                ) { _, proposal ->
                    val checked = proposal in selected
                    Row(
                        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                            contentDescription = buildString {
                                append("${proposal.filename}, ${proposal.field}. Current ${proposal.currentValue ?: "empty"}. Proposed ${proposal.proposedValue ?: "empty"}. Rule ${proposal.ruleId}.")
                                if (proposal.warnings.isNotEmpty()) append(" Warning: ${proposal.warnings.joinToString("; ")}")
                            }
                            stateDescription = if (checked) "Selected for review" else "Not selected for review"
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { enabled ->
                                selected = if (enabled) {
                                    selected.filterNot { it.nodeId == proposal.nodeId && it.field == proposal.field }.toSet() + proposal
                                } else {
                                    selected - proposal
                                }
                            },
                        )
                        Column(Modifier.weight(1f)) {
                            Text("${proposal.filename} · ${proposal.field}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Earlier: ${proposal.currentValue?.takeUnless(String::isBlank) ?: "Empty"} · " +
                                    "Later: ${proposal.proposedValue?.takeUnless(String::isBlank) ?: "Empty (proposed removal)"}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text("Rule ${proposal.ruleId} · confidence ${proposal.confidence}", style = MaterialTheme.typography.labelSmall)
                            proposal.warnings.forEach { warning ->
                                Text("Warning: $warning", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.recursiveScope) {
                    Row(
                        Modifier.semantics(mergeDescendants = true) {
                            contentDescription = "Allow recursive tag plan"
                            stateDescription = if (recursiveTagOptIn) "Selected" else "Not selected"
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = recursiveTagOptIn, onCheckedChange = { recursiveTagOptIn = it })
                        Text("Allow recursive tag plan", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { controller.reviewLocalTags(selected, state.sessionRevision, recursiveTagOptIn) },
                        enabled = live && selected.isNotEmpty(),
                    ) { Text("Review selected") }
                    OutlinedButton(
                        onClick = controller::dryRunReviewedLocalTags,
                        enabled = live && state.reviewedTagCount > 0,
                    ) { Text("Dry run") }
                    Button(
                        onClick = { confirmTagWrite = true },
                        enabled = live && state.tagDryRunReady,
                    ) { Text("Apply reviewed tags") }
                }
            }
        }

        state.tagReview?.let { review ->
            Spacer(Modifier.height(8.dp))
            Text(
                "Frozen Earlier / Later review",
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                "Revision ${review.revision} · ${review.changedFieldCount} changed field(s)" +
                    if (review.hasDestructiveChanges) " · includes destructive removal" else "",
                style = MaterialTheme.typography.labelSmall,
            )
            LazyColumn(Modifier.fillMaxWidth().height(180.dp)) {
                itemsIndexed(review.files, key = { _, file -> file.nodeId.value }) { _, file ->
                    ElevatedCard(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Column(Modifier.fillMaxWidth().padding(8.dp)) {
                            Text(file.relativePath, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            file.fields.forEach { field ->
                                Column(
                                    Modifier.fillMaxWidth().padding(top = 5.dp).semantics(mergeDescendants = true) {
                                        contentDescription = buildString {
                                            append("${file.relativePath}, ${field.field}. ")
                                            append("Earlier ${tagReviewValueLabel(field.earlier)}. ")
                                            append("Later ${tagReviewValueLabel(field.later)}. ")
                                            append("${tagTransitionLabel(field.transition)}. Rule ${field.ruleId}. ")
                                            append("Confidence ${field.confidence}.")
                                            if (field.conflictsWithExistingValue) append(" Conflicts with existing value.")
                                            if (field.warnings.isNotEmpty()) append(" Warning: ${field.warnings.joinToString("; ")}")
                                        }
                                        stateDescription = tagTransitionLabel(field.transition)
                                    },
                                ) {
                                    Text("${field.field} · ${tagTransitionLabel(field.transition)}", style = MaterialTheme.typography.labelSmall)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Earlier", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            Text(tagReviewValueLabel(field.earlier), style = MaterialTheme.typography.bodySmall)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text("Later", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (field.transition == FolderTagReviewTransition.REMOVAL_TO_EMPTY) {
                                                    "Empty — will remove value"
                                                } else {
                                                    tagReviewValueLabel(field.later)
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                    Text("Rule ${field.ruleId} · confidence ${field.confidence}", style = MaterialTheme.typography.labelSmall)
                                    Text(field.explanation, style = MaterialTheme.typography.labelSmall)
                                    if (field.conflictsWithExistingValue) {
                                        Text("Conflict: existing embedded value will change only after confirmation.", style = MaterialTheme.typography.labelSmall)
                                    }
                                    field.warnings.forEach { warning -> Text("Warning: $warning", style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    OutlinedButton(onClick = { orderMenu = true }, enabled = live) { Text("Playlist: ${playlistOrderLabel(playlistOrder)}") }
                    DropdownMenu(expanded = orderMenu, onDismissRequest = { orderMenu = false }) {
                        FolderPlaylistOrder.values().forEach { order ->
                            DropdownMenuItem(
                                text = { Text(playlistOrderLabel(order)) },
                                onClick = { playlistOrder = order; orderMenu = false },
                            )
                        }
                    }
                }
                if (state.recursiveScope) {
                    Row(
                        Modifier.semantics(mergeDescendants = true) {
                            contentDescription = "Recursive playlists"
                            stateDescription = if (recursivePlaylistOptIn) "Selected" else "Not selected"
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = recursivePlaylistOptIn, onCheckedChange = { recursivePlaylistOptIn = it }, enabled = live)
                        Text("Recursive playlists", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        Modifier.semantics(mergeDescendants = true) {
                            contentDescription = "One playlist per album"
                            stateDescription = if (onePlaylistPerAlbum) "Selected" else "Not selected"
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = onePlaylistPerAlbum, onCheckedChange = { onePlaylistPerAlbum = it }, enabled = live)
                        Text("One per album", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        controller.reviewLocalPlaylist(
                            recursivePlaylistOptIn = recursivePlaylistOptIn,
                            onePlaylistPerAlbum = onePlaylistPerAlbum,
                            order = playlistOrder,
                        )
                    },
                    enabled = live,
                ) { Text("Review playlist") }
                Button(
                    onClick = { confirmPlaylistWrite = true },
                    enabled = live && state.playlistReview != null,
                ) { Text("Write reviewed playlist") }
            }
        }
        state.playlistReview?.let { review ->
            Spacer(Modifier.height(6.dp))
            Text(
                "Exact playlist checkpoint · revision ${review.revision} · ${playlistOrderLabel(review.order)}",
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.labelLarge,
            )
            LazyColumn(Modifier.fillMaxWidth().height(160.dp)) {
                itemsIndexed(review.files, key = { _, file -> file.targetRelativePath }) { _, file ->
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {
                            contentDescription = "Playlist target ${file.targetRelativePath}. Exact final content: ${file.finalLines.joinToString(". ")}"
                        },
                    ) {
                        Text("Target ${file.targetRelativePath}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        file.finalLines.forEach { line -> Text(line, style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
            Text("Reviewing writes zero playlist bytes; Write reviewed playlist revalidates this exact checkpoint first.", style = MaterialTheme.typography.labelSmall)
        }
    }

    if (confirmTagWrite) {
        AlertDialog(
            onDismissRequest = { confirmTagWrite = false },
            title = { Text("Replace reviewed tag bytes?") },
            text = { Text("The dry run passed for the frozen Earlier / Later review at revision ${state.tagReview?.revision ?: state.sessionRevision}. Only those exact reviewed fields and hashes will be applied; watcher reconciliation runs afterwards.") },
            confirmButton = {
                Button(onClick = { confirmTagWrite = false; controller.applyReviewedLocalTags(confirmWrite = true) }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { confirmTagWrite = false }) { Text("Cancel") } },
        )
    }
    if (confirmTagRollback) {
        AlertDialog(
            onDismissRequest = { confirmTagRollback = false },
            title = { Text("Restore the latest verified original bytes?") },
            text = { Text("Rollback is allowed only while the current file still matches the exact previously verified apply result. A later external edit causes a conflict instead of being overwritten.") },
            confirmButton = {
                Button(onClick = { confirmTagRollback = false; controller.rollbackLatestLocalTag(confirmRollback = true) }) { Text("Rollback") }
            },
            dismissButton = { TextButton(onClick = { confirmTagRollback = false }) { Text("Cancel") } },
        )
    }
    if (confirmPlaylistWrite) {
        AlertDialog(
            onDismissRequest = { confirmPlaylistWrite = false },
            title = { Text("Write reviewed playlist?") },
            text = { Text("Only the exact revision-bound playlist review will be materialized inside the selected local root.") },
            confirmButton = {
                Button(onClick = { confirmPlaylistWrite = false; controller.materializeReviewedLocalPlaylist(confirmWrite = true) }) { Text("Write playlist") }
            },
            dismissButton = { TextButton(onClick = { confirmPlaylistWrite = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun KeyboardHelpDialog(
    bindings: KeyBindings,
    file: String,
    onPreset: (KeyPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keyboard controls") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KeyPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = bindings.preset == preset,
                            onClick = { onPreset(preset) },
                            label = { Text("${preset.id.replaceFirstChar(Char::uppercase)} keys") },
                        )
                    }
                }
                KeyAction.entries.forEach { action ->
                    val keys = bindings.text[action].orEmpty()
                    if (keys.isNotEmpty()) Text("${keys.joinToString(" / ")} · ${action.label.lowercase()}")
                }
                bindings.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("Customize in $file (read at startup)", style = MaterialTheme.typography.labelSmall)
                Text("Esc · leave the search field")
                Text("Ctrl+L · focus library")
                Text("Ctrl+Q · focus queue")
                Text("Space · play/pause")
                Text("←/→ · seek 30 seconds")
                Text("↑/↓ · volume ±5%")
                Text("Ctrl+↑/↓ · select an item in the focused pane")
                Text("Enter · open/play selected item")
                Text("Shift+Enter · append selected library item")
                Text("Ctrl+Enter · replace queue and play")
                Text("Alt+Enter · inspect selected library item")
                Text("Alt+↑/↓ · move selected queue item")
                Text("Delete · remove selected queue item")
                Text("Ctrl+←/→ · previous/next")
                Text("All queue operations have non-drag alternatives.", fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun NavigationPane(state: DesktopUiState, controller: DesktopController, modifier: Modifier) {
    Column(modifier.padding(12.dp)) {
        Text(state.audioTabs.active.definition.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(state.breadcrumbs) { index, folder ->
                Surface(
                    tonalElevation = if (index == state.breadcrumbs.lastIndex) 2.dp else 0.dp,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().clickable { controller.navigateTo(folder) },
                ) {
                    Row(Modifier.padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Folder, null)
                        Spacer(Modifier.width(8.dp))
                        Text(folder.name, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Inspector", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        LazyColumn {
            state.inspection.forEach { (name, value) ->
                item {
                    Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(value.ifBlank { "—" }, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(7.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Playback history", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = state.playbackHistoryEnabled,
                onCheckedChange = controller::setPlaybackHistoryEnabled,
            )
            Text("Keep bounded history", style = MaterialTheme.typography.bodySmall)
        }
        if (state.playbackHistoryEnabled) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(25, 100, 250).forEach { retention ->
                    FilterChip(
                        selected = state.playbackHistoryRetention == retention,
                        onClick = { controller.setPlaybackHistoryRetention(retention) },
                        label = { Text(retention.toString()) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private data class LibraryAction(val label: String, val run: () -> Unit)

/** One list behind both the row's menu button and its right-click menu. */
private fun libraryActions(node: MediaNode, progress: PlaybackProgress?, controller: DesktopController) = buildList {
    when (node) {
        is AudioTrack -> {
            if (progress != null && !progress.completed && progress.positionMillis > 0) {
                add(LibraryAction("Resume at ${formatDuration(progress.positionMillis)}") { controller.play(node) })
            }
            add(LibraryAction("Play (replace queue)") { controller.play(node) })
            add(LibraryAction("Play after current") { controller.enqueue(node, QueueOperation.PLAY_NEXT) })
            add(LibraryAction("Add to queue") { controller.enqueue(node) })
        }
        is AudioFolder -> {
            add(LibraryAction("Open") { controller.open(node) })
            add(LibraryAction("Play (replace queue)") { controller.queueFolder(node, QueueOperation.REPLACE) })
            add(LibraryAction("Play after current") { controller.queueFolder(node, QueueOperation.PLAY_NEXT) })
            add(LibraryAction("Add to queue") { controller.queueFolder(node, QueueOperation.APPEND) })
            add(LibraryAction("Play only this folder's tracks") { controller.enqueueFolder(node, false, QueueOperation.REPLACE) })
            add(LibraryAction("Add all subfolders now") { controller.enqueueFolder(node, true, QueueOperation.APPEND) })
        }
        is LibraryFile -> Unit
    }
    add(LibraryAction("Download…") { controller.download(node) })
    add(LibraryAction("Inspect") { controller.inspect(node) })
}

@Composable
private fun LibraryPane(
    state: DesktopUiState,
    controller: DesktopController,
    selectedIndex: Int,
    keyboardFocused: Boolean,
    onSelected: (Int) -> Unit,
    listState: LazyListState,
    onTypingChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val visibleNodes = desktopVisibleNodes(state)
    var sortMenu by remember { mutableStateOf(false) }
    Column(modifier.padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(state.currentFolder?.name ?: "Library", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            }
            state.currentFolder?.let { folder ->
                FilledTonalButton(onClick = { controller.queueFolder(folder, QueueOperation.REPLACE) }) {
                    Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Play folder")
                }
            }
            if (state.downloading) TextButton(onClick = controller::cancelDownload) { Text("Cancel download") }
            Box {
                OutlinedButton(onClick = { sortMenu = true }) { Text("Sort: ${desktopSortLabel(state.sortKey)}") }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    listOf(
                        TrackSortKey.NATURAL_FILENAME,
                        TrackSortKey.MODIFIED_TIME,
                        TrackSortKey.SIZE,
                        TrackSortKey.TAGGED_TITLE,
                        TrackSortKey.DISC_THEN_TRACK,
                    ).forEach { key ->
                        DropdownMenuItem(
                            text = { Text(desktopSortLabel(key)) },
                            onClick = { sortMenu = false; controller.setSort(key) },
                        )
                    }
                }
            }
            IconButton(onClick = controller::toggleSearch) {
                Icon(
                    if (state.searchExpanded) Icons.Default.Close else Icons.Default.Search,
                    if (state.searchExpanded) "Close filename search" else "Search filenames",
                )
            }
        }
        if (state.searchExpanded) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = controller::updateSearchQuery,
                modifier = Modifier.fillMaxWidth().onFocusChanged { onTypingChanged(it.isFocused) },
                singleLine = true,
                label = { Text("Search ${state.audioTabs.active.definition.name}") },
                placeholder = { Text("Type at least 3 characters") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SearchMatchType.entries.forEach { type ->
                    FilterChip(
                        selected = type in state.searchMatchTypes,
                        onClick = { controller.toggleSearchMatchType(type) },
                        label = { Text(desktopSearchTypeLabel(type)) },
                    )
                }
            }
            if (state.searchBusy) CircularProgressIndicator(Modifier.height(20.dp).width(20.dp))
            if (state.searchQuery.isNotEmpty() && state.searchQuery.trim().length < 3) {
                Text("Enter at least 3 characters; pCloud search stays inside this tab's root tree.", style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(Modifier.height(12.dp))
        FollowSelection(listState, selectedIndex, visibleNodes.size)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().padding(end = 12.dp), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.searchExpanded && state.searchQuery.trim().length >= 3 && !state.searchBusy && visibleNodes.isEmpty()) {
                    item { Text("No matching filenames", style = MaterialTheme.typography.bodyMedium) }
                }
                itemsIndexed(visibleNodes, key = { _, node -> node.sourceId.value + node.id.value }) { index, node ->
                    var menu by remember(node.id) { mutableStateOf(false) }
                    val keyboardSelected = keyboardFocused && index == selectedIndex
                    val currentTrack = state.queue.current?.track
                    val isCurrentTrack = node is AudioTrack && currentTrack?.sourceId == node.sourceId && currentTrack.id == node.id
                    val progress = if (node is AudioTrack) state.progressByNodeId[node.id] else null
                    val actions = libraryActions(node, progress, controller)
                    ContextMenuArea(items = { actions.map { ContextMenuItem(it.label, it.run) } }) {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth()
                            .semantics {
                                selected = keyboardSelected
                                stateDescription = if (keyboardSelected) "Keyboard selected" else "Not selected"
                                contentDescription = when (node) {
                                    is AudioFolder -> "Folder ${node.name}"
                                    is AudioTrack -> "Track ${node.name}"
                                    is LibraryFile -> if (node.kind == LibraryFileKind.PLAYLIST) "Playlist file ${node.name}" else "File ${node.name}"
                                }
                            }
                            .combinedClickable(
                            onClick = { onSelected(index); controller.inspect(node) },
                            onDoubleClick = { onSelected(index); controller.open(node) },
                            onLongClick = { onSelected(index); menu = true },
                        ),
                    ) {
                        Row(
                            Modifier.fillMaxWidth()
                                .background(
                                    when {
                                        keyboardFocused && index == selectedIndex -> MaterialTheme.colorScheme.secondaryContainer
                                        isCurrentTrack -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surface
                                    },
                                )
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                when (node) {
                                    is AudioFolder -> Icons.Default.Folder
                                    is AudioTrack -> if (isCurrentTrack) Icons.Default.PlayArrow else Icons.Default.LibraryMusic
                                    is LibraryFile -> Icons.Default.Description
                                },
                                null,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(node.name, fontWeight = FontWeight.Medium)
                                if (node is AudioTrack) {
                                    Text(
                                        listOfNotNull(
                                            node.taggedTitle,
                                            node.durationMillis?.let(::formatDuration),
                                            node.sizeBytes?.let(::formatBytes),
                                            node.name.substringAfterLast('.', "audio").uppercase(),
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    progress?.let { saved ->
                                        val percent = saved.durationMillis?.takeIf { it > 0 }
                                            ?.let { ((saved.positionMillis * 100) / it).coerceIn(0, 100) }
                                        Text(
                                            buildString {
                                                append("Last played ").append(formatLastPlayed(saved.observedAtEpochMillis))
                                                if (percent != null) append(" · $percent%")
                                                append(" · ").append(formatDuration(saved.positionMillis))
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                        )
                                    }
                                } else if (node is LibraryFile) {
                                    Text(if (node.kind == LibraryFileKind.PLAYLIST) "Playlist file" else "File", style = MaterialTheme.typography.bodySmall)
                                }
                                if (keyboardSelected) {
                                    Text("Selected", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (node !is LibraryFile) {
                                IconButton(onClick = {
                                    when (node) {
                                        is AudioTrack -> controller.play(node)
                                        is AudioFolder -> controller.queueFolder(node, QueueOperation.REPLACE)
                                        is LibraryFile -> Unit
                                    }
                                }) { Icon(Icons.Default.PlayArrow, "Play ${node.name} (replaces queue)") }
                                IconButton(onClick = {
                                    when (node) {
                                        is AudioTrack -> controller.enqueue(node)
                                        is AudioFolder -> controller.queueFolder(node, QueueOperation.APPEND)
                                        is LibraryFile -> Unit
                                    }
                                }) { Icon(Icons.Default.PlaylistAdd, "Add ${node.name} to queue") }
                            }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Actions for ${node.name}") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    actions.forEach { action ->
                                        DropdownMenuItem({ Text(action.label) }, onClick = { menu = false; action.run() })
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
            ListScrollbar(listState)
        }
    }
}

@Composable
private fun PlayerBar(state: DesktopUiState, controller: DesktopController) {
    val current = state.queue.current?.track
    val tab = state.audioTabs.active
    var sleepMenuOpen by remember { mutableStateOf(false) }
    var volume by remember(tab.definition.id, tab.volume) { mutableStateOf(tab.volume) }
    Surface(shadowElevation = 8.dp) {
        Column(
            Modifier.fillMaxWidth()
                .semantics {
                    contentDescription = current?.let { "Player for ${it.name}" } ?: "Player with no selected track"
                    stateDescription = when {
                        current == null -> "Nothing playing"
                        state.playback.restartAvailable -> "Playback failed; restart available"
                        state.playback.paused -> "Paused"
                        else -> "Playing"
                    }
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val duration = state.playback.durationMillis ?: current?.durationMillis ?: 0
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(260.dp)) {
                    if (current != null) {
                        Text(current.taggedTitle ?: current.filenameStem, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (current.name != (current.taggedTitle ?: current.filenameStem)) Text(current.name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
                IconButton(onClick = controller::previous) { Icon(Icons.Default.SkipPrevious, "Previous") }
                IconButton(onClick = controller::playPause) { Icon(if (state.playback.paused) Icons.Default.PlayArrow else Icons.Default.Pause, "Play or pause") }
                if (state.playback.restartAvailable) {
                    IconButton(onClick = controller::restartPlayer) {
                        Icon(Icons.Default.Refresh, "Restart player and resume")
                    }
                }
                IconButton(onClick = controller::next) { Icon(Icons.Default.SkipNext, "Next") }
                IconButton(onClick = { controller.seek(-30_000) }) { Icon(Icons.Default.KeyboardArrowLeft, "Back 30 seconds") }
                IconButton(onClick = { controller.seek(30_000) }) { Icon(Icons.Default.KeyboardArrowRight, "Forward 30 seconds") }
                Slider(
                    value = state.playback.positionMillis.coerceAtMost(duration).toFloat(),
                    onValueChange = { controller.seekAbsolute(it.toLong()) },
                    valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                    enabled = current != null,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Text(
                    "${formatDuration(state.playback.positionMillis)} / ${formatDuration(duration)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (current != null && dev.fkr.properpcloud.core.model.LongFormPlaybackPolicy.isLongForm(duration)) {
                FineSeekFader(
                    positionMillis = state.playback.positionMillis,
                    durationMillis = duration,
                    onSeek = controller::seekAbsolute,
                )
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Speed", style = MaterialTheme.typography.labelMedium)
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 2.5f, 3f).forEach { speed ->
                    FilterChip(
                        selected = kotlin.math.abs(tab.playbackSpeed - speed) < 0.01f,
                        onClick = { controller.setPlaybackSpeed(speed) },
                        label = { Text(if (speed % 1f == 0f) "${speed.toInt()}×" else "$speed×") },
                    )
                }
                Text("Vol ${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = volume,
                    onValueChange = { volume = it },
                    onValueChangeFinished = { controller.setVolume(volume) },
                    valueRange = 0f..1f,
                    modifier = Modifier.width(130.dp),
                )
                FilterChip(selected = tab.shuffle, onClick = controller::toggleShuffle, label = { Text("Shuffle") })
                FilterChip(
                    selected = tab.repeatMode != dev.fkr.properpcloud.core.model.PlayerRepeatMode.OFF,
                    onClick = controller::cycleRepeatMode,
                    label = { Text("Repeat ${tab.repeatMode.name.lowercase()}") },
                )
                Box {
                    OutlinedButton(onClick = { sleepMenuOpen = true }) {
                        Text(if (state.sleepTimerEndsAtEpochMillis == null) "Sleep" else "Sleep active")
                    }
                    DropdownMenu(expanded = sleepMenuOpen, onDismissRequest = { sleepMenuOpen = false }) {
                        listOf(15, 30, 45, 60, 90, 120).forEach { minutes ->
                            DropdownMenuItem(
                                text = { Text("Stop after $minutes min") },
                                onClick = { sleepMenuOpen = false; controller.setSleepTimer(minutes) },
                            )
                        }
                        if (state.sleepTimerEndsAtEpochMillis != null) {
                            DropdownMenuItem(
                                text = { Text("Cancel timer") },
                                onClick = { sleepMenuOpen = false; controller.setSleepTimer(null) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pitch-bend style fine seek for long-form media: the knob rests in the centre (current position)
 * and spans -10 % .. +10 % of the full length; releasing jumps to the target and the knob springs back.
 */
@Composable
private fun FineSeekFader(positionMillis: Long, durationMillis: Long, onSeek: (Long) -> Unit) {
    var fader by remember { mutableStateOf(0f) }
    var anchor by remember { mutableStateOf<Long?>(null) }
    val base = anchor ?: positionMillis
    val target = dev.fkr.properpcloud.core.model.PrecisionSeek.targetPositionMillis(base, durationMillis, fader)
    val span = dev.fkr.properpcloud.core.model.PrecisionSeek.spanMillis(durationMillis)
    Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("−${formatDuration(span)}", style = MaterialTheme.typography.labelSmall)
        Slider(
            value = fader,
            onValueChange = {
                if (anchor == null) anchor = positionMillis
                fader = it
            },
            onValueChangeFinished = {
                if (anchor != null) onSeek(target)
                anchor = null
                fader = 0f
            },
            valueRange = -1f..1f,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics {
                contentDescription = "Fine seek, up to ${formatDuration(span)} back or forward"
            },
        )
        Text(
            if (anchor != null) "→ ${formatDuration(target)}" else "Fine seek ±10%",
            style = MaterialTheme.typography.labelMedium,
        )
        Text("+${formatDuration(span)}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun AccountDialog(state: DesktopUiState, controller: DesktopController, onDismiss: () -> Unit) {
    if (state.connectedToPCloud) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("pCloud account") },
            text = { Text("The session token is stored in the desktop Secret Service. Disconnect removes it locally.") },
            confirmButton = { Button(onClick = { controller.disconnectPCloud(); onDismiss() }) { Text("Disconnect") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        )
        return
    }
    var clientId by remember { mutableStateOf(controller.pCloudOAuthClientId) }
    var directLogin by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var revealPassword by remember { mutableStateOf(false) }
    var region by remember { mutableStateOf(PCloudAccountRegion.EUROPE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign in to pCloud") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!directLogin) {
                    if (controller.pCloudOAuthClientId.isBlank()) {
                        OutlinedTextField(
                            clientId, { clientId = it }, label = { Text("Public application ID") },
                            singleLine = true, enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TextButton(onClick = { directLogin = true }, enabled = !state.busy) { Text("Password sign-in (fallback)") }
                } else {
                    Text("Password sign-in may not support additional verification.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PCloudAccountRegion.entries.forEach { candidate ->
                            OutlinedButton(onClick = { region = candidate }, enabled = !state.busy && region != candidate) {
                                Text(candidate.displayName)
                            }
                        }
                    }
                    OutlinedTextField(email, { email = it }, label = { Text("Account email") },
                        singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it }, label = { Text("Password") },
                        singleLine = true, enabled = !state.busy,
                        visualTransformation = if (revealPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { revealPassword = !revealPassword }) {
                                Icon(if (revealPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    if (revealPassword) "Hide password" else "Show password")
                            }
                        }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { password = ""; revealPassword = false; directLogin = false },
                        enabled = !state.busy) { Text("Use browser sign-in") }
                }
                if (state.status.isNotBlank()) Text(state.status, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (directLogin) {
                    val secret = password.toCharArray()
                    password = ""
                    revealPassword = false
                    controller.connectPCloud(email, secret, region)
                } else controller.connectPCloudOAuth(clientId.trim())
            }, enabled = !state.busy && !state.restoringSession &&
                (if (directLogin) email.isNotBlank() && password.isNotEmpty() else clientId.isNotBlank())) {
                Text(if (state.busy) "Signing in…" else if (directLogin) "Sign in" else "Sign in with browser")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun desktopColorScheme(dark: Boolean, highContrast: Boolean) = when {
    highContrast -> darkColorScheme(
        primary = Color.White,
        onPrimary = Color.Black,
        secondary = Color.Yellow,
        onSecondary = Color.Black,
        background = Color.Black,
        onBackground = Color.White,
        surface = Color.Black,
        onSurface = Color.White,
        surfaceVariant = Color(0xff202020),
        onSurfaceVariant = Color.White,
        secondaryContainer = Color(0xff303030),
        onSecondaryContainer = Color.White,
        outline = Color.White,
    )
    dark -> darkColorScheme()
    else -> lightColorScheme()
}

private fun formatDuration(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1_000).coerceAtLeast(0)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
