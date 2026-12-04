package dev.fkr.properpcloud.app.data

import dev.fkr.properpcloud.app.security.PCloudSessionStore
import dev.fkr.properpcloud.app.security.ServerCatalogSessionStore
import dev.fkr.properpcloud.core.model.AudioSource
import dev.fkr.properpcloud.core.model.SourceId
import dev.fkr.properpcloud.core.model.StreamHandle
import dev.fkr.properpcloud.core.model.StreamResolutionException
import dev.fkr.properpcloud.core.model.StreamResolutionFailureKind
import dev.fkr.properpcloud.source.pcloud.PCloudPlaybackRedirectProxy
import dev.fkr.properpcloud.source.pcloud.PCloudPlaybackRoute
import dev.fkr.properpcloud.source.pcloud.PCloudSession
import dev.fkr.properpcloud.source.pcloud.PCloudSourceFactory
import dev.fkr.properpcloud.source.server.ServerCatalogAudioSource
import dev.fkr.properpcloud.source.server.ServerCatalogSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

enum class SourceKind(val id: String) {
    NONE("none"),
    PCLOUD("pcloud"),
    SERVER("server"),
}

class SourceRegistry(
    disconnectedSource: AudioSource,
    private val tokenVault: PCloudSessionStore,
    private val serverVault: ServerCatalogSessionStore,
) {
    private val sources = ConcurrentHashMap<SourceId, AudioSource>()
    private val _current = MutableStateFlow(disconnectedSource)
    private var pCloudSession: PCloudSession? = null
    private var pCloudPlaybackProxy: PCloudPlaybackRedirectProxy? = null
    val current: StateFlow<AudioSource> = _current.asStateFlow()

    init {
        require(disconnectedSource.id == SourceId(SourceKind.NONE.id)) {
            "disconnected source must use the reserved none source id"
        }
        sources[disconnectedSource.id] = disconnectedSource
        tokenVault.read()?.let(::installPCloud)
        serverVault.read()?.let(::installServer)
    }

    fun source(id: SourceId): AudioSource? = sources[id]

    fun select(kind: SourceKind): Boolean {
        val source = sources[SourceId(kind.id)] ?: return false
        _current.value = source
        return true
    }

    fun currentKind(): SourceKind =
        SourceKind.entries.firstOrNull { it.id == _current.value.id.value } ?: SourceKind.NONE

    @Synchronized
    fun installPCloud(session: PCloudSession) {
        tokenVault.write(session)
        closePCloudPlaybackRoutes()
        pCloudSession = session
        val source = PCloudSourceFactory.create(session)
        sources[source.id] = source
        _current.value = source
    }

    @Synchronized
    fun disconnectPCloudLocally(): PCloudSession? {
        val session = pCloudSession
        pCloudSession = null
        closePCloudPlaybackRoutes()
        val removedId = SourceId(SourceKind.PCLOUD.id)
        sources.remove(removedId)
        if (_current.value.id == removedId) {
            select(if (hasServerSession()) SourceKind.SERVER else SourceKind.NONE)
        }
        tokenVault.clear()
        return session
    }

    /**
     * Publish a capability only while the exact resolving source remains installed.
     * This lock serializes route registration with account replacement and logout.
     */
    @Synchronized
    fun routePCloudPlayback(source: AudioSource, handle: StreamHandle): PCloudPlaybackRoute {
        if (source.id.value != SourceKind.PCLOUD.id || sources[source.id] !== source) {
            throw StreamResolutionException(StreamResolutionFailureKind.TRANSIENT, "playback source changed")
        }
        val proxy = pCloudPlaybackProxy ?: PCloudPlaybackRedirectProxy().also { pCloudPlaybackProxy = it }
        return proxy.registerRoute(handle.url, handle.expiresAtEpochMillis)
    }

    @Synchronized
    fun closePCloudPlaybackRoutes() {
        pCloudPlaybackProxy?.close()
        pCloudPlaybackProxy = null
    }

    fun hasPCloudSession(): Boolean = sources.containsKey(SourceId(SourceKind.PCLOUD.id))

    fun installServer(session: ServerCatalogSession) {
        serverVault.write(session)
        val source = ServerCatalogAudioSource(session)
        sources[source.id] = source
        _current.value = source
    }

    fun disconnectServerLocally() {
        serverVault.clear()
        val removedId = SourceId(SourceKind.SERVER.id)
        sources.remove(removedId)
        if (_current.value.id == removedId) {
            select(if (hasPCloudSession()) SourceKind.PCLOUD else SourceKind.NONE)
        }
    }

    fun hasServerSession(): Boolean = sources.containsKey(SourceId(SourceKind.SERVER.id))
}
