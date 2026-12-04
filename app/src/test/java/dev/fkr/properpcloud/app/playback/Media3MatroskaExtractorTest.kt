package dev.fkr.properpcloud.app.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.common.DataReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Real Media3 1.10.1 EBML parsing, not filename/MIME classification or hardware decoding.
 * Every fixture is tiny, locally generated and bounded to 4096 extractor read calls.
 */
@UnstableApi
@RunWith(RobolectricTestRunner::class)
class Media3MatroskaExtractorTest {
    @Test fun opusAudioOnly() {
        assertTracks("opus.webm", listOf(C.TRACK_TYPE_AUDIO to MimeTypes.AUDIO_OPUS))
    }

    @Test fun vorbisAudioOnly() {
        assertTracks("vorbis.webm", listOf(C.TRACK_TYPE_AUDIO to MimeTypes.AUDIO_VORBIS))
    }

    @Test fun vp8VideoOnly() {
        assertTracks("vp8.webm", listOf(C.TRACK_TYPE_VIDEO to MimeTypes.VIDEO_VP8))
    }

    @Test fun vp9VideoOnly() {
        assertTracks("vp9.webm", listOf(C.TRACK_TYPE_VIDEO to MimeTypes.VIDEO_VP9))
    }

    @Test fun av1VideoOnlyWhenRecognizedByExtractor() {
        assertTracks("av1.webm", listOf(C.TRACK_TYPE_VIDEO to MimeTypes.VIDEO_AV1))
    }

    @Test fun twoAudioTracksPreserveLanguageAndLabels() {
        val tracks = parse("two-opus.webm")
        assertEquals(2, tracks.size)
        assertTrue(tracks.all { it.first == C.TRACK_TYPE_AUDIO && it.second.sampleMimeType == MimeTypes.AUDIO_OPUS })
        assertEquals(setOf("en", "de"), tracks.map { it.second.language }.toSet())
        assertEquals(setOf("Narration", "Kommentar"), tracks.map { it.second.label }.toSet())
    }

    @Test fun webmWebvttFixtureDoesNotExposeSubtitleTrackInPinnedExtractor() {
        // ffprobe confirms the WebVTT track is present; Media3 1.10.1 does not expose it.
        assertTracks("vp8-webvtt.webm", listOf(C.TRACK_TYPE_VIDEO to MimeTypes.VIDEO_VP8))
    }

    @Test fun subripSubtitleTrackIsParsed() {
        assertTracks(
            "vp8-subrip.mkv",
            listOf(C.TRACK_TYPE_VIDEO to MimeTypes.VIDEO_VP8, C.TRACK_TYPE_TEXT to MimeTypes.APPLICATION_SUBRIP),
        )
    }

    @Test fun opaqueSignedAndExtensionlessUrisDoNotDecideParserCapability() {
        val content = bytes("opus.webm")
        val opaqueUris = listOf(
            "https://example.invalid/download?signature=not-a-real-token",
            "https://example.invalid/opaque/object.bin?expires=123",
            "https://example.invalid/no-extension",
        )
        for (uri in opaqueUris) {
            val tracks = parseBytes(content, uri, "application/octet-stream")
            assertEquals("URI $uri", MimeTypes.AUDIO_OPUS, tracks.single().second.sampleMimeType)
        }
    }

    @Test fun explicitAndMisleadingMimeHeadersDoNotOverrideEbmlSniff() {
        val content = bytes("vp9.webm")
        for (mime in listOf("video/webm", "video/x-matroska", "application/octet-stream", "audio/mpeg")) {
            val tracks = parseBytes(content, "https://example.invalid/signed?id=1", mime)
            assertEquals("MIME $mime", MimeTypes.VIDEO_VP9, tracks.single().second.sampleMimeType)
        }
        assertFalse(sniffsMatroska(byteArrayOf(1, 2, 3, 4, 5)))
    }

    private fun assertTracks(name: String, expected: List<Pair<Int, String>>) {
        assertEquals(name, expected.toSet(), parse(name).map { it.first to it.second.sampleMimeType }.toSet())
    }

    private fun parse(name: String): List<Pair<Int, Format>> =
        parseBytes(bytes(name), "https://example.invalid/$name", "application/octet-stream")

    private fun bytes(name: String): ByteArray =
        requireNotNull(javaClass.getResourceAsStream("/dev/fkr/properpcloud/app/playback/$name")) {
            "Missing checked-in fixture $name"
        }.use { it.readBytes() }.also { require(it.size in 1..65536) }

    private fun sniffsMatroska(bytes: ByteArray): Boolean {
        val source = ByteArrayDataSource(bytes)
        val length = source.open(DataSpec(Uri.parse("https://example.invalid/opaque")))
        return try {
            MatroskaExtractor().sniff(DefaultExtractorInput(source, 0, length))
        } finally {
            source.close()
        }
    }

    private fun parseBytes(bytes: ByteArray, uri: String, declaredMime: String): List<Pair<Int, Format>> {
        val parsedUri = Uri.parse(uri)
        val factory = DefaultExtractorsFactory()
            .setMatroskaExtractorFlags(MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES)
            .setTextTrackTranscodingEnabled(false)
        val headers = mapOf("Content-Type" to listOf(declaredMime))
        val candidates = factory.createExtractors(parsedUri, headers)
        val selected = candidates.firstOrNull { extractor ->
            val source = ByteArrayDataSource(bytes)
            val length = source.open(DataSpec(parsedUri))
            try {
                extractor.sniff(DefaultExtractorInput(source, 0, length))
            } catch (_: java.io.IOException) {
                false
            } finally {
                source.close()
            }
        }
        assertTrue("No extractor sniffed EBML at $uri ($declaredMime)", selected is MatroskaExtractor)
        val extractor = requireNotNull(selected)
        val formats = linkedMapOf<Int, Pair<Int, Format>>()
        extractor.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = RecordingTrackOutput { format ->
                formats[id] = type to format
            }
            override fun endTracks() = Unit
            override fun seekMap(seekMap: SeekMap) = Unit
        })
        val source = ByteArrayDataSource(bytes)
        val length = source.open(DataSpec(parsedUri))
        try {
            val input = DefaultExtractorInput(source, 0, length)
            val seekPosition = PositionHolder()
            var finished = false
            for (iteration in 0 until 4096) {
                when (extractor.read(input, seekPosition)) {
                    Extractor.RESULT_END_OF_INPUT -> {
                        finished = true
                        break
                    }
                    Extractor.RESULT_SEEK -> error("Unexpected seek to ${seekPosition.position}")
                }
            }
            assertTrue("Extractor did not terminate within 4096 reads", finished)
        } finally {
            extractor.release()
            source.close()
        }
        assertTrue("No formats emitted for $uri", formats.isNotEmpty())
        return formats.values.toList()
    }

    private class RecordingTrackOutput(private val onFormat: (Format) -> Unit) : TrackOutput {
        override fun format(format: Format) = onFormat(format)
        override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
            val buffer = ByteArray(minOf(length, 4096))
            val count = input.read(buffer, 0, buffer.size)
            if (count == C.RESULT_END_OF_INPUT && !allowEndOfInput) {
                throw java.io.EOFException()
            }
            return count
        }
        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
            data.skipBytes(length)
        }
        override fun sampleMetadata(
            timeUs: Long,
            flags: Int,
            size: Int,
            offset: Int,
            cryptoData: TrackOutput.CryptoData?,
        ) = Unit
    }
}
