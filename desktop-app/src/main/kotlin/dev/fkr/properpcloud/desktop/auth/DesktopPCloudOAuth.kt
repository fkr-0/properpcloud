package dev.fkr.properpcloud.desktop.auth

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import dev.fkr.properpcloud.source.pcloud.PCloudSession
import dev.fkr.properpcloud.source.pcloud.allowedPCloudApiHosts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import java.awt.Desktop
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** pCloud's documented client-only token flow; no distributed client secret. */
internal class DesktopPCloudOAuth(
    private val port: Int = CALLBACK_PORT,
    private val openBrowser: (URI) -> Unit = { uri ->
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(uri)
        } else {
            ProcessBuilder("xdg-open", uri.toASCIIString()).start()
        }
    },
) {
    suspend fun authorize(clientId: String): PCloudSession {
        require(validClientId(clientId)) { "Configure a public pCloud application ID first." }
        val state = nonce()
        val scriptNonce = nonce()
        val result = CompletableDeferred<PCloudSession>()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 4)
        val authority = "127.0.0.1:${server.address.port}"
        val origin = "http://$authority"
        try {
            server.createContext("/") { exchange ->
                try {
                    if (!exchange.remoteAddress.address.isLoopbackAddress ||
                        exchange.requestHeaders.getFirst("Host") != authority ||
                        exchange.requestURI.rawQuery != null
                    ) {
                        exchange.reply(403, "Invalid callback.")
                    } else if (exchange.requestURI.path == "/" && exchange.requestMethod == "GET") {
                        exchange.responseHeaders.set("Content-Security-Policy",
                            "default-src 'none'; script-src 'nonce-$scriptNonce'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'")
                        exchange.reply(200, callbackPage(scriptNonce), "text/html; charset=utf-8")
                    } else if (exchange.requestURI.path == "/complete" && exchange.requestMethod == "POST" &&
                        exchange.requestHeaders.getFirst("Origin") == origin &&
                        exchange.requestHeaders.getFirst("Content-Type") == "text/plain;charset=UTF-8"
                    ) {
                        val bytes = exchange.requestBody.readNBytes(8193)
                        val (session, failure) = try {
                            if (bytes.size > 8192) null to "callback-too-large"
                            else parseCallbackDetailed(bytes.toString(Charsets.UTF_8), state)
                        } finally {
                            bytes.fill(0)
                        }
                        if (session == null || result.isCompleted) {
                            exchange.reply(400, "Invalid or expired callback (${failure ?: "already-completed"}). Return to properpcloud and try again.")
                        } else {
                            // Reply before waking the awaiting coroutine, which closes the listener.
                            exchange.reply(200, "Signed in. Return to properpcloud.")
                            result.complete(session)
                        }
                    } else {
                        exchange.reply(404, "Invalid callback.")
                    }
                } catch (_: Exception) {
                    // Never log an exchange, URL fragment, or token.
                } finally {
                    exchange.close()
                }
            }
            server.start()
            openBrowser(authorizationUri(clientId, "$origin/", state))
            return withTimeout(180_000) { result.await() }
        } finally {
            server.stop(0)
            result.cancel()
        }
    }

    companion object {
        const val CALLBACK_PORT = 53683
        const val REDIRECT_URI = "http://127.0.0.1:53683/"

        fun validClientId(value: String): Boolean =
            value.length in 1..512 && value.all { it.isLetterOrDigit() || it in "-_." }

        fun bundledClientId(): String =
            DesktopPCloudOAuth::class.java.getResourceAsStream("/pcloud-client-id.txt")
                ?.bufferedReader()?.use { it.readText().trim() }?.takeIf(::validClientId).orEmpty()

        internal fun authorizationUri(clientId: String, redirect: String, state: String): URI {
            fun enc(value: String) = URLEncoder.encode(value, Charsets.UTF_8)
            return URI.create("https://my.pcloud.com/oauth2/authorize?client_id=${enc(clientId)}" +
                "&response_type=token&redirect_uri=${enc(redirect)}&state=${enc(state)}")
        }

        internal fun parseCallback(fragment: String, expectedState: String): PCloudSession? =
            parseCallbackDetailed(fragment, expectedState).first

        /**
         * Returns the session, or a secret-free failure reason (a fixed code, never a value) that is
         * safe to show on the loopback page and to put in a bug report.
         */
        internal fun parseCallbackDetailed(fragment: String, expectedState: String): Pair<PCloudSession?, String?> {
            val fields = mutableMapOf<String, String>()
            try {
                for (entry in fragment.removePrefix("#").split('&')) {
                    if (entry.isEmpty()) continue
                    val parts = entry.split('=', limit = 2)
                    val key = URLDecoder.decode(parts[0], Charsets.UTF_8)
                    val value = URLDecoder.decode(parts.getOrElse(1) { "" }, Charsets.UTF_8)
                    if (fields.put(key, value) != null && key in setOf("state", "access_token", "hostname", "uid", "userid")) {
                        return null to "duplicate-$key"
                    }
                }
            } catch (_: IllegalArgumentException) {
                return null to "malformed-encoding"
            }
            if ("error" in fields) return null to "provider-error-${fields["error"].orEmpty().filter { it.isLetterOrDigit() || it == '_' }.take(40)}"
            val state = fields["state"] ?: return null to "missing-state"
            if (!MessageDigest.isEqual(state.toByteArray(Charsets.UTF_8), expectedState.toByteArray(Charsets.UTF_8))) {
                return null to "state-mismatch"
            }
            val token = fields["access_token"] ?: return null to "missing-access_token"
            if (token.length !in 1..512 || token.any { it.isWhitespace() || it.isISOControl() }) return null to "invalid-access_token"
            fields["token_type"]?.let { if (!it.equals("bearer", ignoreCase = true)) return null to "unsupported-token_type" }
            val host = fields["hostname"]?.lowercase()
            val locationHost = when (fields["locationid"]) {
                null -> null
                "1" -> "api.pcloud.com"
                "2" -> "eapi.pcloud.com"
                else -> return null to "unknown-locationid"
            }
            val apiHost = host ?: locationHost ?: return null to "missing-hostname-and-locationid"
            if (apiHost !in allowedPCloudApiHosts) return null to "unexpected-hostname"
            if (locationHost != null && locationHost != apiHost) return null to "hostname-locationid-mismatch"
            // The user id is informational only (never used to authorize a request); pCloud names it
            // `uid` or `userid` depending on the endpoint, so accept either and tolerate absence.
            val rawUid = fields["uid"] ?: fields["userid"]
            val uid = if (rawUid == null) 0L else rawUid.toLongOrNull()?.takeIf { it >= 0 } ?: return null to "invalid-uid"
            return runCatching { PCloudSession(token, apiHost, uid) }
                .fold({ it to null }, { null to "invalid-session" })
        }

        private fun nonce(): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })

        private fun callbackPage(nonce: String) = """
            <!doctype html><meta charset="utf-8"><title>properpcloud</title>
            <p id="status">Completing sign-in…</p>
            <script nonce="$nonce">
            const fragment = location.hash.slice(1);
            history.replaceState(null, "", "/");
            const status = document.getElementById("status");
            if (!fragment) { status.textContent = "No authorization received. Return to properpcloud."; }
            else { fetch("/complete", {method:"POST", headers:{"Content-Type":"text/plain;charset=UTF-8"}, body:fragment, credentials:"omit"})
              .then(r => r.text()).then(t => {status.textContent=t;})
              .catch(() => {status.textContent="Callback failed. Return to properpcloud.";}); }
            </script>
        """.trimIndent()
    }
}

private fun HttpExchange.reply(code: Int, message: String, type: String = "text/plain; charset=utf-8") {
    responseHeaders.set("Content-Type", type)
    responseHeaders.set("Cache-Control", "no-store")
    responseHeaders.set("Referrer-Policy", "no-referrer")
    responseHeaders.set("X-Content-Type-Options", "nosniff")
    val bytes = message.toByteArray(Charsets.UTF_8)
    sendResponseHeaders(code, bytes.size.toLong())
    responseBody.use { it.write(bytes) }
}
