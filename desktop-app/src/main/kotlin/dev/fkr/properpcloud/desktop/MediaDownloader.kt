package dev.fkr.properpcloud.desktop

import dev.fkr.properpcloud.core.model.AudioFolder
import dev.fkr.properpcloud.core.model.AudioSource
import dev.fkr.properpcloud.core.model.MediaNode
import dev.fkr.properpcloud.core.model.NodeId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.URI
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

internal data class DownloadResult(
    val saved: Int,
    val existing: Int,
    val failed: Int,
    val truncated: Boolean,
) {
    fun summary(name: String): String = buildString {
        append("Downloaded ").append(name).append(": ").append(saved).append(" saved")
        if (existing > 0) append(", ").append(existing).append(" already there")
        if (failed > 0) append(", ").append(failed).append(" failed")
        if (truncated) append("; stopped at the folder or depth limit")
        append('.')
    }
}

/**
 * Copies a file, or a folder with its subfolders, into a local directory. Existing files are never
 * overwritten, a partial transfer never carries the final name, and the walk is bounded.
 */
internal class MediaDownloader(
    private val source: AudioSource,
    private val maxFolders: Int = 10_000,
    private val maxDepth: Int = 32,
    private val open: (String) -> InputStream = ::openDownload,
) {
    private var saved = 0
    private var existing = 0
    private var failed = 0
    private var truncated = false

    suspend fun download(node: MediaNode, directory: Path, onSaved: (Int) -> Unit = {}): DownloadResult =
        withContext(Dispatchers.IO) {
            val pending = ArrayDeque<Triple<MediaNode, Path, Int>>()
            pending.add(Triple(node, directory, 0))
            val visited = mutableSetOf<NodeId>()
            while (pending.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val (current, parent, depth) = pending.removeFirst()
                val target = parent.resolve(safeName(current.name))
                if (current !is AudioFolder) {
                    save(current, target)
                    onSaved(saved)
                } else if (current.id in visited) {
                    continue
                } else if (depth >= maxDepth || visited.size >= maxFolders) {
                    truncated = true
                } else {
                    visited += current.id
                    try {
                        // An existing link here must not redirect the download elsewhere.
                        if (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(target)
                        source.list(current.id).forEach { pending.add(Triple(it, target, depth + 1)) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed++
                    }
                }
            }
            DownloadResult(saved, existing, failed, truncated)
        }

    private suspend fun save(node: MediaNode, target: Path) {
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            existing++
            return
        }
        var partial: Path? = null
        try {
            val url = source.resolveStream(node.id).url
            partial = Files.createTempFile(target.parent, ".properpcloud-", ".part")
            open(url).use { input ->
                Files.newOutputStream(partial).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                }
            }
            // A plain move refuses to replace a file that appeared in the meantime.
            Files.move(partial, target)
            saved++
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: FileAlreadyExistsException) {
            existing++
        } catch (_: Exception) {
            failed++
        } finally {
            partial?.let { Files.deleteIfExists(it) }
        }
    }

    private fun safeName(name: String): String =
        name.replace('/', '_').replace('\u0000', '_').takeUnless { it.isBlank() || it == "." || it == ".." } ?: "_"
}

/** Stream URLs are short-lived capabilities: they are opened here and never logged or stored. */
private fun openDownload(url: String): InputStream {
    val uri = URI(url)
    require(uri.scheme == "https" || uri.scheme == "file") { "unsupported download address" }
    val connection = uri.toURL().openConnection()
    connection.connectTimeout = 30_000
    connection.readTimeout = 60_000
    return connection.getInputStream()
}
