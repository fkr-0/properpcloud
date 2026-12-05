package dev.fkr.properpcloud.desktop.auth

import dev.fkr.properpcloud.source.pcloud.PCloudTokenKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.net.URI
import java.net.URLDecoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

class DesktopPCloudOAuthTest {
    private fun fragment(state: String, host: String = "eapi.pcloud.com") =
        "access_token=synthetic-token&token_type=bearer&uid=42&state=$state&locationid=2&hostname=$host"

    @Test
    fun rejectsMismatchedStateHostRegionAndDuplicateFields() {
        assertNull(DesktopPCloudOAuth.parseCallback(fragment("wrong"), "expected"))
        assertNull(DesktopPCloudOAuth.parseCallback(fragment("expected", "api.pcloud.com"), "expected"))
        assertNull(DesktopPCloudOAuth.parseCallback(fragment("expected", "example.invalid"), "expected"))
        assertNull(DesktopPCloudOAuth.parseCallback(fragment("expected") + "&state=expected", "expected"))
        assertNull(DesktopPCloudOAuth.parseCallback("error=access_denied&state=expected", "expected"))
        val session = requireNotNull(DesktopPCloudOAuth.parseCallback(fragment("expected"), "expected"))
        assertEquals(42L, session.userId)
        assertEquals("eapi.pcloud.com", session.apiHost)
        assertEquals(PCloudTokenKind.OAUTH_BEARER, session.tokenKind)
        assertFalse(session.toString().contains("synthetic-token"))
    }

    @Test
    fun loopbackAcceptsOnlyMatchingCallbackAndReturnsBearerSession() = runBlocking {
        var callback: URI? = null
        val client = HttpClient.newHttpClient()
        val oauth = DesktopPCloudOAuth(port = 0, openBrowser = { url ->
            assertEquals("my.pcloud.com", url.host)
            val query = url.rawQuery.split('&').associate {
                val parts = it.split('=', limit = 2)
                parts[0] to URLDecoder.decode(parts[1], Charsets.UTF_8)
            }
            assertEquals("token", query["response_type"])
            assertFalse(query.containsKey("client_secret"))
            val redirect = URI.create(query.getValue("redirect_uri"))
            callback = redirect
            assertEquals("127.0.0.1", redirect.host)
            val origin = "http://" + redirect.authority
            val page = client.send(HttpRequest.newBuilder(redirect).GET().build(), HttpResponse.BodyHandlers.ofString())
            assertEquals(200, page.statusCode())
            assertEquals("no-store", page.headers().firstValue("Cache-Control").orElse(""))
            assertTrue(page.body().contains("history.replaceState"))
            fun submit(value: String, requestOrigin: String): Int =
                client.send(
                    HttpRequest.newBuilder(redirect.resolve("complete"))
                        .header("Origin", requestOrigin)
                        .header("Content-Type", "text/plain;charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(value)).build(),
                    HttpResponse.BodyHandlers.ofString(),
                ).statusCode()
            assertEquals(404, submit(fragment(query.getValue("state")), "https://example.invalid"))
            assertEquals(400, submit(fragment("wrong"), origin))
            assertEquals(200, submit(fragment(query.getValue("state")), origin))
        })
        val session = oauth.authorize("test-client")
        assertEquals("synthetic-token", session.accessToken)
        assertEquals("eapi.pcloud.com", session.apiHost)
        assertNotNull(callback)
    }
}
