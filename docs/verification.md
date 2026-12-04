# Verification evidence

The published version line is **0.3.2** (`v0.3.2`), dated 2026-11-21. Candidate metadata is recorded in [docs/releases/0.3.2.yml](releases/0.3.2.yml).

The annotated tag `v0.3.2` exists on `origin` and points to `51ec258b1d966dd7bb6cc562098fce218708b2dc`. It is unsigned; [the published GitHub Release](https://github.com/fkr-0/properpcloud/releases/tag/v0.3.2) was created on 2026-11-21 at 21:41 UTC. The later local commits recorded below are post-tag follow-up fixes and have not been pushed. The tag itself has not been moved or rewritten.

## Local 0.3.5 candidate after upstream integration

The untagged local 0.3.5 candidate includes all nine upstream commits through `deaf1ab` and the local playback/server fixes. See [the candidate manifest](releases/0.3.5.yml) for the merged-tree host evidence. The merged wrapper is Gradle 9.9.1, with AGP 9.5.2, Compose Multiplatform 1.12.2 and Robolectric 4.18.1. The post-merge bug sweep passed 155 host checks, 215 focused JVM tests, all 111 Android unit/Robolectric tests, and the 59-page documentation build using actual published stable GitHub release tags. Complete portable-module coverage, lint, packaged release and live provider/device qualification remain outstanding.

## Historical post-tag verification

Verified historical commit: `5f6fd4631659a95c4f37263c1d9f8d98bf4ff2d6` (`fix: close playback review findings`). The following gates were rerun against this tree:

| Gate | Result | Scope |
|---|---|---|
| `make release-check` | PASS | 14 YAML specs, 21 requirements, 22 use cases, 140 host tests, version metadata `0.3.2` |
| `make ci` | PASS | 98 Gradle actions, Android/JVM/Robolectric tests, lint, debug APK assembly, desktop distribution, docs build (59 pages) |
| `make linux-ci` | PASS | Desktop tests, Flatpak host wrapper tests, mpv/WebM smoke, crash/local-tag recovery, MPRIS, keyring, accessibility |
| `:server:test` | PASS | 20 server tests, 0 failures/errors/skips, including secure path traversal, offline mount, and single-flight health probe |
| `PlaybackConnectionTest` + `PlayerRegistryTest` | PASS | 24 + 6 Robolectric tests, 0 failures/errors/skips |
| `tests/test_flatpak_mpv_host.py` | PASS | 5 tests, including the required `--vid=no` bridge contract |
| `git diff --check` | PASS | No whitespace errors in the post-tag commits |

At that historical commit, the CI Gradle configuration required the optional `ANDROID_KEYSTORE_FILE` path to exist even for debug-only verification. Local gates used an empty, disposable placeholder file inside ignored `.cache`; it was removed after each run. No signing credentials were supplied or used.

## Post-tag security follow-ups now closed

Commit `f97437d` hardens all three server findings recorded in the original candidate manifest:

- **Intermediate symlink TOCTOU:** stream files are opened relative to held `SecureDirectoryStream` descriptors with `NOFOLLOW_LINKS` for root components, intermediate directories and the final file. Providers without this capability fail closed.
- **Offline mount:** stream tickets are rejected while the configured mount is offline, with a second mount-state check after secure file acquisition and before the response body is sent.
- **Health probe amplification:** `/health` returns cached state immediately and schedules at most one background pCloud probe per 30-second TTL.

These fixes are included in the local 0.3.3 and subsequent candidates; they are not part of the already-existing `v0.3.2` tag.

## Historical toolchain used for the post-tag verification above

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

## Capability limits and remaining external qualification

- **Android WebM:** extension/MIME recognition and Media3 container admission are covered by tests. Actual decoder availability remains device- and codec-specific; no physical Android device matrix was run.
- **Android video:** not supported or claimed. The app has no video-rendering surface.
- **Linux WebM/Matroska:** the smoke qualifies host mpv 0.41.0 with generated Opus audio in WebM, MKA and MKV, including an audio/video MKV with video suppressed. It does not establish support for every codec or every Flatpak/AppImage runtime.
- **Live pCloud:** protected US/EU account flows, live signed-link expiry and provider-side range behavior were not tested in this run.
- **Release signing:** no stable Android release signing authority was available or used. The verified APK assembly is debug-only; no publishable release artifact was generated.

Release promotion still requires maintainer signing and publication authority, plus any desired physical-device and live-provider qualification.
