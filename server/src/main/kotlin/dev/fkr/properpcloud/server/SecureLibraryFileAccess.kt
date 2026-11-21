package dev.fkr.properpcloud.server

import java.io.IOException
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributeView

/** Descriptor-relative file opening that never follows symlinks in root or catalog path. */
internal object SecureLibraryFileAccess {
    fun openRead(root: Path, relativePath: String): SeekableByteChannel {
        require(relativePath.isNotBlank()) { "catalog file path is empty" }
        val absoluteRoot = root.toAbsolutePath().normalize()
        val relative = Path.of(relativePath)
        require(!relative.isAbsolute && relative.normalize() == relative) {
            "catalog path must be normalized and relative"
        }
        val relativeParts = (0 until relative.nameCount).map(relative::getName)
        require(relativeParts.isNotEmpty() && relativeParts.none { it.toString() in setOf("", ".", "..") }) {
            "catalog path contains an invalid component"
        }

        val rootStream = Files.newDirectoryStream(Path.of("/"))
        var current = rootStream as? SecureDirectoryStream<Path>
            ?: run {
                rootStream.close()
                throw SecureFileAccessUnavailableException()
            }
        var currentIsRoot = true
        try {
            // Walk the mount root from / using descriptor-relative NOFOLLOW lookups.
            val rootParts = (0 until absoluteRoot.nameCount).map(absoluteRoot::getName)
            for (component in rootParts) {
                val child = current.newDirectoryStream(component, LinkOption.NOFOLLOW_LINKS)
                if (currentIsRoot) rootStream.close() else current.close()
                current = child
                currentIsRoot = false
            }
            // Walk each catalog parent relative to an already-open directory descriptor.
            for (component in relativeParts.dropLast(1)) {
                val child = current.newDirectoryStream(component, LinkOption.NOFOLLOW_LINKS)
                current.close()
                current = child
            }

            val filename = relativeParts.last()
            val attributes = current
                .getFileAttributeView(filename, BasicFileAttributeView::class.java, LinkOption.NOFOLLOW_LINKS)
                ?.readAttributes()
                ?: throw NoSuchFileException(relativePath)
            if (!attributes.isRegularFile || attributes.isSymbolicLink) throw NoSuchFileException(relativePath)

            // The final open is anchored to its parent descriptor and rejects symlinks too.
            return current.newByteChannel(filename, setOf(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS))
        } finally {
            runCatching { if (currentIsRoot) rootStream.close() else current.close() }
        }
    }
}

internal class SecureFileAccessUnavailableException :
    IOException("filesystem provider does not support secure directory-relative access")
