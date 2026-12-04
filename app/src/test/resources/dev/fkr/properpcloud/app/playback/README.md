# Media3 Matroska/WebM extractor fixtures

These tiny synthetic fixtures are generated entirely locally with FFmpeg's lavfi
sources. No third-party or downloaded media, personal information, or signed
URLs are used. Each clip is 0.25–0.5 seconds, at most 32×32 pixels.
The tests exercise Media3's pinned extractor only; neither Android decoder
availability nor hardware decode is implied.

Regenerate in this directory with an FFmpeg build including libopus,
libvorbis, libvpx, libaom-av1 and the Matroska/WebM muxers (FFmpeg 7+).
Run each line from this directory. Determinism is bounded to a fixed
FFmpeg build; compare parser output rather than binary hashes across builds.

    ffmpeg -hide_banner -loglevel error -y -f lavfi -i sine=frequency=440:duration=0.25 -c:a libopus -b:a 24k -map_metadata -1 -fflags +bitexact -f webm opus.webm
    ffmpeg -hide_banner -loglevel error -y -f lavfi -i sine=frequency=550:duration=0.25 -c:a libvorbis -q:a 0 -map_metadata -1 -fflags +bitexact -f webm vorbis.webm
    ffmpeg -hide_banner -loglevel error -y -f lavfi -i color=c=black:s=32x32:r=4:d=0.5 -c:v libvpx -b:v 32k -an -map_metadata -1 -fflags +bitexact -f webm vp8.webm
    ffmpeg -hide_banner -loglevel error -y -f lavfi -i color=c=black:s=32x32:r=4:d=0.5 -c:v libvpx-vp9 -b:v 32k -an -map_metadata -1 -fflags +bitexact -f webm vp9.webm
    ffmpeg -hide_banner -loglevel error -y -f lavfi -i color=c=black:s=32x32:r=4:d=0.5 -c:v libaom-av1 -cpu-used 8 -b:v 32k -an -map_metadata -1 -fflags +bitexact -f webm av1.webm
    ffmpeg -hide_banner -loglevel error -y -f lavfi -i sine=frequency=440:duration=0.25 -f lavfi -i sine=frequency=660:duration=0.25 -map 0:a -map 1:a -c:a libopus -b:a 24k -metadata:s:a:0 language=eng -metadata:s:a:0 title=Narration -metadata:s:a:1 language=deu -metadata:s:a:1 title=Kommentar -map_metadata -1 -fflags +bitexact -f webm two-opus.webm
    ffmpeg -hide_banner -loglevel error -y -f lavfi -i color=c=black:s=32x32:r=4:d=0.5 -i subtitles.srt -map 0:v -map 1:s -c:v libvpx -b:v 32k -c:s srt -map_metadata -1 -fflags +bitexact -f matroska vp8-subrip.mkv
    ffmpeg -hide_banner -loglevel error -y -f lavfi -i color=c=black:s=32x32:r=4:d=0.5 -i subtitles.srt -map 0:v -map 1:s -c:v libvpx -b:v 32k -c:s webvtt -map_metadata -1 -fflags +bitexact -f webm vp8-webvtt.webm

The test passes deliberately false MIME and opaque URL strings to
DefaultExtractorsFactory, then sniffs the real bytes and reads the selected
MatroskaExtractor to end of input with a 4096-read ceiling. Do not use a
filename suffix or a MIME guess as proof of supported tracks.

The pinned Media3 1.10.1 extractor does not expose the WebVTT subtitle track
in `vp8-webvtt.webm`, although ffprobe confirms the fixture contains VP8 and
WebVTT streams. The regression test records this observed limitation rather
than assuming that all container tracks are available to the player.
