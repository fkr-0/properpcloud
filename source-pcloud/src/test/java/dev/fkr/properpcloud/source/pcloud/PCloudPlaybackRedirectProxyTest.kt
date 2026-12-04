package dev.fkr.properpcloud.source.pcloud

import java.io.ByteArrayInputStream
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PCloudPlaybackRedirectProxyTest {
    @Test
    fun `rejects HTTPS to HTTP downgrade before issuing another request`() {
        val requests = mutableListOf<URI>()
        val resolver = resolver(requests) { _, _ -> redirect(302, "http://c2.pcloud.com/file?sig=private") }

        val error = assertThrows(PCloudRedirectException::class.java) {
            resolver.resolve("https://c1.pcloud.com/file?sig=private")
        }

        assertEquals(PCloudRedirectException.Reason.DOWNGRADE, error.reason)
        assertEquals(1, requests.size)
        assertFalse(error.message.orEmpty().contains("private"))
    }

    @Test
    fun `rejects hostile HTTPS redirect hosts`() {
        val requests = mutableListOf<URI>()
        val resolver = resolver(requests) { _, _ -> redirect(307, "https://pcloud.com.attacker.invalid/file?sig=secret") }

        val error = assertThrows(PCloudRedirectException::class.java) {
            resolver.resolve("https://c1.pcloud.com/file?sig=secret")
        }

        assertEquals(PCloudRedirectException.Reason.UNTRUSTED_HOST, error.reason)
        assertEquals(1, requests.size)
        assertFalse(error.toString().contains("attacker.invalid"))
        assertFalse(error.message.orEmpty().contains("secret"))
    }

    @Test
    fun `allows pCloud content subdomain rotation without rewriting signed query octets`() {
        val requests = mutableListOf<URI>()
        val headers = mutableListOf<Map<String, List<String>>>()
        val resolver = PCloudRedirectChainResolver(responseSource = PCloudRedirectResponseSource { uri, method, requestHeaders ->
            requests += uri
            headers += requestHeaders
            if (requests.size == 1) redirect(307, "https://c44.pcloud.com/rotated?signature=a%2Fb%3D&part=one+two")
            else PCloudRedirectResponse(206, mapOf("Content-Length" to listOf("0")))
        })
        val rangeHeaders = mapOf(
            "Range" to listOf("bytes=1024-2047"),
            "If-Range" to listOf("\"etag-value\""),
            "User-Agent" to listOf("properpcloud-test/1"),
        )

        val result = resolver.resolve(
            "https://c1.pcloud.com/get?signature=x%2Fy%3D&part=zero+one",
            requestHeaders = rangeHeaders + mapOf("Authorization" to listOf("Bearer private"), "Cookie" to listOf("private"), "X-Private" to listOf("private")),
        )
        result.close()

        assertEquals(1, result.redirectHops)
        assertEquals("c44.pcloud.com", result.finalUri.host)
        assertEquals("signature=a%2Fb%3D&part=one+two", result.finalUri.rawQuery)
        assertEquals(2, requests.size)
        assertEquals("signature=x%2Fy%3D&part=zero+one", requests.first().rawQuery)
        assertEquals(listOf(rangeHeaders, rangeHeaders), headers)
    }

    @Test
    fun `rejects malformed Location values without exposing their contents`() {
        val resolver = PCloudRedirectChainResolver(responseSource = PCloudRedirectResponseSource { _, _, _ ->
            redirect(302, "https://[broken.invalid/path?sig=not-for-logs")
        })

        val error = assertThrows(PCloudRedirectException::class.java) {
            resolver.resolve("https://c1.pcloud.com/file?sig=secret-octets")
        }

        assertEquals(PCloudRedirectException.Reason.MALFORMED_LOCATION, error.reason)
        assertFalse(error.message.orEmpty().contains("secret-octets"))
        assertFalse(error.toString().contains("broken.invalid"))
    }

    @Test
    fun `rejects redirect loops including equivalent host casing`() {
        var requests = 0
        val resolver = PCloudRedirectChainResolver(responseSource = PCloudRedirectResponseSource { _, _, _ ->
            requests += 1
            if (requests == 1) redirect(302, "https://C2.pcloud.com/file?sig=x")
            else redirect(301, "https://c1.pcloud.com/file?sig=x")
        })

        val error = assertThrows(PCloudRedirectException::class.java) {
            resolver.resolve("https://c1.pcloud.com/file?sig=x")
        }

        assertEquals(PCloudRedirectException.Reason.LOOP, error.reason)
        assertEquals(2, requests)
    }

    @Test
    fun `enforces a finite redirect hop limit`() {
        var requests = 0
        val resolver = PCloudRedirectChainResolver({ _, _, _ ->
            requests += 1
            redirect(302, "https://c${requests + 1}.pcloud.com/file?sig=x")
        }, maxRedirectHops = 2)

        val error = assertThrows(PCloudRedirectException::class.java) {
            resolver.resolve("https://c1.pcloud.com/file?sig=x")
        }

        assertEquals(PCloudRedirectException.Reason.TOO_MANY_HOPS, error.reason)
        assertEquals(3, requests)
    }

    @Test
    fun `redacts signed URLs when the response transport fails`() {
        val resolver = PCloudRedirectChainResolver(responseSource = PCloudRedirectResponseSource { uri, _, _ ->
            throw IllegalStateException("connection failed for $uri?token=transport-secret")
        })

        val error = assertThrows(PCloudRedirectException::class.java) {
            resolver.resolve("https://c1.pcloud.com/private?token=signed-secret")
        }

        assertEquals(PCloudRedirectException.Reason.REQUEST_FAILED, error.reason)
        assertFalse(error.message.orEmpty().contains("c1.pcloud.com"))
        assertFalse(error.message.orEmpty().contains("signed-secret"))
        assertFalse(error.message.orEmpty().contains("transport-secret"))
        assertEquals(null, error.cause)
    }

    @Test
    fun `loopback proxy preserves Range headers and streams a partial response`() {
        val observedHeaders = CopyOnWriteArrayList<Map<String, List<String>>>()
        val observedUrls = CopyOnWriteArrayList<URI>()
        val source = PCloudRedirectResponseSource { uri, method, headers ->
            observedUrls += uri
            observedHeaders += headers
            assertEquals("GET", method)
            if (observedUrls.size == 1) {
                redirect(307, "https://c2.pcloud.com/audio?signature=a%2Fb")
            } else {
                PCloudRedirectResponse(
                    statusCode = 206,
                    headers = mapOf(
                        "Content-Length" to listOf("4"),
                        "Content-Range" to listOf("bytes 4-7/16"),
                        "Content-Type" to listOf("audio/mpeg"),
                        "Accept-Ranges" to listOf("bytes"),
                    ),
                    body = ByteArrayInputStream("data".toByteArray()),
                )
            }
        }

        PCloudPlaybackRedirectProxy(source).use { proxy ->
            val proxyUrl = proxy.register("https://c1.pcloud.com/audio?signature=initial%2Fopaque")
            assertTrue(proxyUrl.startsWith("http://127.0.0.1:"))
            assertFalse(proxyUrl.contains("signature"))
            val connection = URI(proxyUrl).toURL().openConnection()
            connection.setRequestProperty("Range", "bytes=4-7")
            connection.setRequestProperty("If-Range", "\"etag-1\"")
            connection.setRequestProperty("Authorization", "Bearer synthetic")
            connection.setRequestProperty("Cookie", "synthetic")
            connection.setRequestProperty("X-Private", "synthetic")

            assertEquals(206, (connection as java.net.HttpURLConnection).responseCode)
            assertEquals("bytes 4-7/16", connection.getHeaderField("Content-Range"))
            assertEquals("data", connection.getInputStream().bufferedReader().readText())
            connection.disconnect()

            assertEquals(2, observedUrls.size)
            assertEquals("https://c1.pcloud.com/audio?signature=initial%2Fopaque", observedUrls.first().toASCIIString())
            assertEquals("signature=a%2Fb", observedUrls.last().rawQuery)
            assertTrue(observedHeaders.all { it["Range"] == listOf("bytes=4-7") })
            assertTrue(observedHeaders.all { it["If-Range"] == listOf("\"etag-1\"") })
            assertTrue(observedHeaders.all { headers -> headers.keys.none { it.lowercase() in setOf("authorization", "cookie", "x-private") } })
        }
    }

    @Test
    fun `only valid pCloud HTTPS content URLs are proxied`() {
        assertTrue(PCloudRedirectChainResolver.isPCloudPlaybackUrl("https://c100.pcloud.com/get?sig=a%2Fb"))
        assertTrue(PCloudRedirectChainResolver.isPCloudPlaybackUrl("https://pcloud.com/get?sig=x"))
        assertFalse(PCloudRedirectChainResolver.isPCloudPlaybackUrl("http://c100.pcloud.com/get?sig=x"))
        assertFalse(PCloudRedirectChainResolver.isPCloudPlaybackUrl("https://pcloud.com.attacker.invalid/get?sig=x"))
        assertFalse(PCloudRedirectChainResolver.isPCloudPlaybackUrl("https://user@c100.pcloud.com/get?sig=x"))
        assertFalse(PCloudRedirectChainResolver.isPCloudPlaybackUrl("https://c100.pcloud.com:8443/get?sig=x"))
    }

    @Test
    fun `proxy route helper leaves other providers untouched and hides signed pCloud URLs`() {
        val proxy = PCloudPlaybackRedirectProxy(PCloudRedirectResponseSource { _, _, _ ->
            PCloudRedirectResponse(200, emptyMap())
        })
        proxy.use {
            val otherProviderUrl = "https://media.example.invalid/audio?token=provider-token"
            assertEquals(otherProviderUrl, proxy.routeIfPCloud(otherProviderUrl))

            val signedUrl = "https://c1.pcloud.com/audio?token=signed-provider-token"
            val routedUrl = proxy.routeIfPCloud(signedUrl)
            assertTrue(routedUrl.startsWith("http://127.0.0.1:"))
            assertFalse(routedUrl.contains("signed-provider-token"))
            assertFalse(routedUrl.contains("c1.pcloud.com"))
        }
    }

    @Test
    fun `expired and revoked route requests are refreshable rather than item missing`() {
        var requests = 0
        PCloudPlaybackRedirectProxy(PCloudRedirectResponseSource { _, _, _ ->
            requests++
            PCloudRedirectResponse(200, emptyMap())
        }).use { proxy ->
            val expired = proxy.register("https://c1.pcloud.com/audio", 1)
            val revoked = proxy.register("https://c1.pcloud.com/audio")
            proxy.release(revoked)
            for (url in listOf(expired, revoked)) {
                val connection = URI(url).toURL().openConnection() as java.net.HttpURLConnection
                try { assertEquals(403, connection.responseCode) } finally { connection.disconnect() }
            }
            assertEquals(0, requests)
        }
    }

    @Test
    fun `release closes an in-flight client and prevents new requests`() {
        val entered = java.util.concurrent.CountDownLatch(1)
        val unblock = java.util.concurrent.CountDownLatch(1)
        val responseClosed = java.util.concurrent.CountDownLatch(1)
        PCloudPlaybackRedirectProxy(PCloudRedirectResponseSource { _, _, _ ->
            entered.countDown()
            unblock.await(3, java.util.concurrent.TimeUnit.SECONDS)
            PCloudRedirectResponse(200, emptyMap(), closeAction = { responseClosed.countDown() })
        }).use { proxy ->
            val url = proxy.register("https://c1.pcloud.com/audio")
            val uri = URI(url)
            java.net.Socket(uri.host, uri.port).use { client ->
                client.soTimeout = 2_000
                client.getOutputStream().write("GET ${uri.rawPath} HTTP/1.1\r\nHost: localhost\r\n\r\n".toByteArray())
                assertTrue(entered.await(2, java.util.concurrent.TimeUnit.SECONDS))
                proxy.release(url)
                assertEquals(-1, client.getInputStream().read())
                unblock.countDown()
                assertTrue(responseClosed.await(2, java.util.concurrent.TimeUnit.SECONDS))
            }
        }
    }

    @Test
    fun `CDN 404 and 410 are access failures not provider file absence`() {
        for (status in listOf(404, 410)) {
            PCloudPlaybackRedirectProxy(PCloudRedirectResponseSource { _, _, _ ->
                PCloudRedirectResponse(status, emptyMap())
            }).use { proxy ->
                val url = proxy.register("https://c1.pcloud.com/audio")
                val connection = URI(url).toURL().openConnection() as java.net.HttpURLConnection
                try { assertEquals(403, connection.responseCode) } finally { connection.disconnect() }
            }
        }
    }

    @Test
    fun `bounded workers reject overflow and header deadline closes idle sockets`() {
        PCloudPlaybackRedirectProxy(
            PCloudRedirectResponseSource { _, _, _ -> PCloudRedirectResponse(200, emptyMap()) },
            maxWorkers = 1, maxQueuedRequests = 1, headerDeadlineMillis = 500, requestDeadlineMillis = 1_500,
        ).use { proxy ->
            val uri = URI(proxy.register("https://c1.pcloud.com/audio"))
            val clients = (1..3).map { java.net.Socket(uri.host, uri.port).apply { soTimeout = 2_000 } }
            try {
                clients.forEach { assertEquals(-1, it.getInputStream().read()) }
            } finally { clients.forEach { it.close() } }
        }
    }

    @Test
    fun `HEAD errors and bodyless upstream statuses never emit a body`() {
        for (status in listOf(204, 205, 304)) {
            PCloudPlaybackRedirectProxy(PCloudRedirectResponseSource { _, _, _ ->
                PCloudRedirectResponse(status, mapOf("Content-Length" to listOf("4")), ByteArrayInputStream("data".toByteArray()))
            }).use { proxy ->
                val route = proxy.register("https://c1.pcloud.com/audio")
                val success = rawResponse(route)
                assertTrue(success.startsWith("HTTP/1.1 $status"))
                when (status) {
                    204 -> assertFalse(success.contains("Content-Length:", ignoreCase = true))
                    205 -> assertTrue(success.contains("Content-Length: 0"))
                    304 -> assertTrue(success.contains("Content-Length: 4"))
                }
                assertFalse(success.contains("Transfer-Encoding:", ignoreCase = true))
                assertEquals("", success.substringAfter("\r\n\r\n"))
                proxy.release(route)
                val failure = rawResponse(route, "HEAD")
                assertTrue(failure.startsWith("HTTP/1.1 403"))
                assertEquals("", failure.substringAfter("\r\n\r\n"))
                assertTrue(failure.contains("Cache-Control: no-store"))
            }
        }
    }

    @Test
    fun `conflicting upstream content lengths fail before committing response`() {
        for (lengths in listOf(listOf("2", "4"), listOf("+4"), listOf("-1"), listOf("4,"))) {
            PCloudPlaybackRedirectProxy(PCloudRedirectResponseSource { _, _, _ ->
                PCloudRedirectResponse(200, mapOf("Content-Length" to lengths), ByteArrayInputStream("data".toByteArray()))
            }).use { proxy ->
                assertTrue(rawResponse(proxy.register("https://c1.pcloud.com/audio")).startsWith("HTTP/1.1 502"))
            }
        }
    }

    @Test
    fun `fixed length relay emits exactly the announced bytes and never caches capability`() {
        PCloudPlaybackRedirectProxy(PCloudRedirectResponseSource { _, _, _ ->
            PCloudRedirectResponse(200, mapOf("Content-Length" to listOf("2"), "Cache-Control" to listOf("public, max-age=3600")), ByteArrayInputStream("data".toByteArray()))
        }).use { proxy ->
            val response = rawResponse(proxy.register("https://c1.pcloud.com/audio"))
            assertEquals("da", response.substringAfter("\r\n\r\n"))
            assertTrue(response.contains("Cache-Control: no-store"))
            assertFalse(response.contains("max-age"))
        }
    }

    @Test
    fun `truncated fixed length response remains incomplete without a second HTTP response`() {
        PCloudPlaybackRedirectProxy(PCloudRedirectResponseSource { _, _, _ ->
            PCloudRedirectResponse(200, mapOf("Content-Length" to listOf("4")), ByteArrayInputStream("da".toByteArray()))
        }).use { proxy ->
            val response = rawResponse(proxy.register("https://c1.pcloud.com/audio"))
            assertTrue(response.startsWith("HTTP/1.1 200"))
            assertTrue(response.contains("Content-Length: 4"))
            assertEquals("da", response.substringAfter("\r\n\r\n"))
        }
    }

    private fun rawResponse(url: String, method: String = "GET"): String {
        val uri = URI(url)
        return java.net.Socket(uri.host, uri.port).use { client ->
            client.soTimeout = 2_000
            client.getOutputStream().write("$method ${uri.rawPath} HTTP/1.1\r\nHost: localhost\r\n\r\n".toByteArray())
            client.getInputStream().readBytes().toString(Charsets.ISO_8859_1)
        }
    }

    private fun resolver(
        requests: MutableList<URI>,
        response: (URI, Int) -> PCloudRedirectResponse,
    ) = PCloudRedirectChainResolver(responseSource = PCloudRedirectResponseSource { uri, _, _ ->
        requests += uri
        response(uri, requests.size)
    })

    private fun redirect(status: Int, location: String) = PCloudRedirectResponse(
        statusCode = status,
        headers = mapOf("Location" to listOf(location)),
    )
}
