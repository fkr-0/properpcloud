package dev.fkr.properpcloud.source.pcloud

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.atomic.AtomicBoolean

/** A deliberately URL-free failure; signed playback capabilities must never enter diagnostics. */
class PCloudRedirectException internal constructor(val reason: Reason) : IOException(
    when (reason) {
        Reason.INVALID_TARGET -> "pCloud playback redirect target was rejected"
        Reason.DOWNGRADE -> "pCloud playback redirect attempted an HTTPS downgrade"
        Reason.UNTRUSTED_HOST -> "pCloud playback redirect host was rejected"
        Reason.MALFORMED_LOCATION -> "pCloud playback redirect response was malformed"
        Reason.LOOP -> "pCloud playback redirect loop was rejected"
        Reason.TOO_MANY_HOPS -> "pCloud playback redirect limit was exceeded"
        Reason.REQUEST_FAILED -> "pCloud playback request failed"
    },
) {
    enum class Reason { INVALID_TARGET, DOWNGRADE, UNTRUSTED_HOST, MALFORMED_LOCATION, LOOP, TOO_MANY_HOPS, REQUEST_FAILED }
}

/** One response from a no-auto-redirect HTTP transport. The body remains streaming. */
class PCloudRedirectResponse(
    val statusCode: Int,
    val headers: Map<String, List<String>>,
    val body: java.io.InputStream? = null,
    private val closeAction: () -> Unit = {},
) : AutoCloseable {
    fun headerValues(name: String): List<String> = headers.entries
        .filter { it.key.equals(name, ignoreCase = true) }
        .flatMap { it.value }

    private val closed = AtomicBoolean(false)

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { body?.close() }
        runCatching(closeAction)
    }
}

/** Injectable response seam used by tests and by the production HTTP transport. */
fun interface PCloudRedirectResponseSource {
    fun execute(uri: URI, method: String, requestHeaders: Map<String, List<String>>): PCloudRedirectResponse
}

class PCloudRedirectChainResolver(
    private val responseSource: PCloudRedirectResponseSource,
    private val maxRedirectHops: Int = DEFAULT_MAX_REDIRECT_HOPS,
) {
    init { require(maxRedirectHops >= 0) { "maxRedirectHops must not be negative" } }

    /** Resolves redirects manually. Request headers and raw signed query octets stay unchanged. */
    fun resolve(
        initialUrl: String,
        method: String = "GET",
        requestHeaders: Map<String, List<String>> = emptyMap(),
    ): Result {
        require(method == "GET" || method == "HEAD") { "only GET and HEAD are supported" }
        val safeHeaders = playbackRequestHeaders(requestHeaders)
        var target = parseTarget(initialUrl)
        var hops = 0
        val visited = linkedSetOf(loopKey(target))
        while (true) {
            val response = try {
                responseSource.execute(target, method, safeHeaders)
            } catch (error: PCloudRedirectException) {
                throw error
            } catch (_: Exception) {
                throw PCloudRedirectException(PCloudRedirectException.Reason.REQUEST_FAILED)
            }
            if (response.statusCode !in REDIRECT_STATUS_CODES) return Result(target, response, hops)

            val locations = response.headerValues("Location")
            if (locations.size != 1) {
                response.close()
                throw PCloudRedirectException(PCloudRedirectException.Reason.MALFORMED_LOCATION)
            }
            val location = locations.single().trim(' ', '\t')
            if (location.isEmpty() || location.any { it.code < 0x20 || it.code == 0x7f }) {
                response.close()
                throw PCloudRedirectException(PCloudRedirectException.Reason.MALFORMED_LOCATION)
            }
            if (hops >= maxRedirectHops) {
                response.close()
                throw PCloudRedirectException(PCloudRedirectException.Reason.TOO_MANY_HOPS)
            }
            val next = try {
                target.resolve(URI(location))
            } catch (_: Exception) {
                response.close()
                throw PCloudRedirectException(PCloudRedirectException.Reason.MALFORMED_LOCATION)
            }
            try {
                validateTarget(next, target)
            } catch (error: PCloudRedirectException) {
                response.close()
                throw error
            }
            if (!visited.add(loopKey(next))) {
                response.close()
                throw PCloudRedirectException(PCloudRedirectException.Reason.LOOP)
            }
            response.close()
            target = next
            hops += 1
        }
    }

    class Result internal constructor(
        val finalUri: URI,
        val response: PCloudRedirectResponse,
        val redirectHops: Int,
    ) : AutoCloseable {
        override fun close() = response.close()
    }

    companion object {
        const val DEFAULT_MAX_REDIRECT_HOPS = 8
        private val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)

        /** Only pCloud's HTTPS content namespace is routed through the guarded proxy. */
        fun isPCloudPlaybackUrl(value: String): Boolean = try {
            validateTarget(URI(value), previous = null)
            true
        } catch (_: Exception) { false }

        private fun parseTarget(value: String): URI {
            val uri = try { URI(value) } catch (_: Exception) {
                throw PCloudRedirectException(PCloudRedirectException.Reason.INVALID_TARGET)
            }
            validateTarget(uri, previous = null)
            return uri
        }

        private fun validateTarget(uri: URI, previous: URI?) {
            if (!uri.isAbsolute || uri.isOpaque || uri.rawUserInfo != null || uri.rawFragment != null ||
                uri.rawPath.isNullOrEmpty() || !uri.rawPath.startsWith("/")
            ) throw PCloudRedirectException(PCloudRedirectException.Reason.INVALID_TARGET)
            if (!uri.scheme.equals("https", ignoreCase = true)) {
                val reason = if (previous?.scheme.equals("https", ignoreCase = true) &&
                    uri.scheme.equals("http", ignoreCase = true)
                ) PCloudRedirectException.Reason.DOWNGRADE else PCloudRedirectException.Reason.INVALID_TARGET
                throw PCloudRedirectException(reason)
            }
            val host = uri.host ?: throw PCloudRedirectException(PCloudRedirectException.Reason.INVALID_TARGET)
            val canonicalHost = runCatching {
                java.net.IDN.toASCII(host.removeSuffix("."), java.net.IDN.USE_STD3_ASCII_RULES)
                    .lowercase(Locale.ROOT)
            }.getOrNull() ?: throw PCloudRedirectException(PCloudRedirectException.Reason.INVALID_TARGET)
            if (canonicalHost != "pcloud.com" && !canonicalHost.endsWith(".pcloud.com")) {
                throw PCloudRedirectException(PCloudRedirectException.Reason.UNTRUSTED_HOST)
            }
            if (uri.port != -1 && uri.port != 443) {
                throw PCloudRedirectException(PCloudRedirectException.Reason.INVALID_TARGET)
            }
        }

        private fun loopKey(uri: URI): String {
            val host = requireNotNull(uri.host).removeSuffix(".").lowercase(Locale.ROOT)
            val port = if (uri.port == -1) 443 else uri.port
            return "https://$host:$port${uri.rawPath}?${uri.rawQuery.orEmpty()}"
        }
    }
}

/** Only HTTP representation negotiation is forwarded; credentials and arbitrary headers never are. */
private fun playbackRequestHeaders(headers: Map<String, List<String>>): Map<String, List<String>> {
    val nominated = headers.entries.filter { it.key.equals("Connection", true) }
        .flatMap { it.value }.flatMap { it.split(',') }
        .map { it.trim().lowercase(Locale.ROOT) }.toSet()
    val allowed = setOf("range", "if-range", "if-none-match", "if-modified-since", "accept", "user-agent")
    return headers.filterKeys { it.lowercase(Locale.ROOT) in allowed && it.lowercase(Locale.ROOT) !in nominated }
}

/** Ephemeral playback capability; closing it also revokes active reads. */
class PCloudPlaybackRoute internal constructor(val url: String, private val revoke: () -> Unit) : AutoCloseable {
    private val closed = AtomicBoolean(false)
    override fun close() { if (closed.compareAndSet(false, true)) revoke() }
    override fun toString(): String = "PCloudPlaybackRoute(<redacted>)"
}

/** A short-lived loopback HTTP bridge for players that follow redirects internally. */
class PCloudPlaybackRedirectProxy(
    private val responseSource: PCloudRedirectResponseSource? = null,
    private val maxRedirectHops: Int = PCloudRedirectChainResolver.DEFAULT_MAX_REDIRECT_HOPS,
    maxWorkers: Int = 4,
    maxQueuedRequests: Int = 8,
    private val headerDeadlineMillis: Long = 15_000,
    private val requestDeadlineMillis: Long = 30 * 60_000L,
) : AutoCloseable {
    init {
        require(maxWorkers > 0 && maxQueuedRequests > 0)
        require(headerDeadlineMillis > 0 && requestDeadlineMillis >= headerDeadlineMillis)
    }
    private val closed = AtomicBoolean(false)
    private data class RegisteredRoute(val signedUrl: String, val expiresAtEpochMillis: Long?)
    private val routes = LinkedHashMap<String, RegisteredRoute>()
    // One lock joins route admission, release and active connection ownership.
    private val active = mutableSetOf<ActiveRequest>()
    private val workers = ThreadPoolExecutor(
        maxWorkers, maxWorkers, 0, TimeUnit.MILLISECONDS, ArrayBlockingQueue(maxQueuedRequests),
        { runnable -> Thread(runnable, "pcloud-playback-proxy-worker").apply { isDaemon = true } },
    )
    private val deadlines = ScheduledThreadPoolExecutor(1) { runnable ->
        Thread(runnable, "pcloud-playback-proxy-deadlines").apply { isDaemon = true }
    }.apply { removeOnCancelPolicy = true }
    private val transport = if (responseSource == null) OkHttpPCloudRedirectResponseSource() else null
    private val server = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
    private val acceptThread = Thread(::acceptConnections, "pcloud-playback-proxy").apply { isDaemon = true; start() }

    private class ActiveRequest(val socket: Socket) {
        private val cancelled = AtomicBoolean(false)
        private var call: Call? = null
        // Accessed only under the routes lock.
        var routeToken: String? = null

        @Synchronized
        fun attach(call: Call) {
            if (cancelled.get()) {
                call.cancel()
                throw IOException("playback request cancelled")
            }
            this.call = call
        }

        fun checkActive() {
            if (cancelled.get()) throw IOException("playback request cancelled")
        }

        fun cancel() {
            if (!cancelled.compareAndSet(false, true)) return
            runCatching { socket.close() }
            synchronized(this) { call?.cancel(); call = null }
        }
    }

    /** Returns a localhost URL containing only a random route token. */
    fun register(signedUrl: String, expiresAtEpochMillis: Long? = null): String {
        check(!closed.get()) { "playback proxy is closed" }
        require(PCloudRedirectChainResolver.isPCloudPlaybackUrl(signedUrl)) {
            "only validated pCloud HTTPS playback URLs can be proxied"
        }
        val token = UUID.randomUUID().toString().replace("-", "")
        synchronized(routes) {
            check(!closed.get()) { "playback proxy is closed" }
            val now = System.currentTimeMillis()
            routes.entries.removeIf { (_, route) ->
                route.expiresAtEpochMillis?.let { it <= now } == true
            }
            routes[token] = RegisteredRoute(signedUrl, expiresAtEpochMillis)
            while (routes.size > MAX_ACTIVE_ROUTES) {
                val oldest = routes.keys.first()
                routes.remove(oldest)
                active.filter { it.routeToken == oldest }.forEach { it.cancel() }
            }
        }
        return "http://127.0.0.1:${server.localPort}/stream/$token"
    }

    fun registerRoute(signedUrl: String, expiresAtEpochMillis: Long? = null): PCloudPlaybackRoute {
        val url = register(signedUrl, expiresAtEpochMillis)
        return PCloudPlaybackRoute(url) { release(url) }
    }

    /** Preserve non-pCloud source URLs exactly; only signed pCloud links are proxied. */
    fun routeIfPCloud(signedUrl: String, expiresAtEpochMillis: Long? = null): String =
        if (PCloudRedirectChainResolver.isPCloudPlaybackUrl(signedUrl)) {
            register(signedUrl, expiresAtEpochMillis)
        } else {
            signedUrl
        }

    fun release(proxyUrl: String?) {
        val token = proxyUrl?.substringAfter("/stream/", "")?.substringBefore('?').orEmpty()
        if (token.matches(Regex("[a-f0-9]{32}"))) synchronized(routes) {
            routes.remove(token)
            active.filter { it.routeToken == token }.forEach { it.cancel() }
        }
    }

    private fun acceptConnections() {
        while (!closed.get()) {
            val socket = try { server.accept() } catch (_: IOException) { return }
            val request = ActiveRequest(socket)
            synchronized(routes) {
                if (closed.get()) {
                    request.cancel()
                    return
                }
                active.add(request)
            }
            var headerDeadline: java.util.concurrent.ScheduledFuture<*>? = null
            var requestDeadline: java.util.concurrent.ScheduledFuture<*>? = null
            try {
                headerDeadline = deadlines.schedule({ request.cancel() }, headerDeadlineMillis, TimeUnit.MILLISECONDS)
                requestDeadline = deadlines.schedule({ request.cancel() }, requestDeadlineMillis, TimeUnit.MILLISECONDS)
                val header = headerDeadline
                val total = requestDeadline
                workers.execute {
                    try {
                        request.checkActive()
                        handle(request) { header.cancel(false) }
                    } catch (_: IOException) {
                        // Cancellation and deadline expiry terminate this connection only.
                    } finally {
                        header.cancel(false)
                        total.cancel(false)
                        request.cancel()
                        synchronized(routes) { active.remove(request) }
                    }
                }
            } catch (_: RejectedExecutionException) {
                headerDeadline?.cancel(false)
                requestDeadline?.cancel(false)
                request.cancel()
                synchronized(routes) { active.remove(request) }
            }
        }
    }

    private fun handle(request: ActiveRequest, headersRead: () -> Unit) {
        request.socket.use { client ->
            var responseCommitted = false
            var headRequest = false
            try {
                client.soTimeout = CLIENT_READ_TIMEOUT_MILLIS
                val input = BufferedInputStream(client.getInputStream())
                val output = BufferedOutputStream(client.getOutputStream())
                val requestLine = readLine(input, MAX_REQUEST_LINE_BYTES) ?: return
                val requestParts = requestLine.split(' ')
                if (requestParts.size != 3 || requestParts[2] !in setOf("HTTP/1.0", "HTTP/1.1")) {
                    writeError(output, 400, "Bad Request", headRequest); return
                }
                val method = requestParts[0]
                headRequest = method == "HEAD"
                if (method !in setOf("GET", "HEAD")) { writeError(output, 405, "Method Not Allowed", headRequest); return }
                val path = requestParts[1]
                val token = path.removePrefix("/stream/")
                if (!path.startsWith("/stream/") || !token.matches(Regex("[a-f0-9]{32}"))) {
                    writeError(output, 404, "Not Found", headRequest); return
                }
                val upstreamUrl = routeUrl(token, request)
                if (upstreamUrl == null) { writeError(output, 403, "Forbidden", headRequest); return }
                val requestHeaders = readHeaders(input)
                if (requestHeaders == null) { writeError(output, 400, "Bad Request", headRequest); return }
                if (requestHeaders.keys.any { it.equals("Transfer-Encoding", true) } ||
                    requestHeaders.entries.any { (name, values) ->
                        name.equals("Content-Length", true) && values.any { it.toLongOrNull() != 0L }
                    }
                ) { writeError(output, 400, "Bad Request", headRequest); return }
                headersRead()
                val forwardingHeaders = playbackRequestHeaders(requestHeaders)
                val scopedSource = PCloudRedirectResponseSource { uri, verb, headers ->
                    request.checkActive()
                    val response = responseSource?.execute(uri, verb, headers)
                        ?: requireNotNull(transport).execute(uri, verb, headers, request::attach)
                    try {
                        request.checkActive()
                        response
                    } catch (error: IOException) {
                        response.close()
                        throw error
                    }
                }
                val result = PCloudRedirectChainResolver(scopedSource, maxRedirectHops)
                    .resolve(upstreamUrl, method, forwardingHeaders)
                result.use {
                    request.checkActive()
                    // A missing CDN capability is not proof of missing provider media.
                    // Expose an access failure so both clients renew by stable identity.
                    if (it.response.statusCode in setOf(404, 410)) {
                        writeError(output, 403, "Forbidden", headRequest)
                        return@use
                    }
                    writeUpstreamResponse(output, it.response, method) {
                        request.checkActive()
                        responseCommitted = true
                    }
                }
            } catch (_: PCloudRedirectException) {
                if (!responseCommitted) {
                    runCatching { writeError(BufferedOutputStream(client.getOutputStream()), 502, "Bad Gateway", headRequest) }
                }
            } catch (_: Exception) {
                if (!responseCommitted) {
                    runCatching { writeError(BufferedOutputStream(client.getOutputStream()), 502, "Bad Gateway", headRequest) }
                }
            }
        }
    }

    private fun routeUrl(token: String, request: ActiveRequest): String? = synchronized(routes) {
        request.checkActive()
        if (closed.get()) return@synchronized null
        val route = routes[token] ?: return@synchronized null
        if (route.expiresAtEpochMillis?.let { it <= System.currentTimeMillis() } == true) {
            routes.remove(token)
            null
        } else {
            request.routeToken = token
            route.signedUrl
        }
    }

    private fun readHeaders(input: BufferedInputStream): Map<String, List<String>>? {
        val headers = linkedMapOf<String, MutableList<String>>()
        var total = 0
        while (true) {
            val line = readLine(input, MAX_HEADER_LINE_BYTES) ?: return null
            total += line.length
            if (total > MAX_HEADER_BYTES) return null
            if (line.isEmpty()) return headers
            val separator = line.indexOf(':')
            if (separator <= 0) return null
            val name = line.substring(0, separator).trim()
            val value = line.substring(separator + 1).trim(' ', '\t')
            if (!name.matches(Regex("[!#$%&'*+.^_`|~0-9A-Za-z-]+")) ||
                value.any { (it.code < 0x20 && it != '\t') || it.code == 0x7f }
            ) return null
            headers.getOrPut(name) { mutableListOf() }.add(value)
        }
    }

    private fun writeUpstreamResponse(
        output: BufferedOutputStream,
        response: PCloudRedirectResponse,
        method: String,
        onHeadersCommitted: () -> Unit,
    ) {
        val lengths = response.headerValues("Content-Length")
            .flatMap { it.split(',') }.map { it.trim() }
        val contentLength = lengths.firstOrNull()?.toLongOrNull()
        if (lengths.isNotEmpty() && (contentLength == null || contentLength < 0 ||
                lengths.any { it.isEmpty() || it.any { digit -> digit !in '0'..'9' } || it.toLongOrNull() != contentLength })) {
            throw IOException("invalid upstream content length")
        }
        val bodyAllowed = method != "HEAD" && response.statusCode !in 100..199 &&
            response.statusCode !in setOf(204, 205, 304)
        val chunked = bodyAllowed && contentLength == null && response.body != null
        onHeadersCommitted()
        output.write("HTTP/1.1 ${response.statusCode} ${reasonPhrase(response.statusCode)}\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        response.headers.filterKeys { it.lowercase(Locale.ROOT) in RESPONSE_HEADER_ALLOWLIST }
            .forEach { (name, values) ->
                values.filter { value -> value.none { it == '\r' || it == '\n' } }.forEach { value ->
                    output.write("$name: $value\r\n".toByteArray(StandardCharsets.ISO_8859_1))
                }
            }
        if (response.statusCode == 205) {
            output.write("Content-Length: 0\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        } else if (response.statusCode !in 100..199 && response.statusCode != 204 && contentLength != null) {
            output.write("Content-Length: $contentLength\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        } else if (chunked) {
            output.write("Transfer-Encoding: chunked\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        }
        // A loopback route is an ephemeral capability, not a cacheable media identity.
        output.write("Cache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        output.flush()
        if (bodyAllowed) {
            val body = response.body
            if (body == null && contentLength != null && contentLength > 0) {
                throw IOException("missing upstream response body")
            }
            if (body != null) {
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var remaining = contentLength
                while (remaining == null || remaining > 0) {
                    val limit = remaining?.coerceAtMost(buffer.size.toLong())?.toInt() ?: buffer.size
                    val read = body.read(buffer, 0, limit)
                    if (read < 0) {
                        if (remaining != null && remaining > 0) throw IOException("truncated upstream response")
                        break
                    }
                    if (read == 0) continue
                    if (chunked) output.write("${read.toString(16)}\r\n".toByteArray(StandardCharsets.US_ASCII))
                    output.write(buffer, 0, read)
                    if (chunked) output.write("\r\n".toByteArray(StandardCharsets.US_ASCII))
                    remaining = remaining?.minus(read.toLong())
                    output.flush()
                }
                if (chunked) output.write("0\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
            }
        }
        output.flush()
    }

    private fun writeError(output: BufferedOutputStream, status: Int, reason: String, headRequest: Boolean) {
        val body = "pCloud playback request rejected\n".toByteArray(StandardCharsets.UTF_8)
        output.write("HTTP/1.1 $status $reason\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        if (!headRequest) output.write(body)
        output.flush()
    }

    private fun readLine(input: BufferedInputStream, maxBytes: Int): String? {
        val bytes = ByteArrayOutputStream()
        while (bytes.size() <= maxBytes) {
            val value = input.read()
            if (value < 0) return null
            if (value == '\n'.code) {
                val result = bytes.toByteArray()
                if (result.isEmpty() || result.last() != '\r'.code.toByte()) return null
                return String(result, 0, result.size - 1, StandardCharsets.ISO_8859_1)
            }
            bytes.write(value)
        }
        return null
    }

    private fun reasonPhrase(status: Int): String = when (status) {
        200 -> "OK"; 206 -> "Partial Content"; 204 -> "No Content"
        301 -> "Moved Permanently"; 302 -> "Found"; 303 -> "See Other"
        304 -> "Not Modified"; 307 -> "Temporary Redirect"; 308 -> "Permanent Redirect"
        400 -> "Bad Request"; 401 -> "Unauthorized"; 403 -> "Forbidden"; 404 -> "Not Found"
        405 -> "Method Not Allowed"; 410 -> "Gone"; 416 -> "Range Not Satisfiable"
        500 -> "Internal Server Error"; 502 -> "Bad Gateway"; 503 -> "Service Unavailable"
        else -> "Upstream Response"
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(routes) {
            routes.clear()
            active.forEach { it.cancel() }
            active.clear()
        }
        runCatching { server.close() }
        workers.shutdownNow()
        deadlines.shutdownNow()
        transport?.close()
        runCatching { acceptThread.join(250) }
    }

    private companion object {
        const val CLIENT_READ_TIMEOUT_MILLIS = 30_000
        const val MAX_REQUEST_LINE_BYTES = 8_192
        const val MAX_HEADER_LINE_BYTES = 8_192
        const val MAX_HEADER_BYTES = 32_768
        const val MAX_ACTIVE_ROUTES = 128
        val RESPONSE_HEADER_ALLOWLIST = setOf(
            "accept-ranges", "content-disposition", "content-encoding", "content-language",
            "content-range", "content-type", "date", "etag", "expires", "last-modified", "retry-after", "vary",
        )
    }
}

private class OkHttpPCloudRedirectResponseSource : AutoCloseable {
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun execute(
        uri: URI,
        method: String,
        requestHeaders: Map<String, List<String>>,
        attach: (Call) -> Unit,
    ): PCloudRedirectResponse {
        val request = Request.Builder().url(uri.toASCIIString()).method(method, null)
            .header("Accept-Encoding", "identity")
        requestHeaders.forEach { (name, values) -> values.forEach { request.addHeader(name, it) } }
        val call = client.newCall(request.build())
        attach(call)
        val response = call.execute()
        return try {
            PCloudRedirectResponse(
                response.code,
                response.headers.toMultimap(),
                if (method == "HEAD" || response.code in setOf(301, 302, 303, 307, 308)) null
                else response.body.byteStream(),
            ) { response.close() }
        } catch (error: Exception) {
            response.close()
            throw error
        }
    }

    override fun close() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
    }
}
