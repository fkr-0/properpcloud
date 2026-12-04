package dev.fkr.properpcloud.server

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path

class LibraryHttpServerTest {
    private val client = HttpClient.newHttpClient()

    @Test fun streamTicketRangeAndHeadContract() = withServer { root, repo, base ->
        Files.writeString(root.resolve("track.mp3"), "0123456789")
        repo.upsert(CatalogEntry(
            nodeId = "test:track", parentNodeId = LibraryScanner.ROOT_NODE_ID,
            path = "track.mp3", name = "track.mp3", kind = "audio", contentType = "audio/mpeg",
        ))
        val link = ticket(base)
        val node = client.send(HttpRequest.newBuilder(URI("$base/api/v1/library/node?id=test%3Atrack"))
            .GET().build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(200, node.statusCode())
        assertEquals("audio/mpeg", JsonParser.parseString(node.body()).asJsonObject
            .getAsJsonObject("entry").get("contentType").asString)
        val browse = client.send(HttpRequest.newBuilder(URI("$base/api/v1/library/browse"))
            .GET().build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(200, browse.statusCode())
        assertEquals("audio/mpeg", JsonParser.parseString(browse.body()).asJsonObject
            .getAsJsonArray("entries")[0].asJsonObject.get("contentType").asString)
        fun check(method: String, range: String?, status: Int, body: String, contentRange: String? = null,
                  expectedLength: Long? = null, expectedMime: String? = "audio/mpeg") {
            val builder = HttpRequest.newBuilder(URI(link))
            if (range != null) builder.header("Range", range)
            val response = client.send(builder.method(method, HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString())
            assertEquals("$method $range", status, response.statusCode())
            assertEquals("$method $range", body, response.body())
            assertEquals("no-store $method $range", true,
                response.headers().firstValue("Cache-Control").orElse("").contains("no-store"))
            assertEquals(contentRange, response.headers().firstValue("Content-Range").orElse(null))
            if (expectedLength != null) assertEquals(expectedLength.toString(),
                response.headers().firstValue("Content-Length").orElse(null))
            if (expectedMime != null) assertEquals(expectedMime,
                response.headers().firstValue("Content-Type").orElse(null))
            if (status == 200 || status == 206 || status == 416) {
                assertEquals("bytes", response.headers().firstValue("Accept-Ranges").orElse(null))
            }
        }
        check("GET", null, 200, "0123456789", expectedLength = 10)
        check("GET", "bytes=2-4", 206, "234", "bytes 2-4/10", 3)
        check("GET", "bytes=7-", 206, "789", "bytes 7-9/10", 3)
        check("GET", "bytes=8-100", 206, "89", "bytes 8-9/10", 2)
        check("GET", "bytes=-3", 206, "789", "bytes 7-9/10", 3)
        check("GET", "bytes=-99", 206, "0123456789", "bytes 0-9/10", 10)
        check("HEAD", null, 200, "", expectedLength = 10)
        check("HEAD", "bytes=2-4", 200, "", expectedLength = 10)
        check("HEAD", "bytes=10-", 200, "", expectedLength = 10)
        check("HEAD", "bytes=0-1,4-5", 200, "", expectedLength = 10)
        check("GET", "bytes=10-", 416, "{\"error\":\"range_not_satisfiable\"}", "bytes */10", expectedMime = "application/json; charset=utf-8")
        for (bad in listOf("items=0-2", "bytes=0-1,4-5", "bytes=oops", "bytes=-0", "")) {
            check("GET", bad, 400, "{\"error\":\"invalid_request\"}", expectedMime = "application/json; charset=utf-8")
        }
        val expired = link.replace(Regex("[A-Za-z0-9_-]{43}$"), "A".repeat(43))
        val response = client.send(HttpRequest.newBuilder(URI(expired)).GET().build(),
            HttpResponse.BodyHandlers.ofString())
        assertEquals(404, response.statusCode())
        assertEquals("stream_ticket_expired",
            JsonParser.parseString(response.body()).asJsonObject.get("error").asString)
        assertTrue(response.headers().firstValue("Cache-Control").orElse("").contains("no-store"))
    }

    @Test fun emptyFileFullGetAndUnsatisfiableRange() = withServer { root, repo, base ->
        Files.write(root.resolve("empty.mp3"), byteArrayOf())
        repo.upsert(CatalogEntry(
            nodeId = "test:track", parentNodeId = LibraryScanner.ROOT_NODE_ID,
            path = "empty.mp3", name = "empty.mp3", kind = "audio", contentType = "audio/mpeg",
        ))
        val link = ticket(base)
        for ((range, expected) in listOf(null to 200, "bytes=0-" to 416)) {
            val builder = HttpRequest.newBuilder(URI(link))
            if (range != null) builder.header("Range", range)
            val response = client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofByteArray())
            assertEquals(expected, response.statusCode())
            if (range == null) {
                assertEquals(0, response.body().size)
                assertEquals("0", response.headers().firstValue("Content-Length").orElse(null))
                assertEquals("audio/mpeg", response.headers().firstValue("Content-Type").orElse(null))
            }
            else assertEquals("bytes */0", response.headers().firstValue("Content-Range").orElse(null))
        }
        val head = client.send(HttpRequest.newBuilder(URI(link)).header("Range", "bytes=0-")
            .method("HEAD", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofByteArray())
        assertEquals(200, head.statusCode())
        assertEquals("0", head.headers().firstValue("Content-Length").orElse(null))
        assertEquals(0, head.body().size)
    }

    private fun ticket(base: String): String {
        val id = URLEncoder.encode("test:track", Charsets.UTF_8)
        val response = client.send(
            HttpRequest.newBuilder(URI("$base/api/v1/library/stream-link?id=$id"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(200, response.statusCode())
        assertTrue(response.headers().firstValue("Cache-Control").orElse("").contains("no-store"))
        assertEquals("audio/mpeg", JsonParser.parseString(response.body()).asJsonObject
            .get("contentType").asString)
        return JsonParser.parseString(response.body()).asJsonObject.get("url").asString
    }

    private fun withServer(block: (Path, CatalogRepository, String) -> Unit) {
        val parent = Path.of("build", "test-tmp")
        Files.createDirectories(parent)
        val scratch = Files.createTempDirectory(parent, "http-range-")
        val root = Files.createDirectories(scratch.resolve("mount"))
        val database = scratch.resolve("library.db")
        val port = ServerSocket(0).use { it.localPort }
        val base = "http://127.0.0.1:$port"
        val config = ServerConfig("127.0.0.1", port, base, root, database, null, null)
        val repo = CatalogRepository(database)
        val probe = MountStateProbe { true }
        val scanner = LibraryScanner(root, repo, mountState = probe)
        val server = LibraryHttpServer(config, repo, scanner, mountState = probe)
        try {
            server.start()
            block(root, repo, base)
        } finally {
            server.close()
            repo.close()
            scratch.toFile().deleteRecursively()
        }
    }
}
