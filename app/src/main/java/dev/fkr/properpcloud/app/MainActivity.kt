package dev.fkr.properpcloud.app

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.Window
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import com.pcloud.sdk.AuthorizationActivity
import com.pcloud.sdk.AuthorizationRequest
import com.pcloud.sdk.AuthorizationResult
import dev.fkr.properpcloud.app.data.SourceKind
import dev.fkr.properpcloud.app.playback.PlaybackConnection
import dev.fkr.properpcloud.app.ui.AppActions
import dev.fkr.properpcloud.app.ui.AndroidBackNavigation
import dev.fkr.properpcloud.app.ui.MainViewModel
import dev.fkr.properpcloud.app.ui.ProperpcloudApp
import dev.fkr.properpcloud.app.ui.ShareRequest
import dev.fkr.properpcloud.source.pcloud.PCloudSession

internal class BackInteractionWindowCallback(
    private val delegate: Window.Callback,
    private val navigation: AndroidBackNavigation,
) : Window.Callback by delegate {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode != KeyEvent.KEYCODE_BACK) {
            navigation.interacted()
        }
        return delegate.dispatchKeyEvent(event)
    }
}

class MainActivity : ComponentActivity() {
    private val backNavigation = AndroidBackNavigation()
    private val viewModel: MainViewModel by viewModels {
        val app = application as ProperpcloudApplication
        MainViewModel.Factory(application, app.container, app.container.playback)
    }

    private val authorizationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (data == null) {
            viewModel.showMessage("pCloud authorization was cancelled.")
            return@registerForActivityResult
        }
        runCatching { AuthorizationActivity.getResult(data) }
            .onSuccess { authorization ->
                when (authorization.result) {
                    AuthorizationResult.ACCESS_GRANTED -> {
                        val token = authorization.token
                        val apiHost = authorization.apiHost
                        if (token.isNullOrBlank() || apiHost.isNullOrBlank()) {
                            viewModel.showMessage("pCloud returned an incomplete authorization result.")
                        } else {
                            viewModel.onPCloudAuthorized(
                                PCloudSession(
                                    accessToken = token,
                                    apiHost = apiHost,
                                    userId = authorization.userId,
                                ),
                            )
                        }
                    }
                    AuthorizationResult.ACCESS_DENIED -> viewModel.showMessage("pCloud access was denied.")
                    AuthorizationResult.AUTH_ERROR -> viewModel.showMessage(
                        "pCloud authorization failed: ${authorization.errorMessage.orEmpty()}",
                    )
                    AuthorizationResult.CANCELLED -> viewModel.showMessage("pCloud authorization was cancelled.")
                    null -> viewModel.showMessage("pCloud returned an unknown authorization result.")
                }
            }
            .onFailure { viewModel.showMessage("Could not read pCloud authorization result.") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.shareRequests.collect(::launchShare)
            }
        }
        setContent {
            val state = viewModel.state.collectAsStateWithLifecycle().value
            ProperpcloudApp(
                state = state,
                actions = AppActions(
                    selectDestination = viewModel::selectDestination,
                    openFolder = viewModel::openFolder,
                    navigateBreadcrumb = viewModel::navigateBreadcrumb,
                    toggleDirectoryBookmark = viewModel::toggleDirectoryBookmark,
                    openDirectoryBookmark = viewModel::openDirectoryBookmark,
                    refresh = viewModel::refresh,
                    toggleLibrarySearch = viewModel::toggleLibrarySearch,
                    updateLibrarySearchQuery = viewModel::updateLibrarySearchQuery,
                    toggleSearchMatchType = viewModel::toggleSearchMatchType,
                    setSort = viewModel::setSort,
                    switchAudioTab = viewModel::switchAudioTab,
                    addAudioTab = viewModel::addAudioTab,
                    updateAudioTab = viewModel::updateAudioTab,
                    removeAudioTab = viewModel::removeAudioTab,
                    playTrack = viewModel::playTrack,
                    resumeTrack = viewModel::resumeTrack,
                    enqueueTrack = viewModel::enqueueTrack,
                    enqueueFolder = viewModel::enqueueFolder,
                    cancelQueueBuild = viewModel::cancelQueueBuild,
                    selectQueueItem = viewModel::selectQueueItem,
                    removeQueueItem = viewModel::removeQueueItem,
                    moveQueueItem = viewModel::moveQueueItem,
                    clearQueue = viewModel::clearQueue,
                    saveCurrentPlaylist = viewModel::saveCurrentPlaylist,
                    loadSavedPlaylist = viewModel::loadSavedPlaylist,
                    openContainingFolder = viewModel::openContainingFolder,
                    inspect = viewModel::inspect,
                    closeInspection = viewModel::closeInspection,
                    openMetadataEditor = viewModel::openMetadataEditor,
                    toggleMetadataSelection = viewModel::toggleMetadataSelection,
                    clearMetadataSelection = viewModel::clearMetadataSelection,
                    openBatchMetadataEditor = viewModel::openBatchMetadataEditor,
                    closeMetadataEditor = viewModel::closeMetadataEditor,
                    updateMetadataField = viewModel::updateMetadataField,
                    resetMetadataField = viewModel::resetMetadataField,
                    searchMetadata = viewModel::searchMetadata,
                    selectMetadataCandidate = viewModel::selectMetadataCandidate,
                    toggleMetadataCandidateField = viewModel::toggleMetadataCandidateField,
                    applyMetadataCandidate = viewModel::applyMetadataCandidate,
                    stageMetadata = viewModel::stageMetadata,
                    updateBatchField = viewModel::updateBatchField,
                    updateBatchSequence = viewModel::updateBatchSequence,
                    updateBatchPlaylist = viewModel::updateBatchPlaylist,
                    searchBatchMetadata = viewModel::searchBatchMetadata,
                    selectBatchCandidate = viewModel::selectBatchCandidate,
                    toggleBatchCandidateField = viewModel::toggleBatchCandidateField,
                    stageBatchMetadata = viewModel::stageBatchMetadata,
                    shareMetadataArtifact = ::shareMetadataArtifact,
                    shareTrack = viewModel::shareTrack,
                    signInWithPCloudPassword = viewModel::signInWithPCloudPassword,
                    updateClientId = viewModel::updateClientId,
                    openPCloudDeveloperConsole = ::openPCloudDeveloperConsole,
                    selectSource = { kind ->
                        when (kind) {
                            SourceKind.NONE -> Unit
                            SourceKind.PCLOUD -> viewModel.usePCloudSource()
                            SourceKind.SERVER -> viewModel.useServerSource()
                        }
                    },
                    disconnectPCloud = viewModel::disconnectPCloud,
                    connectServer = viewModel::connectServer,
                    disconnectServer = viewModel::disconnectServer,
                    setPlaybackHistoryEnabled = viewModel::setPlaybackHistoryEnabled,
                    setPlaybackHistoryRetention = viewModel::setPlaybackHistoryRetention,
                    consumeMessage = viewModel::consumeMessage,
                    playPause = viewModel::playPause,
                    skipNext = viewModel::skipNext,
                    skipPrevious = viewModel::skipPrevious,
                    seekBy = viewModel::seekBy,
                    seekTo = viewModel::seekTo,
                    setPlaybackSpeed = viewModel::setPlaybackSpeed,
                    setVolume = viewModel::setVolume,
                    toggleShuffle = viewModel::toggleShuffle,
                    cycleRepeatMode = viewModel::cycleRepeatMode,
                    setSleepTimer = viewModel::setSleepTimer,
                ),
                onAuthorizePCloud = ::launchAuthorization,
                navigation = backNavigation,
                currentState = { viewModel.state.value },
                onExit = { finish() },
                onExitWarning = { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() },
            )
        }
        // Observe keyboard interaction through the public platform callback,
        // preserving ComponentActivity's dispatch and all other window events.
        window.callback = BackInteractionWindowCallback(requireNotNull(window.callback), backNavigation)
    }

    override fun onPause() {
        backNavigation.interacted()
        super.onPause()
    }

    override fun onStop() {
        viewModel.flushPlaybackProgress()
        super.onStop()
    }

    private fun launchAuthorization(clientId: String) {
        if (clientId.isBlank()) {
            viewModel.showMessage("This build has no pCloud application identity. Open advanced setup to add a client ID.")
            return
        }
        val request = AuthorizationRequest.create()
            .setType(AuthorizationRequest.Type.TOKEN)
            .setClientId(clientId)
            .build()
        authorizationLauncher.launch(AuthorizationActivity.createIntent(this, request))
    }

    private fun openPCloudDeveloperConsole() {
        startActivity(
            Intent(
                Intent.ACTION_VIEW,
                "https://docs.pcloud.com/my_apps/".toUri(),
            ),
        )
    }

    private fun launchShare(request: ShareRequest) {
        val sendIntent = when (request) {
            is ShareRequest.Link -> Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, request.title)
                putExtra(Intent.EXTRA_TEXT, request.url)
            }
            is ShareRequest.Media -> Intent(Intent.ACTION_SEND).apply {
                type = request.mimeType
                putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(this@MainActivity, "$packageName.files", request.file))
                putExtra(Intent.EXTRA_TITLE, request.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        startActivity(Intent.createChooser(sendIntent, "Share ${request.title}"))
    }

    private fun shareMetadataArtifact() {
        val artifact = viewModel.currentMetadataArtifact()
        if (artifact == null || !artifact.file.isFile) {
            viewModel.showMessage("No verified metadata export is available.")
            return
        }
        val uri = FileProvider.getUriForFile(
            this,
            "$packageName.files",
            artifact.file,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = artifact.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, artifact.displayName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(sendIntent, "Share verified tag export"))
    }

}
