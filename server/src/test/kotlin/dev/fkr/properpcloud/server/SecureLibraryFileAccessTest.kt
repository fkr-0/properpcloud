package dev.fkr.properpcloud.server

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeNoException
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path

class SecureLibraryFileAccessTest {
    @Test
    fun opensRegularFileRelativeToConfiguredRoot() {
        val scratch = testDirectory()
        try {
            val root = Files.createDirectories(scratch.resolve("mount"))
            val file = root.resolve("Artist/Album/track.mp3")
            Files.createDirectories(file.parent)
            val bytes = byteArrayOf(1, 2, 3, 4)
            Files.write(file, bytes)
            try {
                SecureLibraryFileAccess.openRead(root, "Artist/Album/track.mp3").use { channel ->
                    val actual = ByteBuffer.allocate(bytes.size)
                    while (actual.hasRemaining()) channel.read(actual)
                    assertArrayEquals(bytes, actual.array())
                }
            } catch (error: SecureFileAccessUnavailableException) {
                assumeNoException(error)
            }
        } finally {
            scratch.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsIntermediateSymlinkEscape() {
        val scratch = testDirectory()
        try {
            val root = Files.createDirectories(scratch.resolve("mount"))
            val outside = Files.createDirectories(scratch.resolve("outside"))
            Files.writeString(outside.resolve("secret.mp3"), "secret")
            try {
                Files.createSymbolicLink(root.resolve("Artist"), outside)
            } catch (error: UnsupportedOperationException) {
                assumeNoException(error)
            } catch (error: IOException) {
                assumeNoException(error)
            }
            assertThrows(IOException::class.java) { SecureLibraryFileAccess.openRead(root, "Artist/secret.mp3") }
        } finally {
            scratch.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsFinalSymlinkAndDotDotPaths() {
        val scratch = testDirectory()
        try {
            val root = Files.createDirectories(scratch.resolve("mount"))
            val outside = scratch.resolve("secret.mp3")
            Files.writeString(outside, "secret")
            try {
                Files.createSymbolicLink(root.resolve("secret.mp3"), outside)
            } catch (error: UnsupportedOperationException) {
                assumeNoException(error)
            } catch (error: IOException) {
                assumeNoException(error)
            }
            assertThrows(IOException::class.java) { SecureLibraryFileAccess.openRead(root, "secret.mp3") }
            assertThrows(IllegalArgumentException::class.java) { SecureLibraryFileAccess.openRead(root, "../secret.mp3") }
        } finally {
            scratch.toFile().deleteRecursively()
        }
    }

    private fun testDirectory(): Path {
        val parent = Path.of("build", "test-tmp")
        Files.createDirectories(parent)
        return Files.createTempDirectory(parent, "secure-stream-")
    }
}
