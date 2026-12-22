package dev.fkr.properpcloud.source.pcloud

import com.google.gson.JsonParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Creates a pCloud public link for a file id. Implementations must never log the credential. */
internal fun interface PCloudPublicLinkTransport {
    fun createFilePublicLink(fileId: Long): String
}

internal class HttpPCloudPublicLinkTransport(
    private val session: PCloudSession,
) : PCloudPublicLinkTransport {
    override fun createFilePublicLink(fileId: Long): String {
        val query = buildString {
            append("fileid=").append(fileId)
            if (session.tokenKind == PCloudTokenKind.LEGACY_AUTH_TOKEN) {
                append("&auth=").append(URLEncoder.encode(session.accessToken, "UTF-8"))
            }
        }
        val connection = URL("https://${session.apiHost}/getfilepublink?$query").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            if (session.tokenKind == PCloudTokenKind.OAUTH_BEARER) {
                connection.setRequestProperty("Authorization", "Bearer ${session.accessToken}")
            }
            if (connection.responseCode != 200) throw IOException("pCloud public link request failed (HTTP ${connection.responseCode})")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return parsePCloudPublicLinkResponse(body)
        } finally {
            connection.disconnect()
        }
    }
}

internal fun parsePCloudPublicLinkResponse(body: String): String {
    val json = runCatching { JsonParser.parseString(body).asJsonObject }
        .getOrElse { throw IOException("pCloud returned an unreadable public link response") }
    val result = json.get("result")?.asInt ?: -1
    if (result != 0) {
        val error = json.get("error")?.asString ?: "error $result"
        throw IOException("pCloud refused to create a public link: $error")
    }
    val link = json.get("link")?.asString
    if (link.isNullOrBlank()) throw IOException("pCloud response contained no public link")
    val uri = runCatching { java.net.URI(link) }.getOrNull()
    val host = uri?.host?.lowercase()
    require(uri?.scheme == "https" && host != null && (host.endsWith(".pcloud.link") || host.endsWith(".pcloud.com") || host == "pcloud.link" || host == "pcloud.com")) {
        "pCloud returned an unexpected public link host"
    }
    return link
}
