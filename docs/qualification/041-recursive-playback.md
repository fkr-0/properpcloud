# 0.4.1 native recursive playback qualification

Date: 2026-12-05. Baseline: d062ca9be1da19d21e782c27ce24f02f1b7de11d, plus the test and launcher committed with this receipt.

Run from repository root with the pinned Docker build image, cached dependencies, host mpv, dbus-run-session and JDK 21 (DESKTOP_JAVA_HOME overrides the default):

    bash scripts/desktop-recursive-playback-smoke.sh

The launcher builds test classes and the actual desktop distribution through Docker, then invokes JUnit against the distribution JARs on the host. A fresh D-Bus session, temporary XDG directories, generated WAV fixtures and mpv --ao=null avoid user media, credentials, persistent configuration and audible output. The native test is opt-in in the ordinary Gradle suite; no fake mpv peer is substituted.

## Receipt

- Session 8450: exit 0.
- Gradle BUILD SUCCESSFUL in 21s; 25 tasks, 2 executed, 23 up-to-date.
- Host mpv v0.41.0-dirty; JDK 21.0.3; JUnit 4.13.2.
- JUnit OK (1 test), 2.112s.
- Audiobooks parent has no audio children directly; exactly three expected nested tracks.
- Direct-only append is a no-op, recursive append preserves the selected seed and its queue index, and observed real playback continues to advance.
- Recursive replacement resolves the identical ordered track identities, selects index zero, and actual mpv reports the expected first track's approximately eight-second duration and advancing playback.
- This test does not measure gapless audio continuity, hardware audio output, live pCloud, Android media decoding or final integrated host interaction. G2 host/navigation wiring remains a separate active gate.
- No release tag or remote publication.
