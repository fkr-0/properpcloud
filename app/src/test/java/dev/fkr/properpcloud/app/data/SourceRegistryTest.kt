package dev.fkr.properpcloud.app.data

import dev.fkr.properpcloud.app.security.PCloudSessionStore
import dev.fkr.properpcloud.app.security.ServerCatalogSessionStore
import dev.fkr.properpcloud.core.model.AudioFolder
import dev.fkr.properpcloud.core.model.AudioSource
import dev.fkr.properpcloud.core.model.MediaNode
import dev.fkr.properpcloud.core.model.NodeId
import dev.fkr.properpcloud.core.model.NodeInspection
import dev.fkr.properpcloud.core.model.SourceId
import dev.fkr.properpcloud.core.model.StreamHandle
import dev.fkr.properpcloud.source.pcloud.PCloudSession
import dev.fkr.properpcloud.source.server.ServerCatalogSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceRegistryTest {
    @Test
    fun disconnectClearsLocalSessionBeforeReturningRemoteRevocationMaterial() {
        val store = RecordingSessionStore()
        val registry = SourceRegistry(FakeSource(), store, RecordingServerSessionStore())
        val session = PCloudSession("never-log-this", "api.pcloud.com", 7)
        registry.installPCloud(session)

        val returned = registry.disconnectPCloudLocally()

        assertEquals(session, returned)
        assertNull(store.session)
        assertTrue(store.cleared)
        assertFalse(registry.hasPCloudSession())
        assertEquals(SourceId(SourceKind.NONE.id), registry.current.value.id)
    }

    @Test
    fun disconnectRevokesRoutesAndRejectsLateCapabilityFromOldSource() {
        val registry = SourceRegistry(FakeSource(), RecordingSessionStore(), RecordingServerSessionStore())
        registry.installPCloud(PCloudSession("synthetic", "api.pcloud.com", 7))
        val oldSource = requireNotNull(registry.source(SourceId(SourceKind.PCLOUD.id)))
        val handle = StreamHandle("https://c1.pcloud.com/audio?sig=synthetic")
        val route = registry.routePCloudPlayback(oldSource, handle)
        registry.disconnectPCloudLocally()
        registry.installPCloud(PCloudSession("synthetic-new", "api.pcloud.com", 7))
        try {
            org.junit.Assert.assertThrows(dev.fkr.properpcloud.core.model.StreamResolutionException::class.java) {
                registry.routePCloudPlayback(oldSource, handle)
            }
            org.junit.Assert.assertThrows(java.io.IOException::class.java) {
                java.net.Socket().use { socket ->
                    val uri = java.net.URI(route.url)
                    socket.connect(java.net.InetSocketAddress(uri.host, uri.port), 1_000)
                }
            }
        } finally {
            route.close()
            registry.disconnectPCloudLocally()
        }
    }

    private class RecordingServerSessionStore : ServerCatalogSessionStore {
        var session: ServerCatalogSession? = null
        var cleared = false

        override fun read(): ServerCatalogSession? = session
        override fun write(session: ServerCatalogSession) {
            this.session = session
        }
        override fun clear() {
            cleared = true
            session = null
        }
    }

    @Test
    fun disconnectServerClearsEncryptedSessionAndReturnsToDisconnectedSource() {
        val pCloudStore = RecordingSessionStore()
        val serverStore = RecordingServerSessionStore()
        val registry = SourceRegistry(FakeSource(), pCloudStore, serverStore)
        val session = ServerCatalogSession("https://library.example", "never-log-this")
        registry.installServer(session)

        registry.disconnectServerLocally()

        assertNull(serverStore.session)
        assertTrue(serverStore.cleared)
        assertFalse(registry.hasServerSession())
        assertEquals(SourceId(SourceKind.NONE.id), registry.current.value.id)
    }

    @Test
    fun disconnectActivePCloudFallsBackToConnectedServer() {
        val registry = SourceRegistry(FakeSource(), RecordingSessionStore(), RecordingServerSessionStore())
        registry.installServer(ServerCatalogSession("https://library.example", "never-log-this"))
        registry.installPCloud(PCloudSession("never-log-this-either", "api.pcloud.com", 7))
        assertTrue(registry.select(SourceKind.PCLOUD))

        registry.disconnectPCloudLocally()

        assertEquals(SourceId(SourceKind.SERVER.id), registry.current.value.id)
    }

    @Test
    fun disconnectActiveServerFallsBackToConnectedPCloud() {
        val registry = SourceRegistry(FakeSource(), RecordingSessionStore(), RecordingServerSessionStore())
        registry.installPCloud(PCloudSession("never-log-this", "api.pcloud.com", 7))
        registry.installServer(ServerCatalogSession("https://library.example", "never-log-this-either"))
        assertTrue(registry.select(SourceKind.SERVER))

        registry.disconnectServerLocally()

        assertEquals(SourceId(SourceKind.PCLOUD.id), registry.current.value.id)
    }

    private class RecordingSessionStore : PCloudSessionStore {
        var session: PCloudSession? = null
        var cleared = false

        override fun read(): PCloudSession? = session
        override fun write(session: PCloudSession) {
            this.session = session
        }
        override fun clear() {
            cleared = true
            session = null
        }
    }

    private class FakeSource : AudioSource {
        override val id = SourceId(SourceKind.NONE.id)
        override val root = AudioFolder(id, NodeId("root"), null, "No source connected")
        override suspend fun list(folderId: NodeId): List<MediaNode> = emptyList()
        override suspend fun load(nodeId: NodeId): MediaNode = root
        override suspend fun resolveStream(trackId: NodeId) = StreamHandle("file:///dev/null")
        override suspend fun inspect(nodeId: NodeId) = NodeInspection(emptyMap())
    }
}
