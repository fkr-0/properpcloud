package dev.fkr.properpcloud.server

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.ServerSocket
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean

class LibraryHttpSecurityTest {
    @Test
    fun streamTicketCannotReadBackingDirectoryAfterMountGoesOffline() {
        withServer { root, repository, baseUrl, online ->
            Files.writeString(root.resolve("track.mp3"), "audio")
            repository.upsert(audioEntry("test:track", "track.mp3"))
            val streamUrl = createStreamUrl(baseUrl, "test:track")
            online.set(false)
            val response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI(streamUrl)).GET().build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(503, response.statusCode())
            assertEquals("mounted_library_offline", JsonParser.parseString(response.body()).asJsonObject.get("error").asString)
        }
    }

    @Test
    fun streamRejectsIntermediateSymlinkEvenWhenTargetIsRegularAudio() {
        withServer { root, repository, baseUrl, _ ->
            val outside = Files.createDirectories(root.parent.resolve("outside"))
            Files.writeString(outside.resolve("track.mp3"), "secret audio")
            try {
                Files.createSymbolicLink(root.resolve("Artist"), outside)
            } catch (_: UnsupportedOperationException) {
                return@withServer
            } catch (_: IOException) {
                return@withServer
            }
            repository.upsert(audioEntry("test:symlink-track", "Artist/track.mp3"))
            val streamUrl = createStreamUrl(baseUrl, "test:symlink-track")
            val response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI(streamUrl)).GET().build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(404, response.statusCode())
        }
    }

    private fun audioEntry(id: String, path: String) = CatalogEntry(
        nodeId = id, parentNodeId = LibraryScanner.ROOT_NODE_ID, path = path,
        name = path.substringAfterLast('/'), kind = "audio", contentType = "audio/mpeg",
    )

    private fun withServer(block: (Path, CatalogRepository, String, AtomicBoolean) -> Unit) {
        val parent = Path.of("build", "test-tmp")
        Files.createDirectories(parent)
        val scratch = Files.createTempDirectory(parent, "http-security-")
        val root = Files.createDirectories(scratch.resolve("mount"))
        val database = scratch.resolve("library.db")
        val port = ServerSocket(0).use { it.localPort }
        val config = ServerConfig(
            bindHost = "127.0.0.1", port = port, publicBaseUrl = "http://127.0.0.1:$port",
            mountRoot = root, database = database, pCloudSessionFile = null, apiTokenFile = null,
        )
        val online = AtomicBoolean(true)
        val repository = CatalogRepository(database)
        val scanner = LibraryScanner(root, repository, mountState = MountStateProbe { online.get() })
        val server = LibraryHttpServer(config, repository, scanner, mountState = MountStateProbe { online.get() })
        try {
            server.start()
            block(root, repository, config.publicBaseUrl, online)
        } finally {
            server.close()
            repository.close()
            scratch.toFile().deleteRecursively()
        }
    }

    private fun createStreamUrl(baseUrl: String, nodeId: String): String {
        val encodedNode = URLEncoder.encode(nodeId, Charsets.UTF_8)
        val request = HttpRequest.newBuilder(URI("$baseUrl/api/v1/library/stream-link?id=$encodedNode"))
            .POST(HttpRequest.BodyPublishers.noBody()).build()
        val response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(200, response.statusCode())
        return JsonParser.parseString(response.body()).asJsonObject.get("url").asString
    }
}
