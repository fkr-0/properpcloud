package dev.fkr.properpcloud.source.pcloud

import com.pcloud.sdk.ApiClient
import com.pcloud.sdk.Call
import com.pcloud.sdk.FileLink
import com.pcloud.sdk.RemoteFile
import dev.fkr.properpcloud.core.model.NodeId
import dev.fkr.properpcloud.core.model.StreamResolutionException
import dev.fkr.properpcloud.core.model.StreamResolutionFailureKind
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URI
import java.net.URL
import java.util.Date

class PCloudStreamResolutionTest {
    @Test
    fun resolvesEachStableFileIdFreshAndPropagatesExpiryAndRegistryMime() = runTest {
        val firstExpiry = 1_800_000_000_000L
        val second = PCloudStreamCapability(
            fileName = "spoken-word.WEBM",
            contentType = "application/octet-stream",
            url = pCloudUrl("https://c1.pcloud.com/second?signature=second-secret"),
            candidateUrls = listOf(pCloudUrl("https://c1.pcloud.com/second?signature=second-secret")),
            expiresAtEpochMillis = null,
        )
        val transport = RecordingStreamTransport(
            listOf(
                PCloudStreamCapability(
                    fileName = "spoken-word.WEBM",
                    contentType = null,
                    url = pCloudUrl("https://c63.pcloud.com/first?signature=first-secret"),
                    candidateUrls = listOf(pCloudUrl("https://c63.pcloud.com/first?signature=first-secret")),
                    expiresAtEpochMillis = firstExpiry,
                ),
                second,
            ),
        )
        val source = PCloudAudioSource(
            client = unsupportedClient(),
            metadataTransport = unusedMetadataTransport(),
            streamTransport = transport,
        )

        val firstHandle = source.resolveStream(NodeId("pcloud:file:42"))
        val secondHandle = source.resolveStream(NodeId("pcloud:file:42"))

        assertEquals(listOf(42L, 42L), transport.requestedFileIds)
        assertEquals("https://c63.pcloud.com/first?signature=first-secret", firstHandle.url)
        assertEquals(firstExpiry, firstHandle.expiresAtEpochMillis)
        assertEquals("audio/webm", firstHandle.contentType)
        assertEquals(second.url.toExternalForm(), secondHandle.url)
        assertEquals(null, secondHandle.expiresAtEpochMillis)
        assertEquals("audio/webm", secondHandle.contentType)
        assertFalse(second.toString().contains("second-secret"))
    }

    @Test
    fun sdkTransportReloadsTheStableIdAndMintsANewLinkOnEveryCall() = runTest {
        val firstUrl = pCloudUrl("https://c63.pcloud.com/first?signature=first")
        val secondUrl = pCloudUrl("https://c1.pcloud.com/second?signature=second")
        val remoteFiles = ArrayDeque(
            listOf(
                remoteFile(42L, "spoken.WEBM", null),
                remoteFile(42L, "spoken.OPUS", null),
            ),
        )
        val rotatedUrls = listOf(
            firstUrl,
            pCloudUrl("https://c1.pcloud.com/first?signature=first"),
        )
        val linkResponses = ArrayDeque(
            listOf(
                fileLink(firstUrl, 1_800_000_000_001L, rotatedUrls),
                fileLink(secondUrl, 1_800_000_000_002L),
            ),
        )
        val requestedIds = mutableListOf<Long>()
        val createdLinks = mutableListOf<RemoteFile>()
        var lastLoaded: RemoteFile? = null

        val client = java.lang.reflect.Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(ApiClient::class.java),
        ) { _, method, args ->
            when (method.name) {
                "loadFile" -> {
                    val fileId = args!![0] as Long
                    requestedIds += fileId
                    val remoteFile = remoteFiles.removeFirst()
                    lastLoaded = remoteFile
                    completedCall(remoteFile)
                }
                "createFileLink" -> {
                    val remoteFile = args!![0] as RemoteFile
                    assertTrue(remoteFile === lastLoaded)
                    createdLinks += remoteFile
                    completedCall(linkResponses.removeFirst())
                }
                else -> error("unexpected SDK method: " + method.name)
            }
        } as ApiClient

        // Default transport is the real SDK adapter; only the SDK boundary is faked.
        val source = PCloudAudioSource(client, unusedMetadataTransport())
        val firstHandle = source.resolveStream(NodeId("pcloud:file:42"))
        val secondHandle = source.resolveStream(NodeId("pcloud:file:42"))

        assertEquals(listOf(42L, 42L), requestedIds)
        assertEquals(2, createdLinks.size)
        assertEquals(firstUrl.toExternalForm(), firstHandle.url)
        assertEquals(
            rotatedUrls[1].toExternalForm(),
            validatePCloudStreamUrl(rotatedUrls[1], rotatedUrls),
        )
        assertEquals(1_800_000_000_001L, firstHandle.expiresAtEpochMillis)
        assertEquals("audio/webm", firstHandle.contentType)
        assertEquals(secondUrl.toExternalForm(), secondHandle.url)
        assertEquals(1_800_000_000_002L, secondHandle.expiresAtEpochMillis)
        assertEquals("audio/opus", secondHandle.contentType)
    }

    @Test
    fun rejectsDowngradedCapabilityWithoutEchoingItsSignedUrl() {
        val signedDowngrade = "http://c63.pcloud.com/file?signature=must-not-leak"
        val source = sourceReturning(
            PCloudStreamCapability(
                fileName = "track.mp3",
                contentType = "audio/mpeg",
                url = pCloudUrl(signedDowngrade),
                candidateUrls = listOf(pCloudUrl(signedDowngrade)),
                expiresAtEpochMillis = 123,
            ),
        )

        val failure = assertThrows(StreamResolutionException::class.java) {
            runTest { source.resolveStream(NodeId("pcloud:file:7")) }
        }

        assertEquals(StreamResolutionFailureKind.TRANSIENT, failure.kind)
        assertFalse(failure.message.orEmpty().contains("must-not-leak"))
        assertFalse(failure.toString().contains("must-not-leak"))
    }

    @Test
    fun rejectsCredentialBearingOrFragmentCapabilitiesButAllowsProviderContentHosts() {
        assertEquals(
            "https://edge-91.pcloud.com/audio?signature=capability",
            validatePCloudStreamUrl(
                pCloudUrl("https://edge-91.pcloud.com/audio?signature=capability"),
                listOf(pCloudUrl("https://edge-91.pcloud.com/audio?signature=capability")),
            ),
        )

        listOf(
            pCloudUrl("https://account-token@c63.pcloud.com/audio"),
            pCloudUrl("https://c63.pcloud.com/audio#account-token"),
        ).forEach { unsafe ->
            val failure = assertThrows(StreamResolutionException::class.java) {
                validatePCloudStreamUrl(unsafe, listOf(unsafe))
            }
            assertEquals(StreamResolutionFailureKind.TRANSIENT, failure.kind)
            assertFalse(failure.message.orEmpty().contains("account-token"))
            assertFalse(failure.toString().contains("account-token"))
        }
    }

    @Test
    fun preservesSignedQueryOctetsExactlyWhileValidatingProviderHost() {
        val signed = "https://c63.pcloud.com/hash/file?auth=abc%2Bdef%3D&download=0&token=x%2Fy%26z"
        val url = pCloudUrl(signed)

        assertEquals(signed, validatePCloudStreamUrl(url, listOf(url)))
    }

    @Test
    fun rejectsMalformedUriAndHttpRedirectDestinationWithoutLeakingQueryValues() {
        val malformed = URL("https://c63.pcloud.com/%")
        val malformedFailure = assertThrows(StreamResolutionException::class.java) {
            validatePCloudStreamUrl(malformed, listOf(malformed))
        }
        assertEquals(StreamResolutionFailureKind.TRANSIENT, malformedFailure.kind)

        // Redirect destinations are not part of the signed HTTPS capability's trust
        // domain. The playback client's redirect policy is a separate enforcement boundary.
        val downgradedRedirect = pCloudUrl("http://c1.pcloud.com/redirected?token=redirect-secret")
        val redirectFailure = assertThrows(StreamResolutionException::class.java) {
            validatePCloudStreamUrl(downgradedRedirect, listOf(downgradedRedirect))
        }
        assertFalse(redirectFailure.message.orEmpty().contains("redirect-secret"))
        assertFalse(redirectFailure.toString().contains("redirect-secret"))
    }

    @Test
    fun rejectsHostsNotAdvertisedByPCloudAndLocalOrAddressHostsEvenWhenAdvertised() {
        val advertised = pCloudUrl("https://c63.pcloud.com/hash/file.mp3")
        val attacker = pCloudUrl("https://c63.pcloud.com.evil.test/hash/file.mp3")
        assertThrows(StreamResolutionException::class.java) {
            validatePCloudStreamUrl(attacker, listOf(advertised))
        }

        listOf(
            pCloudUrl("https://localhost/file"),
            pCloudUrl("https://127.0.0.1/file"),
            pCloudUrl("https://10.0.0.7/file"),
            pCloudUrl("https://169.254.1.2/file"),
            pCloudUrl("https://[::1]/file"),
            pCloudUrl("https://c63.pcloud.com.evil.test/file"),
            pCloudUrl("https://pcloud.com.attacker.test/file"),
            pCloudUrl("https://cdn.attacker.test/file"),
            pCloudUrl("https://c63.pcloud.com:8443/file"),
        ).forEach { local ->
            assertThrows(StreamResolutionException::class.java) {
                validatePCloudStreamUrl(local, listOf(local))
            }
        }
    }

    @Test
    fun malformedStableIdentityDoesNotCallTheProviderTransport() {
        val transport = RecordingStreamTransport(emptyList())
        val source = PCloudAudioSource(
            client = unsupportedClient(),
            metadataTransport = unusedMetadataTransport(),
            streamTransport = transport,
        )

        val failure = assertThrows(StreamResolutionException::class.java) {
            runTest { source.resolveStream(NodeId("pcloud:file:0;unexpected")) }
        }

        assertEquals(StreamResolutionFailureKind.ITEM_UNAVAILABLE, failure.kind)
        assertTrue(transport.requestedFileIds.isEmpty())
    }

    private fun sourceReturning(capability: PCloudStreamCapability) = PCloudAudioSource(
        client = unsupportedClient(),
        metadataTransport = unusedMetadataTransport(),
        streamTransport = RecordingStreamTransport(listOf(capability)),
    )

    private class RecordingStreamTransport(
        capabilities: List<PCloudStreamCapability>,
    ) : PCloudStreamTransport {
        private val remaining = ArrayDeque(capabilities)
        val requestedFileIds = mutableListOf<Long>()

        override fun resolve(fileId: Long): PCloudStreamCapability {
            requestedFileIds += fileId
            return remaining.removeFirst()
        }
    }

    private fun unusedMetadataTransport() = object : PCloudMetadataTransport {
        override fun snapshot(fileId: Long): PCloudMetadataSnapshot =
            error("unexpected metadata snapshot")

        override fun download(fileId: Long, destinationFile: File) =
            error("unexpected metadata download")
    }

    private fun unsupportedClient(): ApiClient = java.lang.reflect.Proxy.newProxyInstance(
        javaClass.classLoader,
        arrayOf(ApiClient::class.java),
    ) { _, method, _ -> error("unexpected SDK call: \${method.name}") } as ApiClient
}

private fun remoteFile(fileId: Long, name: String, contentType: String?): RemoteFile =
    java.lang.reflect.Proxy.newProxyInstance(
        RemoteFile::class.java.classLoader,
        arrayOf(RemoteFile::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "fileId" -> fileId
            "name" -> name
            "contentType" -> contentType
            else -> error("unexpected remote-file method: " + method.name)
        }
    } as RemoteFile

@Suppress("UNCHECKED_CAST")
private fun <T> completedCall(value: T): Call<T> =
    java.lang.reflect.Proxy.newProxyInstance(
        Call::class.java.classLoader,
        arrayOf(Call::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "execute" -> value
            "isExecuted" -> true
            "isCanceled" -> false
            "cancel" -> null
            "clone" -> error("unexpected Call.clone")
            else -> error("unexpected call method: " + method.name)
        }
    } as Call<T>

private fun fileLink(url: URL, expiresAt: Long, urls: List<URL> = listOf(url)): FileLink =
    java.lang.reflect.Proxy.newProxyInstance(
        FileLink::class.java.classLoader,
        arrayOf(FileLink::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "bestUrl" -> url
            "urls" -> urls
            "expirationDate" -> Date(expiresAt)
            "hash" -> "test-hash"
            else -> error("unexpected file-link method: " + method.name)
        }
    } as FileLink

private fun pCloudUrl(value: String) = URI(value).toURL()
