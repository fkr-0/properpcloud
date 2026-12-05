package dev.fkr.properpcloud.desktop

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import dev.fkr.properpcloud.core.model.AudioFolder
import dev.fkr.properpcloud.core.model.AudioTrack
import dev.fkr.properpcloud.core.model.FolderQueueAssembler
import dev.fkr.properpcloud.core.model.LibrarySearch
import dev.fkr.properpcloud.core.model.LibrarySearchRequest
import dev.fkr.properpcloud.core.model.NodeId
import dev.fkr.properpcloud.core.model.PlaybackProgress
import dev.fkr.properpcloud.core.model.PlaybackQueue
import dev.fkr.properpcloud.core.model.SearchMatchType
import dev.fkr.properpcloud.core.model.SourceId
import dev.fkr.properpcloud.desktop.data.DesktopDemoAudioSource
import dev.fkr.properpcloud.desktop.data.SqliteStateRepository
import dev.fkr.properpcloud.desktop.mpris.MprisActions
import dev.fkr.properpcloud.desktop.mpris.MprisService
import dev.fkr.properpcloud.desktop.mpris.MprisSnapshot
import dev.fkr.properpcloud.desktop.platform.XdgPaths
import dev.fkr.properpcloud.desktop.playback.MpvController
import dev.fkr.properpcloud.desktop.playback.MpvState
import dev.fkr.properpcloud.server.ServerCli
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.awt.SystemTray
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.nio.file.Files
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    if (args.firstOrNull() == "library") {
        val exitCode = ServerCli.run(args)
        if (exitCode != 0) exitProcess(exitCode)
        return
    }
    if (playlistCliRequested(args)) {
        val exitCode = runPlaylistCli(args)
        if (exitCode != 0) exitProcess(exitCode)
        return
    }
    argumentValue(args, "--local-tag-recovery-kill-smoke")?.let { selectedRoot ->
        runLocalTagRecoveryPreKillSmoke(selectedRoot)
        return
    }
    argumentValue(args, "--local-tag-recovery-restart-smoke")?.let { selectedRoot ->
        runLocalTagRecoveryRestartSmoke(selectedRoot)
        return
    }
    if (args.contains("--locked-keyring-smoke")) {
        runLockedKeyringSmoke()
        return
    }
    if (args.contains("--sleep-monitor-smoke")) {
        runSleepMonitorSmoke()
        return
    }
    if (args.contains("--mpris-control-smoke")) {
        runMprisControlSmoke()
        return
    }
    if (args.contains("--mpris-smoke")) {
        runMprisSmoke()
        return
    }
    if (args.contains("--smoke")) {
        runDesktopSmoke()
        return
    }
    if (args.contains("--crash-recovery-smoke")) {
        runCrashRecoverySmoke()
        return
    }
    if (args.contains("--resilience-soak")) {
        runResilienceSoak()
        return
    }
    launchDesktop()
}

private fun argumentValue(args: Array<String>, name: String): String? {
    val index = args.indexOf(name)
    if (index < 0) return null
    return args.getOrNull(index + 1) ?: error("$name requires one directory argument")
}

private fun runCrashRecoverySmoke() = runBlocking {
    val root = Files.createTempDirectory("properpcloud-crash-recovery-")
    val paths = XdgPaths(root.resolve("config"), root.resolve("data"), root.resolve("cache"), root.resolve("runtime")).create()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val source = DesktopDemoAudioSource(paths.cache.resolve("media"))
    val repository = SqliteStateRepository(paths.data.resolve("state.db"))
    val mpv = MpvController(paths.runtime, scope, extraArguments = listOf("--ao=null"))
    try {
        val folder = source.list(source.root.id).filterIsInstance<AudioFolder>().first()
        val queue = PlaybackQueue(entries = FolderQueueAssembler(source).build(folder.id, recursive = true).entries, currentIndex = 0)
        val track = requireNotNull(queue.current).track
        repository.saveQueue(queue)
        mpv.load(source.resolveStream(track.id))
        awaitSmokeCondition("initial mpv playback", attempts = 40, delayMillis = 50) {
            mpv.state.value.running && mpv.state.value.positionMillis > 0
        }
        val before = mpv.state.value.positionMillis.coerceAtLeast(0)
        repository.saveProgress(PlaybackProgress(track.sourceId, track.id, before, track.durationMillis, 1f, System.currentTimeMillis()))
        mpv.terminateProcessForSmoke()
        awaitSmokeCondition("unexpected mpv exit", attempts = 80, delayMillis = 25) {
            mpv.state.value.unexpectedExit
        }
        check(mpv.state.value.unexpectedExit && mpv.state.value.restartAvailable) { "unexpected mpv exit was not detected" }
        check(mpv.state.value.resumeAfterRestart) { "active playback did not retain automatic-resume intent" }
        val persisted = requireNotNull(repository.loadProgress(track.sourceId, track.id))
        mpv.load(source.resolveStream(track.id), persisted.positionMillis)
        awaitSmokeCondition("automatic mpv restart primitives", attempts = 80, delayMillis = 25) {
            mpv.state.value.running && !mpv.state.value.unexpectedExit
        }
        check(mpv.state.value.running) { "mpv did not restart" }
        check(repository.loadQueue().entries[repository.loadQueue().currentIndex].nodeId == track.id) {
            "selected stable queue identity changed during recovery"
        }
        check(kotlin.math.abs(mpv.state.value.positionMillis - persisted.positionMillis) <= 5_000) {
            "restarted playback exceeded the five-second recovery bound"
        }
        println("properpcloud crash recovery smoke: OK (detected exit, automatic-resume intent, stable queue identity, bounded resume)")
    } finally {
        mpv.close()
        repository.close()
        scope.cancel()
        root.toFile().deleteRecursively()
    }
}

private suspend fun awaitSmokeCondition(
    description: String,
    attempts: Int,
    delayMillis: Long,
    condition: () -> Boolean,
) {
    repeat(attempts) {
        if (condition()) return
        delay(delayMillis)
    }
    error("timed out waiting for $description")
}

private fun runMprisSmoke() = runBlocking {
    val actions = object : MprisActions {
        override fun playPause() = Unit
        override fun play() = Unit
        override fun pause() = Unit
        override fun stop() = Unit
        override fun next() = Unit
        override fun previous() = Unit
        override fun seek(offsetMillis: Long) = Unit
        override fun seekAbsolute(positionMillis: Long) = Unit
        override fun raise() = Unit
        override fun quit() = Unit
    }
    MprisService(actions).use { service ->
        service.update(
            MprisSnapshot(
                track = AudioTrack(
                    sourceId = SourceId("smoke"),
                    id = NodeId("smoke:track:1"),
                    parentId = NodeId("smoke:folder:1"),
                    name = "MPRIS smoke.wav",
                    taggedTitle = "MPRIS smoke",
                    durationMillis = 60_000,
                ),
                playback = MpvState(running = true, paused = true, durationMillis = 60_000, idle = false),
                canNext = true,
                canPrevious = true,
            ),
        )
        println("properpcloud MPRIS smoke ready")
        delay(30_000)
    }
}

private fun launchDesktop() = application {
    val controller = remember { DesktopController() }
    val backNavigation = remember { DesktopBackNavigation() }
    val uiState by controller.state.collectAsState()
    val windowState = rememberWindowState(width = 1280.dp, height = 820.dp)
    val traySupported = remember { SystemTray.isSupported() }
    val trayState = rememberTrayState()
    var windowVisible by remember { mutableStateOf(true) }
    var lastNotifiedTrack by remember { mutableStateOf<String?>(null) }
    val trayIcon = rememberVectorPainter(Icons.Default.LibraryMusic)

    DisposableEffect(controller) { onDispose(controller::close) }

    if (traySupported) {
        Tray(
            state = trayState,
            icon = trayIcon,
            tooltip = "properpcloud",
            onAction = { windowVisible = true },
            menu = {
                Item("Show player", onClick = { windowVisible = true })
                Separator()
                Item(
                    if (uiState.playback.paused || uiState.playback.idle) "Play" else "Pause",
                    onClick = controller::playPause,
                    enabled = uiState.queue.current != null,
                )
                Item("Previous", onClick = controller::previous, enabled = uiState.queue.current != null)
                Item("Next", onClick = controller::next, enabled = uiState.queue.current != null)
                Separator()
                Item("Quit", onClick = {
                    controller.close()
                    exitApplication()
                })
            },
        )

        val currentTrack = uiState.queue.current?.track
        LaunchedEffect(
            currentTrack?.sourceId?.value,
            currentTrack?.id?.value,
            uiState.playback.running,
            uiState.playback.paused,
            uiState.playback.idle,
        ) {
            val track = currentTrack ?: return@LaunchedEffect
            val identity = "${track.sourceId.value}:${track.id.value}"
            if (
                uiState.playback.running && !uiState.playback.paused && !uiState.playback.idle &&
                identity != lastNotifiedTrack
            ) {
                trayState.sendNotification(
                    Notification(
                        title = "properpcloud",
                        message = "Now playing: ${track.taggedTitle ?: track.filenameStem}",
                    ),
                )
                lastNotifiedTrack = identity
            }
        }
    }

    if (windowVisible) {
        Window(
            onCloseRequest = {
                backNavigation.interacted()
                if (traySupported) {
                    windowVisible = false
                } else {
                    controller.close()
                    exitApplication()
                }
            },
            title = "properpcloud",
            state = windowState,
        ) {
            DisposableEffect(window) {
                val listener = object : WindowAdapter() {
                    override fun windowLostFocus(event: WindowEvent) {
                        backNavigation.interacted()
                    }
                }
                window.addWindowFocusListener(listener)
                onDispose {
                    window.removeWindowFocusListener(listener)
                    backNavigation.interacted()
                }
            }
            DesktopApp(controller, backNavigation, onExit = {
                controller.close()
                exitApplication()
            })
        }
    }
}

private fun runDesktopSmoke() = runBlocking {
    // The Flatpak mpv process runs on the host. Its IPC socket and generated
    // media must have the same absolute paths in both mount namespaces.
    // Use only the already granted xdg-run/properpcloud directory, never
    // widen sandbox access to the host home or a shared /tmp.
    val root = if (Files.exists(java.nio.file.Path.of("/.flatpak-info"))) {
        val sharedRuntime = Files.createDirectories(XdgPaths.resolve().runtime)
        Files.createTempDirectory(sharedRuntime, "s-")
    } else {
        Files.createTempDirectory("properpcloud-smoke-")
    }
    val paths = XdgPaths(root.resolve("config"), root.resolve("data"), root.resolve("cache"), root.resolve("runtime")).create()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val source = DesktopDemoAudioSource(paths.cache.resolve("media"))
    var repository = SqliteStateRepository(paths.data.resolve("state.db"))
    val mpv = MpvController(paths.runtime, scope, extraArguments = listOf("--ao=null"))
    try {
        val folder = source.list(source.root.id).filterIsInstance<AudioFolder>().first { it.name == "Numbered tracks" }
        val loadedNodes = source.list(folder.id)
        val searchTypes = setOf(SearchMatchType.AUDIO_FILES, SearchMatchType.PLAYLIST_FILES)
        val searchResults = LibrarySearch.matches(
            loadedNodes,
            LibrarySearchRequest("signal", searchTypes),
        )
        check(searchResults.size == 3 && searchResults.all { it is AudioTrack }) {
            "filename search did not return the three loaded audio matches"
        }
        repository.setSetting(
            SqliteStateRepository.SEARCH_MATCH_TYPES_KEY,
            searchTypes.sortedBy { it.ordinal }.joinToString(",") { it.name },
        )
        repository.setSetting(SqliteStateRepository.HISTORY_ENABLED_KEY, "true")
        repository.setSetting(SqliteStateRepository.HISTORY_RETENTION_KEY, "25")

        val queue = FolderQueueAssembler(source).build(folder.id, recursive = false)
        check(queue.entries.isNotEmpty()) { "demo queue is empty" }
        val playbackQueue = PlaybackQueue(entries = queue.entries, currentIndex = 1)
        repository.saveQueue(playbackQueue)
        val track: AudioTrack = playbackQueue.current!!.track
        mpv.load(source.resolveStream(track.id))
        awaitSmokeCondition("initial mpv playback", attempts = 80, delayMillis = 50) {
            mpv.state.value.running && !mpv.state.value.idle && mpv.state.value.positionMillis > 0
        }
        val checkpoint = PlaybackProgress(
            track.sourceId,
            track.id,
            mpv.state.value.positionMillis,
            track.durationMillis,
            1f,
            System.currentTimeMillis(),
        )
        repository.saveProgress(checkpoint)
        check(repository.loadQueue().entries.size == queue.entries.size) { "queue persistence mismatch" }
        check(repository.loadProgress(track.sourceId, track.id) != null) { "progress persistence mismatch" }
        check(repository.loadPlaybackHistory().single().nodeId == track.id) { "history persistence mismatch" }

        // Recreate the durable session boundary while playback state is still externally owned by
        // mpv. Only stable identity/settings/progress are expected to survive the repository close.
        repository.close()
        repository = SqliteStateRepository(paths.data.resolve("state.db"))
        val restoredQueue = repository.loadQueue()
        val restoredTrackId = restoredQueue.entries[restoredQueue.currentIndex].nodeId
        val restoredProgress = requireNotNull(repository.loadProgress(track.sourceId, track.id))
        check(restoredTrackId == track.id) { "current stable queue identity did not survive reopen" }
        check(restoredProgress.positionMillis == checkpoint.positionMillis) { "progress did not survive reopen" }
        check(repository.loadPlaybackHistory().single().nodeId == track.id) { "history did not survive reopen" }
        check(
            repository.setting(SqliteStateRepository.SEARCH_MATCH_TYPES_KEY) ==
                "AUDIO_FILES,PLAYLIST_FILES",
        ) { "search match preferences did not survive reopen" }

        mpv.stop()
        mpv.load(source.resolveStream(track.id), restoredProgress.positionMillis)
        awaitSmokeCondition("restored mpv playback", attempts = 80, delayMillis = 25) {
            mpv.state.value.running && !mpv.state.value.idle
        }
        check(kotlin.math.abs(mpv.state.value.positionMillis - restoredProgress.positionMillis) <= 5_000) {
            "restored playback exceeded the five-second resume bound"
        }
        println(
            "properpcloud desktop smoke: OK " +
                "(${queue.entries.size} tracks, filename search, mpv IPC, SQLite reopen, queue/progress/history/filter restore)",
        )
    } finally {
        mpv.close()
        repository.close()
        scope.cancel()
        root.toFile().deleteRecursively()
    }
}
