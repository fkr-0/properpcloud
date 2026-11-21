# Verification evidence

Current patch-release candidate: **0.3.2** (`v0.3.2`), dated 2026-11-21.
Candidate metadata is recorded in [docs/releases/0.3.2.yml](releases/0.3.2.yml).
The annotated tag `v0.3.2` already exists on `origin` and points to commit
`51ec258b1d966dd7bb6cc562098fce218708b2dc`. The tag is unsigned. No GitHub
Release page exists for it at the time of this verification. This session did
not create, move, or push the tag. The verification-documentation update is a
local commit after the tag and has not been pushed.

## Verified candidate gates

The following commands were rerun against commit `51ec258b1d966dd7bb6cc562098fce218708b2dc`
on `main`:

| Gate | Result | Scope |
|---|---|---|
| `make release-check` | PASS | 14 YAML specs, 21 requirements, 22 use cases, 139 host tests, version metadata `0.3.2` |
| `make ci` | PASS | Documentation build (59 pages), JVM/Robolectric tests, Android lint, debug APK assembly, desktop distribution |
| `make linux-ci` | PASS | Desktop tests, mpv/WebM smoke, crash recovery, local-tag recovery, MPRIS, locked-keyring, accessibility |
| `git diff --check` | PASS | No whitespace errors in the release commit |

The CI Gradle configuration requires the optional `ANDROID_KEYSTORE_FILE` path
to exist even for debug-only verification. The local gates therefore used an
empty, disposable placeholder file inside the ignored workspace cache. It was
removed after each run. No signing credentials were supplied or used.

## Toolchain

```yaml
java: Eclipse Temurin 21
gradle_wrapper: 9.8.0
android_gradle_plugin: 9.5.1
compile_sdk: 37
target_sdk: 36
build_tools: 37.0.0
toolchain_image: properpcloud/android-build:2026.08
toolchain_image_id: sha256:0a81fd689f3ef449c549f6dbc9e9727dd5f818b2859fb38a4ed6432d332b5b72
media3: 1.10.1
```

## Capability limits and outstanding qualification

- **Android WebM:** extension/MIME recognition and Media3 container admission are covered by tests. Actual decoder availability remains device- and codec-specific; no physical Android device matrix was run.
- **Android video:** not supported or claimed. The app has no video-rendering surface.
- **Linux WebM/Matroska:** the smoke qualifies host mpv 0.41.0 with generated Opus audio in WebM, MKA, and MKV, including an audio/video MKV with video suppressed. It does not establish support for every codec or every Flatpak/AppImage runtime.
- **Live pCloud:** protected US/EU account flows, live signed-link expiry, and provider-side range behavior were not tested in this run.
- **Server security follow-ups:** the separate review findings for intermediate-symlink TOCTOU, offline-mount stream access, and unauthenticated health-probe amplification remain open; they are recorded as follow-up risks in the release manifest.
- **Release signing:** no stable Android release signing authority was available or used. The verified APK assembly is debug-only; no publishable release artifact was generated.

Release promotion still requires the maintainer's normal signing and publication authority,
plus any desired physical-device and live-provider qualification.
