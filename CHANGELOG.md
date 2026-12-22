# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.6.0] - 2026-12-22

### Added

- Desktop library rows have play, add-to-queue and menu buttons; right-click opens the same menu, including "Play after current".
- Desktop download of a file or folder into a chosen directory, through the file chooser portal in Flatpak.

### Changed

- Playing or queueing a folder on the desktop lists one level. Subfolders are queued as folder items and opened when playback reaches them.

### Fixed

- Desktop local-folder playback: tracks are passed to mpv as `file:///` URLs, which it can open.

## [0.5.5] - 2026-12-22

### Added

- Desktop list keys: Page Up/Down and Home/End move the selection, the lists follow it, and library and queue show a scrollbar.
- Desktop keybindings are configurable through `keybindings.json`, with `default` and `vim` presets selectable in the F1 dialog.

### Fixed

- The desktop queue advances again after a track ends. mpv reports neither `eof-reached` nor a position once idle, so completion is now taken from its `end-file` event.
- Play restarts the current track when nothing is loaded.
- The skip and seek controls no longer raise an mpv error on a finished or stopped track; rewinding reloads it paused.
- Typing in the desktop search field no longer triggers playback shortcuts.

## [0.5.4] - 2026-12-22

### Fixed

- The Flatpak can store and restore the pCloud session again: the runtime ships no `secret-tool`, so it is now reached on the host through an argument-restricted bridge.
- A saved session is no longer reported as unavailable at startup because `secret-tool --help` exits with status 2.

## [0.5.3] - 2026-12-22

### Fixed

- Desktop pCloud sign-in no longer rejects a callback that carries no `uid`: the user id is informational, so `userid` is accepted as an alias and absence falls back to 0. State, token and pCloud-host checks are unchanged.

## [0.5.2] - 2026-12-22

### Fixed

- Desktop pCloud sign-in now tolerates harmless callback variations (stray separators, missing `locationid` or `hostname`) while keeping exact `state` and pCloud-host checks.
- A rejected callback now names the failed check on the loopback page (fixed codes only, never token or other values) so sign-in failures are diagnosable.

## [0.5.1] - 2026-12-22

### Fixed

- Declare `title` on the Android `ShareRequest` interface; v0.5.0 failed to compile and was never published. All 0.5.0 features ship in this release.

## [0.5.0] - 2026-12-22

### Added

- Android Share button in the player: create a public pCloud link (after explicit confirmation) or share a hash-verified copy of the audio file through the Android share sheet.
- Long-form playback for media of 30 minutes or more: progress is checkpointed about every 5 seconds (view model, playback service and desktop) instead of 30.
- Precision "Fine seek" fader above the timeline on Android and desktop: from the current position to -10 % / +10 % of the full length, applied on release.

### Changed

- Larger artwork and bolder titles in the Android player; clearer time display and title in the desktop player bar.

### Known limitations

- Live pCloud public-link creation and the touch feel of the Android fader still require device qualification.

## [0.4.2-rc.2] - 2026-12-05

### Fixed

- Make the Android audiobook player regression test explicitly select audiobook mode, independently of the neutral default library tab introduced in RC1. All original UI assertions are retained.

## [0.4.2-rc.1] - 2026-12-05

### Added

- Linux browser-based pCloud OAuth with a registered loopback callback, validated state and region, and existing Secret Service token persistence.

### Changed

- Open sign-in on desktop startup after saved-session restoration fails or no session exists.
- Remove the user-facing offline demo and redundant library, queue and playback hints; retain generated media only for explicit smoke diagnostics.
- New profiles start with one neutral Library tab at the source root. Existing saved tabs are preserved.

### Known limitations

- Register the Linux callback URI in the pCloud application settings before live sign-in. Live provider and packaged-browser authorization still require qualification.

## [0.4.1-rc.5] - 2026-12-05

### Fixed

- Track Android keyboard interaction through the public Window.Callback API, preserving delegated event handling and Back exit confirmation without RestrictedApi lint suppression.
- Select the Google-hosted Maven Central mirror first for CI plugin and dependency resolution to avoid canonical Central throttling; retain pinned dependencies and local repository defaults.

## [0.4.1-rc.4] - 2026-12-05

### Fixed

- Use the full primary queue beside the wide Android library, with direct Queue navigation on compact screens and no legacy truncated preview or redundant Open queue action.
- Serialize desktop Clear with playback loads and stop the previous stream before releasing the load gate, even if a subsequent enqueue changes the queue.
- Repair release-candidate comparison links that blocked RC.2 and RC.3 metadata validation.

## [0.4.1-rc.3] - 2026-12-05

- Add a checksum-verified Google Maven Central mirror fallback for the pinned Robolectric runtime when the two Central endpoints fail. Preserve all rc.2 authentication fixes.

## [0.4.1-rc.2] - 2026-12-05

- Restore the original Android application ID and OAuth callback without reverting the Kotlin namespace or Linux packaging. Existing installations under the renamed ID remain separate.
- Allow folder listing when ancestry verification fails; leave unverified Back navigation disabled. Live authentication remains unverified.

### Changed

- Rebuild the Now Playing workspace around a directly visible, fully scrollable queue; provide responsive Android and Linux queue components with current/up-next context and accessible ordering. Primary host composition remains an integration gate.
- Share recursive folder planning for Play and Enqueue across both controllers; preserve active queue selection and progress on append and reject empty, incomplete, cancelled or stale scans.

### Fixed

- Use a shared Back policy with verified folder ancestry and a two-second guarded root exit. Route player Back through actual screen history, integrate the primary queue panes and dismiss the Linux inspector before navigating folders.

- Limit Google Maven lookups to Android-related groups; add a bounded configuration-only dependency refresh for missing pinned plugin markers and transient repository errors.
- Isolate exact CI dependency caches by workflow and toolchain inputs, and disable configuration-cache warning mode during full CI and signed APK assembly.
- Repair the Flatpak release smoke invocation to use mandatory audio-only mpv flags, an exact optional null audio sink, and host-visible temporary media and IPC paths; retain strict argument rejection and verify playback advancement.

## [0.4.0-rc.1] - 2026-12-04

First testing release for the 0.4 minor line, consolidating the unpublished 0.3.3–0.3.5 development checkpoints since v0.3.2.

### Added

- Source-neutral media manifest evidence and Media3 extraction fixtures for WebM and Matroska.
- Packaged Linux playback and SQLite restoration smoke coverage.

### Security

- Provider-owned pCloud playback capability proxy with validated HTTPS redirect hops, bounded admission, route revocation, strict HTTP framing, and redacted diagnostics.
- Descriptor-relative server file access, offline-mount protection, bounded cached health probes and safe library reconciliation.

### Fixed

- Preserve queue identity and position across temporary playback capability failures.
- Prepare mpv replacements paused, reject stale load events and clean up failed preparations.
- Resolve one immutable release commit for every packaging job; keep public downloads on published stable releases.

### Changed

- Gradle 9.9.1, AGP 9.5.2, Compose Multiplatform 1.12.2 and Robolectric 4.18.1; verified download retries and wrapper checksums.

### Known limitations

- Testing prerelease, not stable promotion. Physical-device decoding, live pCloud account flows and full native environment qualification remain external gates.
- WebM WebVTT subtitle extraction is not supported by the pinned Media3 extractor. No video playback or universal codec support is claimed.
- See the candidate manifest for verification scope.

### Testing

- Full `make ci` passed: 409 JVM/Android tests, 155 host checks, lint, debug APK assembly and desktop distribution.
- Real mpv and extracted AppImage smoke tests passed. Signed Android release and Flatpak qualification remain tag-triggered CI gates.

## [0.3.5] - 2026-12-04

### Security

- Move the pCloud playback redirect proxy into the provider module; isolate upstream credentials, bound concurrent requests, and cancel active requests on route revocation.
- Revoke playback capabilities on logout, session replacement, player teardown and failed or superseded loads. Redact stream handles in diagnostics.

### Fixed

- Treat expired pCloud playback capabilities and CDN 404/410 responses as recoverable access failures, retaining the current queue item after retry exhaustion.
- Harden playback queue handoff, source identity checks and mpv route ownership.
- Validate legacy pCloud authentication and stream resolution failures without leaking credentials.
- Reject inconsistent HTTP response lengths, preserve incomplete-read failures, suppress bodyless response payloads and forbid caching of loopback playback capabilities.
- Pause mpv before replacing media; stop failed owned preparations and avoid publishing stale playback state.
- Pin release jobs to the resolved tag commit and verify artifact evidence against that checkout, including manual dispatches.
- Keep public download links on actually published stable releases instead of unpublished changelog candidates.

### Added

- Source-neutral media manifest evidence and synthetic Media3 container extraction regression fixtures; these do not imply universal decoder support. The pinned extractor does not expose the WebVTT track in the synthetic WebM fixture.

### Changed

- Integrate upstream Gradle 9.9.1, AGP 9.5.2, Compose Multiplatform 1.12.2 and Robolectric 4.18.1 pins, verified wrapper checksums and bounded CI download retries.

### Testing

- Before the upstream merge, 146 host checks, 210 provider/core/server/desktop JVM tests and 46 targeted Android tests passed; release metadata validated.
- After the merge and bug sweep, 155 host checks, 215 focused JVM tests, all 111 Android unit/Robolectric tests, four website tests, release metadata and wrapper integrity validation passed. The 59-page website build verified published v0.3.2 download links. Full packaging and release workflow qualification remains outstanding.

## [0.3.4] - 2026-12-04

### Fixed

- Do not require the optional release keystore file during ordinary development builds; release CI still requires it.
- Qualify actual packaged application playback and SQLite restoration in the Flatpak smoke gate.
- Add toolchain specification consistency checks and correct build documentation.

## [0.3.3] - 2026-12-04

### Security

- Stream reads now open every mount-root, intermediate-directory, and final-file component through descriptor-relative `SecureDirectoryStream` operations with `NOFOLLOW_LINKS`; providers without that capability fail closed instead of falling back to check-then-open path access.
- Stream tickets are rejected while the configured mount is offline, including a second mount-state check after the secure file handle is acquired.
- Public `/health` requests no longer perform synchronous pCloud network probes. A single-flight background probe caches status for 30 seconds and exposes a checking state while the first probe is pending.

### Fixed

- Allow mpv's mandatory `--vid=no` audio-only flag through the Flatpak host-mpv bridge while continuing to reject duplicate and untrusted host arguments.
- Buffer an early matching `file-loaded` event until the `loadfile` response identifies the expected playlist entry, avoiding false readiness timeouts for fast local or cached media while still rejecting stale entry events.

### Testing

- Flatpak host bridge contract: 5 tests passed; desktop-test passed; linux-ci passed after the bridge and event-readiness fixes.

- Added HTTP regression tests for intermediate-symlink escape and stale stream tickets after mount loss, plus descriptor-level symlink/traversal tests and deterministic single-flight health-cache tests.
- Server test suite: 20 tests passed, 0 failures, 0 errors, 0 skipped.


### Fixed

- Reject incomplete media-library cleanup and adoption scans; bound adoption candidates and query known paths through SQLite.
- Harden mounted-library scans and HTTP byte-range, HEAD, MIME and empty-file behavior, with regression tests.

## [0.3.2] - 2026-11-21

### Added

- Added a source-neutral media-format evidence registry for deterministic filename/MIME classification, preserving unknown, ambiguous, and conflicting media as library files instead of guessing codec support.
- Added WebM audio-container recognition to local folder/tag enumeration and pCloud MIME classification when extension and MIME evidence are consistent; this does not claim Android video rendering or universal device codec support.
- Added Linux mpv audio-only admission for WebM and Matroska containers, MPRIS audio MIME reporting, and a deterministic Opus/WebM/Matroska smoke covering track discovery, duration, seeking, completion, and incidental-video suppression.
- Added regression tests for media-format conflicts, ambiguous MP4, normalized MIME parameters, WebM audio candidates, HTTP byte ranges, and incomplete source reads.

### Fixed

- Hardened Media3 read recovery: HTTP 416 and out-of-range read positions now trigger bounded range recovery from a fresh stream capability instead of skipping the queue item.
- Added per-media bounded network read retries with 250/500/1000 ms backoff and stable media-ID/timeline checks so stale retries cannot restart a replaced queue.
- Report exhausted range recovery as a playback-position/range problem rather than incorrectly labelling the media corrupt.
- Return HTTP 416 with Content-Range for unsatisfiable byte ranges and fail a stream copy when the source ends before its advertised response length.

### Changed

- Updated dependency and GitHub Actions pins through the ten reviewed dependency PRs (#21–#30), including SQLite JDBC 3.54.1.0 and dbus-java 5.2.2.
- Hardened mpv IPC load readiness with playlist-entry correlation, bounded load waits, typed codec/container/network errors, and stable resume-seek behavior.

### Testing

- `make release-check` passed: 14 YAML specifications, 21 requirements, 22 use cases, and 139 host contract tests.
- `make ci` passed: documentation build (59 pages), Android/JVM/Robolectric tests, Android lint, debug APK assembly, and desktop distribution.
- `make linux-ci` passed: desktop tests, mpv/WebM smoke, crash and local-tag recovery, MPRIS, locked-keyring, and accessibility checks.
- Release gates used an empty temporary keystore-path placeholder only because Gradle validates the optional path during configuration; no signing key or publishable release APK was produced.


## [0.3.1] - 2026-11-01

### Fixed

- Repaired MPRIS D-Bus Java interface package declarations (`MediaPlayer2`, `Player`) missed by the 0.3.0 package rename, which broke desktop-app compilation in CI.
- Added missing `[0.3.0]` comparison link and updated `[Unreleased]` link in CHANGELOG to satisfy the release-changelog-links contract test.
- Resolved high-severity npm audit findings (undici, zod) in website dependencies.

### Changed

- Updated GitHub Actions: `actions/download-artifact` 6→8, `actions/setup-node` 5→7, `docker/setup-buildx-action` 4.2→4.4, `docker/build-push-action` 7.3→7.4, `softprops/action-gh-release` 3.0.2→3.0.3.
- Updated Gradle dependencies: AGP 9.3→9.4, Gradle wrapper 9.6→9.8, Compose BOM 2026.08→2026.09, Gson 2.11→2.14.

## [0.3.0] - 2026-11-01

### Changed

- Renamed root package from `dev.properpcloud` to `dev.fkr.properpcloud` across all modules, tests, packaging, and documentation.
- Modernized Android release signing to the `ANDROID_KEYSTORE_*` environment variable and `keystore.properties` pattern, aligned with sibling projects. The old `PROPERPCLOUD_*` signing variables are removed.
- Added a `release` build type with R8 minification, resource shrinking, and ProGuard rules for Kotlin coroutines, pCloud SDK, Media3, and Compose.
- Release CI now uses `ORG_GRADLE_PROJECT_requireReleaseSigning` and `ANDROID_KEYSTORE_BASE64` secrets instead of `PROPERPCLOUD_REQUIRE_STABLE_SIGNING` and `ANDROID_RELEASE_KEYSTORE_BASE64`.
- Android CI artifact upload now captures all build variants (`apk/*/app-*.apk`) instead of only debug.
- Consolidates the `0.2.0` release-candidate line: source-neutral **Players** discovery with stable target identities, reconnect/deduplication and explicit degraded/unavailable state; audiobook mode with durable per-book chapter resume, independent skip intervals, per-tab speed, sleep/end-of-chapter behavior, and restore-without-autoplay; persistent tabbed audio sessions and directory bookmarks; the optional server-backed pCloud catalog; and the catalog-driven media-library/music-ingest tooling introduced across the RC series.
- Server catalog responses include `bitrateKbps`, with an additive migration for existing catalog databases.
- Playback, queue, progress, browser, player-target, and audiobook persistence consistently use stable source/node/book/target identities rather than expiring stream capabilities.
- Android production no longer falls back to generated demo media when no provider is connected; generated WAV content remains test-only.

### Added

- Complete Material3 Typography scale in the app theme.
- Edge-to-edge display support with proper status bar and navigation bar theming.
- Improved empty and error state screens with better visual hierarchy, actionable buttons, and descriptive copy.
- `keystore.properties.example` template for local release signing setup.
- `proguard-rules.pro` with rules for Kotlin coroutines, Gson, pCloud SDK, Media3, and Compose.
- Linux packaging files updated for the `dev.fkr.properpcloud.app` identifier.

### Fixed

- Hardened Media3 recovery so transient network, authentication, timeout, provider and capability failures preserve queue intent, while proven terminal/missing/corrupt/unsupported items advance only the affected entry and cannot poison or loop the remaining queue.
- Reconciled Media3 timeline selection back into durable/UI queue state across terminal-item compaction and controller disconnect/rebind without accidental autoplay.
- Hardened local/server catalog handling so dropped or stale mounts retain the last-good catalog and fail closed instead of traversing an exposed backing directory.
- Hardened remote-player discovery so provider failures or removal cannot shadow local Media3 authority or silently present stale targets as healthy.

### Security

- Non-loopback server access remains bearer-protected and HTTPS-gated; credentials, bearer values and signed provider URLs remain outside durable playback identity.
- Stable Android signing material is supplied only by the release environment, is not stored in the repository, and release packaging rejects ordinary locally debug-signed APKs.
- `.gitignore` now excludes `keystore.properties`, `*.jks`, and `*.keystore` files.

### Testing

- All 139 host-level specification and contract tests pass under `make local-check`.

### Migration

- The root package rename from `dev.properpcloud` to `dev.fkr.properpcloud` changes the Android `applicationId`. Existing installations must be uninstalled before installing 0.3.0.
- CI secrets must be renamed: `ANDROID_RELEASE_KEYSTORE_BASE64` → `ANDROID_KEYSTORE_BASE64`, `ANDROID_RELEASE_KEYSTORE_PASSWORD` → `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_RELEASE_KEY_ALIAS` → `ANDROID_KEY_ALIAS`, `ANDROID_RELEASE_KEY_PASSWORD` → `ANDROID_KEY_PASSWORD`.

## [0.2.0-rc.11] - 2026-10-08

### Changed

- Updated documentation dependencies to Astro 7.3.7, Starlight 0.42.5, and Astro Check 0.9.10 with compatible transitive security fixes.

### Testing

- Documentation tests, typecheck and site build passed; production audit has no high-severity advisories. Moderate transitive PostCSS issues remain pending upstream resolution.

## [0.2.0-rc.10] - 2026-09-30

### Added

- Carries forward the untagged rc.9 server-catalog addition: responses expose `bitrateKbps`, with an additive migration for existing catalog databases.

### Fixed

- Hardened Android playback failure handling so transient network/access failures remain recoverable without consuming queue entries, permission and expired-access failures surface actionable redacted guidance, and corrupt/unsupported media is classified explicitly while terminal bad items still advance boundedly.
- Hardened media-library boundary checks so stale or dropped mounts cannot be traversed as ordinary backing directories during catalog operations.
- Stopped release packaging from silently publishing APKs signed by a newly generated container-local debug key. Publishable Android artifacts now require an externally injected stable signing authority and fail closed when it is absent or incomplete. Because the older RC CI signing keys were ephemeral and are not recoverable, moving from those RCs to the first build under the stable signer requires a one-time uninstall/reinstall.
- Records rc.9 as an untagged local metadata candidate; rc.10 is the first taggable candidate after immutable `v0.2.0-rc.8`, avoiding a retroactive rc.9 tag.

### Testing

- Requalified the candidate with 306 Gradle/JVM/Robolectric tests, 139 host tests, 3 documentation tests, Android lint/APK assembly, stable-signer regression checks, and the complete `make ci` gate; all executed checks pass before the rc.10 metadata cut.

## [0.2.0-rc.9] - 2026-09-29

### Added

- Server catalog responses now expose `bitrateKbps`, with an additive migration for existing catalog databases.

### Fixed

- Repaired the release-candidate metadata lineage after immutable tag `v0.2.0-rc.8` was created from a tree whose canonical `VERSION`, changelog, release manifest, and AppStream metadata still identified rc.7. The existing tag is not rewritten; rc.9 is the corrective candidate.

### Testing

- Re-ran the release/debug verification sequence (`make doctor`, `make test`, `make lint`, `make build`, and `make ci`) before preparing this metadata correction; all gates were green, with 303 Gradle/JUnit tests and 136 host/spec tests passing.

## [0.2.0-rc.7] - 2026-09-25

### Added

- Added a stable, source-neutral **Players** overview that deduplicates known playback targets across reconnect/discovery and exposes connectivity, playback state, current media, and safe local controls through the existing controller authority.
- Added audiobook playback state with durable per-book resume, chapter-aware navigation, playback speed, configurable skip intervals, sleep/end-of-chapter stopping behavior, and restore-without-autoplay semantics isolated from normal music queue modes.
- Added persistent directory bookmarks to the Android folder browser for quick return to known library locations.

### Changed

- Simplified Android pCloud/server settings copy by removing developer-oriented OAuth/client-ID controls and credential-storage implementation banners from the normal user surface while preserving the existing authentication and vault behavior.
- Updated Android first-run/privacy/user documentation to reflect the production **No library connected** state; deterministic generated WAV media remains test-only on Android and available as a Linux verification source.

### Fixed

- Android **Play folder** now queues the recursive subtree, so folders whose top level contains only subdirectories still reach playable descendants; direct-only playback remains an explicit secondary action.
- Folder and generic-file rows no longer expose the internal “stable source identity” wording in visible labels.
- Reissued the rc.6 playback-liveness hardening after closing a release-runner-only test discovery defect: the stdlib host gate runs exactly its 40 unittest modules instead of importing the separate pytest-only music-ingest suite. The executed unittest count remains 136, so clean GitHub runners do not require an accidental host `pytest` installation before tag metadata validation.
- Carries forward rc.6's bounded Media3 terminal-item skipping, source-neutral terminal-vs-transient stream-resolution classification, stable queue/timeline reconciliation across controller rebind, manual post-error recovery, and removal of the Android production demo source.

### Testing

- The Players/audiobook implementation and subsequent settings-polish pass were independently reviewed; focused core-model/source-server tests and the 136-test local host gate are green before release-candidate packaging.
- Reproduced the rc.6 GitHub failure on exact tag/SHA and verified it was `ModuleNotFoundError: pytest` during stdlib discovery rather than a playback regression.

## [0.2.0-rc.6] - 2026-09-16

### Fixed

- Hardened Android Media3 playback liveness so item-scoped terminal decode, format, missing-media,
  and provider-proven unavailable failures advance monotonically to the next eligible queue entry
  when one exists, while final/all-bad queues terminate boundedly without repeat-wraparound or an
  error/skip loop. Manual Next, Previous, selection, and explicit retry re-prepare from stable
  source/node identity so one bad item cannot poison later valid playback.
- Added source-neutral stream-resolution failure classification across direct pCloud and server
  catalog adapters. Proven item-unavailable failures may omit only that stable item; offline,
  timeout, authentication, 5xx, and temporary capability failures preserve the queue and remain
  recoverable instead of destructively cascade-skipping later entries.
- Reconciled player-confirmed Media3 timeline identity back into durable/UI queue state after
  terminal-item compaction and across controller disconnect/rebind, preserving the intended stable
  current item and sane position without accidental autoplay.
- Removed the Android production demo library and demo-mode fallback. First run and provider
  disconnect now use an explicit no-library-connected state or another already-connected provider,
  while deterministic generated WAV media remains confined to the Android test source set.

### Testing

- Added focused regression coverage for bad→good, good→bad→good, consecutive/all-bad queues,
  terminal final items, transient resolver failures, manual post-error recovery, queue/timeline
  convergence, controller rebind, and generated test-media behavior.

## [0.2.0-rc.5] - 2026-09-08

### Added

- Added capability-gated Linux system-tray playback controls with Show, Play/Pause, Previous,
  Next, and Quit actions plus one now-playing notification per newly audible stable track. The
  desktop window hides on close only when a tray recovery surface is actually available.
- Added an optional self-hosted pCloud library server with pooled REST access, owner-only
  reloadable session files, live connectivity health, recursive provider metadata caching,
  folder creation, metadata lookup, and signed-link generation while retaining pCloud IDs as
  stable source identity.
- Added a persistent rclone full-remote mount template plus systemd user units and an incremental
  SQLite catalog scanner. Changed audio files are tag-inspected and SHA-256 fingerprinted with
  technical/path metadata; unchanged files are reused, duplicate groups are indexed, and an
  unavailable provider or mount preserves the last good catalog for explicit degraded operation.
- Added server browse/search/status/scan/node/duplicate APIs, short-lived range-capable local
  playback tickets, a source-neutral server `AudioSource` adapter, and `properpcloud library
  scan|status|search` commands on the native desktop entry point.
- Android can now connect to the optional server catalog, persist it as a selectable source,
  browse the server-generated folder tree, restore stable server queue identities, and resolve
  fresh server playback tickets through the existing Media3 path instead of scanning pCloud on
  the device.
- Added persistent tabbed audio sessions on Android and Linux with configurable library roots. Each tab keeps its own pCloud browser location,
  queue/current item, resume position, speed, volume, shuffle, and repeat state; switching tabs
  checkpoints and pauses the old tab and restores the new tab without autoplay.
- Added active-tab tree search, name/date/size sorting, current-track and last-played/progress
  browser cues, explicit resume, named queue playlists, drag reordering with non-drag alternatives,
  ±30-second seeking, 0.5–3× playback speed, sleep timers, and desktop Space/arrow media shortcuts.
  Durable tab/playlist state uses only stable source/node/folder identities; signed pCloud stream
  URLs remain just-in-time capabilities and disconnected pCloud queues are preserved for reconnect.
- Added an extensive `/tmp/dib/media-library` organization/import layer for external-disk
  discovery catalogs. Imports are dry-run by default, preserve source-disk/path provenance,
  support filename+size or exact SHA-256 dedupe, stage copies before atomic visibility, retry
  bounded transient FUSE errors, and publish per-run manifests plus a consistent SQLite snapshot.
- Added FTS5 filename/path search, optional ffprobe/exiftool audio/image enrichment, FLAC/photo
  query filters, verification, by-type/source space reports, report-only cleanup candidates, and
  a documented independent-backup strategy; the live writable SQLite state stays local rather
  than relying on WAL/locking semantics through the pCloud/rclone mount. Canonical writes now
  fail closed if `/tmp/dib` is not mounted, arbitrary `fuse.rclone` state locations are rejected,
  manifests stream through local spools for large catalogs, supplied SHA-256 evidence is verified,
  malformed/missing source rows are isolated, and cleanup diagnostics are bounded while covering
  interrupted uploads and untracked cloud media. Import planning/writes are locally serialized per
  library root, dry-run counters cannot masquerade as completed copies, and source/destination
  traversal through absolute paths or intermediate symlinks is rejected before media access.
- Added resumable music ingestion from external-disk catalogs into `audio/music` with full-ancestry
  exclusion of sample/podcast/recording trees, NFC/pCloud-safe filenames, staged Mutagen metadata
  normalization with original-tag provenance, exact SHA-256 duplicate suppression, MP3 bitrate
  quality tiers and replacement auditing, and portable ingest/quality/unsorted reports under
  `media-library/metadata`.

### Security

- Non-loopback server binds require an owner-only bearer-token file and remote catalog clients
  require HTTPS. pCloud credentials, API bearer values, provider signed URLs, and local mount
  paths remain outside durable media identity and stream tickets expire from process memory.
- Android stores the optional server API bearer under a separate Android Keystore AES-GCM key,
  keeps it out of presentation/queue state, clears transient plaintext byte buffers where
  practical, and probes the server successfully before persisting a new server session.

### Fixed

- Hardened tabbed desktop playback for long-running sessions: tab count is bounded and reorderable,
  closing/switching the active tab stops its old mpv load, stale asynchronous stream resolutions
  cannot become audible, unexpected mpv exits re-resolve the stable track and restore position/
  play-pause intent, audio output is reloaded on resume for device changes, process descriptors are
  reaped deterministically, stale per-tab settings are removed, and corrupt SQLite state is
  quarantined before starting from clean user state.
- Hardened local-library mount loss so production scans verify the configured path is still an
  actual mount point rather than merely a readable backing directory. A dropped rclone/FUSE mount
  now fails the scan closed and retains the last-good SQLite catalog instead of pruning it as an
  empty library; the server unit weakly starts the mount while remaining alive for degraded browse.

## [0.2.0-rc.4] - 2026-08-28

### Added

- Added filesystem-first filename search on Android and native desktop. Search opens from the
  magnifying-glass control, updates automatically from three characters with a short debounce,
  matches names case-insensitively, and keeps deterministic natural/stable ordering without
  requiring embedded metadata.
- Added persisted search match filters for directories, generic files, audio files, and playlist
  files. Generic `files` remains the intentional superset, while audio/playlist filters can be
  selected independently when generic files are disabled; duplicate stable identities are removed.
- Added durable, separately configurable playback history with bounded retention. History is
  disabled by default, stores stable source/node identities rather than stream capabilities, and
  remains distinct from the queue/progress state required for crash/session restoration.

### Fixed

- Hardened Android and desktop playback recovery for stale or failed provider stream locations.
  Retriable HTTP/network failures now re-resolve the playable location from stable media identity,
  rebuild/reprepare the current item, and preserve the intended queue item and position instead of
  repeatedly handing Media3/mpv the already-failed direct URL.
- Explicit **Play** after a terminal playback error now enters the same bounded recovery path, so a
  bad HTTP status does not permanently poison later Play/Pause attempts. Recovery recognizes the
  reviewed transient/auth/stale-link status set, follows nested causes, and keeps permanent client
  failures fail-closed rather than retrying indefinitely.
- Closed the Android Media3 experimental-API lint boundary at the application container so release
  lint remains green without a baseline or global lint suppression.

### Changed

- Queue state is persisted after successful queue/selection mutations and restored by stable
  identity at startup. Expiring provider URLs are never used as durable queue identity.
- Playback progress now checkpoints on a 30-second cadence and at lifecycle/transition boundaries
  such as pause, item change, stop/close, completion, and forced shutdown paths, avoiding repeated
  per-second paused writes while preserving bounded resume accuracy.
- Android DataStore and desktop SQLite persistence were extended additively for the new player,
  history, and search-preference state; malformed/stale positions are normalized conservatively and
  existing persistence remains backward-compatible.
- pCloud and local-folder library adapters now expose stable generic/playlist file nodes needed by
  filename search instead of discarding every non-audio entry from the searchable library model.

### Testing

- Added deterministic loopback-HTTP recovery coverage proving failed/stale stream resolution is
  reacquired and resumed without persisting the ephemeral URL, plus Android explicit-recovery tests.
- Added search/filter, queue/progress/history persistence, repository codec/SQLite, and desktop
  process-smoke coverage. The release gate exercises filename search plus queue, progress, history,
  and filter restoration after SQLite reopen.
- Revalidated the complete Android/JVM/desktop/docs/Linux release stack, including packaged crash
  recovery, local-tag recovery, MPRIS controls, locked-keyring handling, accessibility capture,
  release metadata, and zero-vulnerability documentation dependencies.

### Known limitations

- Search in this candidate is filename/name based. ID3 artist, title, year, and other embedded-tag
  match types remain intentionally deferred until the filesystem-first path is established.
- This candidate does not promote stable `0.2.0`: physical power-cut durability, physical media-key
  and suspend/resume observations, GNOME/KDE session evidence, protected EU/US provider validation
  and soak, and the existing Linux accessibility/promotion boundaries remain explicit blockers.

## [0.2.0-rc.3] - 2026-08-27

### Added

- Added a native-desktop `--generate-playlists <local-root>` batch CLI that previews by
  default, requires `--write` for materialization, exposes all five deterministic playlist
  orders, and keeps recursive/per-album scope explicit through the same selected-root,
  revision-bound workbench used by the desktop UI.
- Added an explicit `title-number` playlist order. A leading decimal integer in the embedded
  `TITLE` sorts numerically (`01`, `2`, `10` => `1`, `2`, `10`), with deterministic handling
  for ties, non-numeric titles, missing titles, filenames, and stable paths.
- Added typed, revision-bound tag and playlist review projections. Playlist checkpoints expose
  every exact safe `./...` target path plus every final M3U8 line before any playlist bytes are
  created.
- Added a real-WAV integration test covering folder/filename tag inference, explicit approval,
  dry-run preflight, verified jaudiotagger-backed local writes, fresh metadata readback,
  relative extended-M3U generation, and resulting playback queue order.

### Changed

- Native-desktop tag review is now diff-first: the frozen review presents explicit **Earlier**
  and **Later** values and distinguishes ordinary changes, additions from empty values, and
  destructive removals to empty while retaining rule/confidence provenance, warnings, conflicts,
  filename/path identity, and the existing hash/revision/rollback safety boundary.
- A successful tag dry-run and the final replacement confirmation now explicitly reference the
  same frozen Earlier/Later review revision; watcher/reconciliation drift invalidates that review
  rather than refreshing values underneath the user.
- Playlist CLI preview prints the exact prospective playlist contents rather than a count-only
  summary; `--write` remains the separate materialization confirmation and stale membership,
  content, or revision evidence fails closed before the first output byte.
- Clarified that filesystem watcher events invalidate and reconcile reviewed work but do not
  perform unattended playlist writes; bounded post-sync regeneration remains playlist-only and
  can resume only from an explicitly submitted, still-current reviewed batch.
- Updated metadata documentation with the exercised ID3v2.3/v2.4 compatibility boundary,
  modeled writable fields, preservation of unrelated ID3 frames, current native local-root
  support, and the preview-first CLI workflow.

### Known limitations

- This release candidate does not claim stable `0.2.0` promotion. Physical power-cut filesystem
  durability, physical media-key behavior, a real suspend/resume cycle, GNOME and KDE Plasma
  observations, protected Europe/United States pCloud account validation, and the retained
  protected-provider soak remain unresolved stable-promotion gates.
- Linux AT-SPI/screen-reader traversal remains blocked by the current Compose Multiplatform Linux
  accessibility boundary; selected-folder keyboard/focus/large-text review and a supported Linux
  accessibility bridge or explicit maintainer exception remain required for stable promotion.
- The exact immutable `v0.2.0` Arch archive rebuild is still a post-tag stable-release gate and is
  deliberately not represented as completed by this prerelease.

## [0.2.0-rc.2] - 2026-08-23

### Testing

- Added a packaged native-desktop recovery smoke that externally sends `SIGKILL` only after
  the recovery-armed atomic tag replacement completes, then starts a fresh packaged process,
  supplies the selected scratch root again, rediscovers durable recovery authority, and verifies
  exact-hash guarded rollback without retaining private paths, provider URLs, or credentials.
- Revalidated the release candidate with the pinned Docker toolchain, desktop JVM/JUnit suite,
  complete Linux CI smoke set, host specification checks, and fail-closed `0.2.0` readiness gates.

### Changed

- Promotion evidence now distinguishes verified packaged process restart/reselection recovery
  from still-unverified physical power-loss durability.
- Linux screen-reader/AT-SPI promotion status now records the current Compose Multiplatform Linux
  accessibility boundary as an upstream blocker instead of presenting it as an ordinary manual
  check that could be completed on the existing packaged UI.

### Known limitations

- Physical power-cut durability, physical media-key and suspend/resume observation, GNOME/KDE
  session checks, protected EU/US provider accounts and retained provider soak, and the exact
  post-tag `v0.2.0` Arch rebuild remain explicit promotion gates.
- Real Linux AT-SPI/screen-reader traversal is blocked by the current Compose Multiplatform
  Linux accessibility boundary; final promotion requires an explicit documented exception or a
  supported Linux accessibility bridge/UI strategy rather than silently marking that gate passed.

## [0.2.0-rc.1] - 2026-08-22

### Added

- Folder metadata-suite playlist generation now supports deterministic direct-folder and
  explicit subtree `.m3u8` plans with relative paths, natural filename, disc/track tag,
  tagged-title, or modification-time ordering, trusted-duration `EXTINF`, safe tag-derived
  display naming, stale-evidence preflight, and bounded playlist-only post-sync regeneration.
- A shared local-root metadata-suite session adds revision-bound preview/confirmation for tag
  and playlist work, keeps recursive playlist consent independent from recursive tag mutation,
  revokes stale reviews/queued regeneration on reconciliation signals, and requires a fresh
  post-write scan before deriving playlists after confirmed tag changes.
- A neutral local-filesystem workbench host now proves explicit writable-root and atomic-move
  capability, registers a real JVM `WatchService` lease before scanning, invalidates reviews on
  relevant events before debounce, reconciles overflow/invalid observers through full rescans,
  and never turns watcher or post-sync activity into tag writes.
- Native Compose Desktop can now bind an explicitly user-selected local directory to that host as
  a separate filesystem-first `AudioSource`, with opaque stable source/node IDs, direct browsing
  and playback, live/stale reconciliation state, preview/dry-run/confirmation tag controls, and
  independently gated direct or recursive playlist materialization. The selected private root is
  session-scoped rather than persisted, and source switching closes the observer and local queue
  authority.
- A cheap host-side `make local-check` workflow is now the default routine developer gate,
  with optional portable-JVM `make fast-test` when the pinned image is already available,
  while GitHub Actions retains Robolectric, Android lint, APK assembly, docs, and the complete
  `make ci` merge verification.

### Planned

- Complete the remaining folder-scoped Tag workbench release boundary with a truthful Flatpak
  document-portal directory lease/path mapping (without broad host/home access), Android SAF as a
  separate platform adapter, and the remaining conflict/power-loss/rollback plus
  accessibility/platform evidence before claiming the full workbench release-ready.
- `0.2.0` promotion only after the protected EU/US provider, alternate desktop,
  physical media-key/suspend, and real screen-reader gates are complete.
- Verified offline pinning, saved roots, long-form controls, and Android Auto after
  cross-platform queue/progress semantics stabilize.

### Known limitations

- This is a release candidate for hands-on testing, not the final `0.2.0` promotion.
- Physical power-cut durability, real packaged restart/reselection recovery, selected-folder
  screen-reader/focus review, physical media keys and suspend/resume, GNOME/KDE observations,
  and protected EU/US provider soak/account evidence remain explicit final-release blockers.

## [0.1.10] - 2026-08-05

### Added

- Shared Android/Linux signed-link retry policy and desktop stream-failure classification
  that distinguish unexpected playback loss from normal EOF, explicit stop, and process exit.
- Keyboard-first library and queue focus with visible selection, F1 help, complete play,
  append, inspect, reorder, and remove alternatives, and modal shortcut suppression.
- Executable current-session Secret Service/MPRIS evidence, immutable Arch clean-build,
  bounded resilience-soak, and fail-closed `0.2.0` promotion validation commands.
- A canonical `0.2.0` promotion matrix and release evidence schema separating automated,
  current-session, visual, protected-provider, and explicitly accepted boundary states.
- Isolated locked-keyring, 200% high-contrast capture, externally driven MPRIS control,
  and packaged logind sleep-monitor gates with redacted retained evidence.
- A normative folder-scoped Tag workbench specification for reviewing one directory at a
  time, reconciling live changes, proposing deterministic corrections, and applying only
  explicitly approved local edits through an atomic, verified, rollback-capable pipeline.

### Changed

- The documentation header now exposes the latest published release from canonical
  changelog data, and the landing page provides direct Android APK, AppImage, Flatpak,
  checksum, evidence, source, and package-channel links.
- The repository changelog is now generated as a first-class searchable documentation
  page, and the Pages workflow rebuilds when `VERSION` or `CHANGELOG.md` changes.
- Documentation synchronization removes duplicate copied page headings and validates the
  rendered release badge, binary links, changelog route, and release-token closure.
- Linux playback now performs one bounded capability re-resolution per stable media
  identity and cooldown window, resuming from durable progress without automatically
  restarting the mpv process or exposing provider URLs in state or diagnostics.
- The roadmap now treats published `0.1.9` AppImage/Flatpak evidence as complete and lists
  only executable current-host, alternate-session, visual, soak, and protected-provider
  blockers before `0.2.0`.
- Desktop credential restoration performs bounded Secret Service lookup off the UI thread;
  a locked collection leaves the client responsive and exposes a fixed recovery message.
- The Linux client listens for logind `PrepareForSleep`, force-checkpoints and pauses active
  playback before sleep, then resolves a fresh capability and resumes once after wake.
- Compose Desktop now exposes explicit heading, selection, current-track, and player-state
  semantics plus a deterministic black/white/yellow high-contrast palette and non-color labels.

### Security

- Current-session evidence uses a disposable random Secret Service value, clears it
  immediately, and records neither the value nor the session D-Bus address.
- The locked-keyring gate operates on a private ephemeral D-Bus/keyring, returns no
  credential, enforces a five-second maximum, and never touches the real user collection.
- Stream refresh status is fixed and redacted; signed URLs and provider response content
  remain outside persistence, UI state, logs, and evidence.

### Testing

- Added shared retry-policy, mpv EOF/stop/failure classification, shortcut resolution,
  selection bounds, readiness-schema, session-audit, Arch-gate, and soak-contract tests.
- Added sleep-transition policy, blocked-vault timeout, external MPRIS method, Flatpak
  logind permission, accessibility semantics, and current-host evidence contract coverage.

### Known limitations

- The Tag workbench is a reviewed specification in this release, not an implemented file
  mutation surface. Existing Tag studio export behavior remains unchanged.
- `0.2.0` still requires protected EU/US provider evidence, GNOME and KDE observations,
  physical media-key and suspend/resume checks, and a real screen-reader review.

## [0.1.9] - 2026-08-03

### Added

- Explicit unexpected-mpv-exit state with a user-controlled restart-and-resume action;
  automatic player restart attempts remain exactly zero.
- A real-host crash-recovery smoke that forcibly terminates mpv, verifies stable queue
  identity, and requires resumed playback to remain within a five-second checkpoint bound.
- A clean-profile runner for packaged desktop and AppImage smoke tests, including an
  isolated temporary directory that prevents stale extract-and-run state, plus isolated
  Flatpak application HOME/config/data/cache/state paths.
- A deterministic AppImage smoke path that explicitly extracts into a private directory,
  verifies the reviewed `AppRun`, embedded version metadata, and launcher containment,
  then executes the packaged smoke instead of trusting runtime extract-and-run caching.
- Retrying MPRIS identity and playback-status probes so transient D-Bus registration
  races cannot fail an otherwise healthy Flatpak package run.
- A complete release-graph validator covering immutable version/tag/commit provenance,
  required artifact kinds and filenames, sizes, SHA-256 evidence, checksum closure,
  release notes, symlink rejection, and forbidden secret/ephemeral fields.
- An Arch `PKGBUILD` renderer that requires a real HTTPS source archive and calculates
  its checksum instead of accepting `SKIP` or unresolved placeholders.
- A detailed GNOME/KDE/i3, accessibility, package, and soak evidence matrix whose
  unverified cells remain explicit blockers for `0.2.0`.

### Changed

- The Linux gate now includes forced crash recovery and packaged clean-profile smokes in
  addition to unit, application-image, normal mpv/SQLite, and MPRIS checks.
- Tagged AppImage and Flatpak jobs run application smokes with isolated user state, and
  publication revalidates the finalized artifact graph against `GITHUB_SHA`.
- Player IPC polling reports fixed local health messages and cannot expose provider
  response data through process-exit diagnostics.

### Security

- A crashed player is never restarted automatically; recovery requires an observable
  user action that re-resolves the current stream and uses durable progress.
- Release publication rejects artifact symlinks, unsafe paths, missing or extra checksum
  entries, mismatched evidence, and secret-bearing evidence keys.
- Arch package preparation rejects insecure source URLs and floating/skipped checksums.

### Testing

- Added pure exit-state tests, real mpv termination/restart coverage, clean-profile
  environment tests, release-graph mutation tests, Arch renderer tests, and a simulated
  delayed Flatpak playback-status registration regression.

### Known limitations

- Clean-profile workflow wiring is automated, but final AppImage/Flatpak evidence still
  belongs to the immutable tagged release run.
- GNOME, KDE Plasma, and i3 keyring/MPRIS/suspend cells, the manual accessibility matrix,
  a four-hour soak, the final Arch `makepkg --cleanbuild`, and protected EU/US provider
  validation remain external blockers for `0.2.0`.

## [0.1.8] - 2026-08-03

### Added

- A shared queue-restoration algorithm that repairs stale snapshots by stable identity,
  preserves the selected surviving item, and chooses a deterministic nearest fallback.
- Desktop Secret Service regression coverage for missing tooling, caller-buffer clearing,
  and invalid key rejection.
- Host-side tests for the Flatpak-to-host mpv argument boundary.

### Changed

- Android and Linux now persist partially repaired queues immediately and report omitted
  entries rather than rediscovering the same stale state on every launch.
- Desktop progress is force-checkpointed before queue mutation, on playback failure,
  during disconnect, and on orderly shutdown instead of only at five-second boundaries.
- mpv JSON IPC commands carry request IDs, ignore unrelated messages, enforce bounded
  responses, and require an explicit successful command result.
- Desktop pCloud disconnect removes the active source locally first, stops pCloud
  playback, persists a disconnect tombstone and clears affected queue state before
  attempting Secret Service cleanup and typed remote session revocation.
- AppStream metadata now records release history and release validation requires the
  current `VERSION` to be represented.

### Security

- Secret Service subprocesses are bounded and terminated on timeout, caller credential
  buffers are cleared in `finally`, lookup keys are constrained, and oversized results
  are rejected.
- The Flatpak host-mpv bridge rejects arbitrary host command flags and accepts only the
  deterministic properpcloud playback contract plus its private runtime socket.
- mpv failures expose a fixed command error rather than response data that may include an
  ephemeral signed stream location.

### Testing

- Added shared restoration tests for missing predecessors, missing selected entries,
  end-of-queue fallback, and fully unavailable queues.
- Added Android orchestration coverage proving the repaired selection and rewritten
  persisted index.
- Expanded desktop mpv protocol tests for event filtering, response correlation, and
  redacted command failures.

### Known limitations

- Protected pCloud account validation and the GNOME/KDE/i3 compatibility matrix remain
  external gates; this patch makes no new live-provider claim.
- Automatic mpv crash restart, long-duration soak evidence, broad desktop accessibility,
  and reproducible Arch packaging are intentionally assigned to `0.1.9`.

## [0.1.7] - 2026-08-03

### Added

- The first native Linux foundation: a JVM 17 `core-model` artifact and Compose Desktop
  client with folder browsing, deterministic queues, SQLite state, mpv JSON IPC,
  Secret Service sessions, MPRIS, and XDG paths.
- Astro Starlight documentation plus a dedicated Linux integration workflow covering
  the desktop application image, real mpv/SQLite, and packaged MPRIS.
- Checksum-pinned x86_64 AppImage and Freedesktop 25.08 Flatpak packaging, smoke-tested
  in CI and published with the tagged release.
- Secret-safe local OAuth configuration that reads only the public
  `PCLOUD_CLIENT_ID` from an ignored `.env`.
- A committed `.env.example` and host-side regression tests for dotenv parsing,
  quoting, environment precedence, duplicate keys, and malformed identifiers.

### Changed

- Android, metadata, pCloud, and WebDAV modules consume the same portable JVM core
  artifact used by the desktop client.
- Tagged releases aggregate Android, AppImage, and Flatpak jobs into one checksum
  manifest, provenance record, workflow artifact, and GitHub release.
- Tagged builds now receive properpcloud's registered public pCloud application ID
  through the GitHub repository variable, enabling the ordinary OAuth button.
- Android account settings describe direct username/password sign-in only as a
  collapsed fallback when OAuth is configured.

### Security

- `.env*` files are excluded from Git and Docker build contexts. Client tooling
  exports only the public application ID and never reads or passes
  `PCLOUD_CLIENT_SECRET` to Gradle, containers, binaries, CI, or release artifacts.

### Testing

- The build path is validated from dotenv/environment configuration through Make,
  Docker, Gradle, and Android `BuildConfig`, with malformed configuration failing
  closed before client compilation.

### Known limitations

- Protected live OAuth authorization, denial, regional logout, and device-log
  redaction evidence remains a maintainer/device gate outside public CI.

## [0.1.6] - 2026-08-02

### Added

- A clearly labelled interim direct pCloud sign-in path implementing the provider's
  documented HTTPS `userinfo` authentication with explicit Europe/United States choice.
- Token-kind-aware session persistence and SDK authentication for OAuth bearer tokens
  and direct-login `auth` tokens.
- A safer account-settings layout that separates recommended OAuth, interim direct
  sign-in, and advanced developer configuration.
- The supplied raster properpcloud logo in README and in-app About branding.

### Changed

- Tagged releases no longer require a pCloud client ID while the developer console is
  unavailable; a configured ID is still validated and immediately enables preferred OAuth.
- Legacy-auth SDK reads move all method parameters and the `auth` token from URL queries
  into HTTPS form POST bodies.
- Disconnect invalidates OAuth and legacy tokens with their respective documented
  transport conventions while preserving local-first removal.

### Security

- Direct-login passwords are held only in short-lived UI/request state, removed from the
  form before the request starts, never persisted/logged/exported/backed up, and sent only
  to the explicitly selected allowlisted regional pCloud API over HTTPS POST.
- Direct authentication disables redirects, bounds response size and time, avoids
  cross-region credential probing, and retains only numeric provider rejection codes.
- Direct-login tokens request a 90-day absolute lifetime and 30-day inactivity lifetime
  rather than the provider's longest possible lifetime.

### Testing

- Added direct-login result, buffer-clearing, network/redaction, legacy SDK request
  transformation, regional-host rejection, and Compose account-settings coverage.

### Known limitations

- pCloud's public direct-login documentation does not describe a two-factor challenge;
  affected accounts may require OAuth once application registration becomes available.
- Live direct-login and OAuth validation require a disposable provider account and remain
  outside public CI; the release is an evaluation build signed with an Android debug key.

## [0.1.5] - 2026-08-02

### Added

- A source-neutral playback-checkpoint policy keyed exclusively by stable source/node
  identity, with coalesced periodic writes and explicit lifecycle flushes.
- Durable progress checkpoints on app background, ViewModel teardown, queue replacement,
  manual item transitions, disconnect, playback errors, task removal, and service teardown.
- A bounded signed-link retry gate that permits one immediate refresh and a later retry
  after cooldown instead of permanently exhausting a track for the process lifetime.
- Direct `MainViewModel` orchestration tests with an injected playback-controller port.
- Frozen `0.1.5` queue/progress JSON fixtures that Android reproduces byte-for-byte and
  Linux `0.2.0` must replay before claiming semantic parity.

### Changed

- Playback-controller connection failures and stale persisted queues are surfaced as
  actionable UI messages instead of silently degrading.
- Queue restoration removes unavailable entries, persists the repaired queue, and reports
  partial or complete restoration failure.
- Persistence serialization is centralized in a tested codec that stores stable identity,
  timing, completion, and speed—never signed stream capabilities.

### Security

- Controller connection failures use a fixed redacted message rather than arbitrary
  exception text that could contain transport details.
- Progress and compatibility fixtures exclude tokens, signed URLs, local paths, and
  provider response bodies.

### Testing

- Added progress-threshold/force/completion tests, signed-link retry cooldown tests,
  exact persistence fixture tests, and controller/progress/stale-queue orchestration tests.

### Known limitations

- Abrupt kernel/process termination can still lose the final sub-checkpoint interval when
  Android invokes neither Activity nor service lifecycle callbacks.
- Physical-device process-death, TalkBack, 200% font, codec, headset/media-key, and
  Android 17 validation remain external release gates.

## [0.1.4] - 2026-08-02

### Added

- Release-time injection of properpcloud's public pCloud application client ID, enabling
  an ordinary one-tap **Sign in to pCloud** flow without asking users to create an app.
- Advanced developer override for personal/test pCloud applications, including the exact
  package-derived redirect URI and a direct link to pCloud's developer site.
- Typed provider-side token revocation using the account's regional pCloud API host.

### Changed

- Settings now explain the application-ID/token distinction: users authenticate only on
  pCloud's official surface and the approved access token returns directly to the app.
- User-facing tagged releases fail closed when the public `PCLOUD_CLIENT_ID` repository
  variable has not been configured; ordinary source builds remain usable with a custom ID.
- Disconnect removes the encrypted local session and provider source immediately, then
  clears queues containing pCloud media and reports remote invalidation as confirmed,
  already inactive, or unconfirmed.

### Security

- properpcloud still never collects a pCloud account password or asks users to copy an
  access token. The client ID is public application metadata, not a client secret.
- Remote logout sends the OAuth bearer token in the HTTPS Authorization header rather
  than a URL, rejects redirects and unknown regional hosts, bounds response size/time,
  and never surfaces provider response bodies or credential-bearing exceptions.
- Local disconnect succeeds independently of network availability; remote-revocation
  failure cannot restore or retain the local credential handle.

### Testing

- Added bundled/custom/missing OAuth configuration tests, redirect-URI tests, local-first
  registry disconnect coverage, and typed revocation success/inactive/failure tests.

### Known limitations

- The maintainer must register properpcloud once in pCloud's developer console, enable
  implicit grant, register `pcloud-oauth://dev.fkr.properpcloud.app`, and set the resulting
  public client ID as the repository variable before publishing `v0.1.4`.
- Live US/EU OAuth and logout validation, production signing, physical-device
  accessibility, and Android 17 runtime validation remain external gates.

## [0.1.3] - 2026-08-02

### Added

- First-class **Tag studio** for editing title, artist, album, album artist, genre,
  year, track/disc values, composer, comments, ISRC, MusicBrainz IDs, and lyrics while
  displaying the original embedded value and provenance beside every draft field.
- Folder, queue, and now-playing entry points for single-file editing plus a bounded
  20-file selection workflow for common-field updates and deterministic track sequencing.
- Explicit MusicBrainz candidate review with confidence, per-field acceptance, and
  disclosure of the textual fields and duration sent to the provider.
- Exact pCloud download-to-staging using provider SHA-256 checksums and matching
  pre/post revision snapshots before any tag work begins.
- Verified single-file exports and multi-file ZIP bundles with SHA-256 evidence and a
  CSV manifest, shared through a narrowly scoped Android `FileProvider` URI.
- Bounded retention for app-private metadata source copies and verified exports.

### Changed

- Metadata batch cancellation now propagates immediately instead of being converted
  into an ordinary per-file failure.
- Empty batch inputs preserve existing values; clearing a field requires an explicit
  clear action.
- Settings now distinguish implemented inspection/edit/export capabilities from the
  deliberately disabled cloud-overwrite boundary.

### Security

- Original local/demo bytes and pCloud objects remain unchanged; jaudiotagger writes
  only to separate app-private candidates and rereads every requested mutation.
- pCloud preparation rejects size/hash mismatches or a source revision change during
  download and removes incomplete local copies.
- The current pCloud SDK exposes ordinary overwrite but no atomic expected-revision
  replacement primitive, so remote metadata overwrite remains unavailable rather than
  introducing a check-then-write race.

### Testing

- Added real demo-WAV editor/export and ZIP-manifest integration tests, metadata draft
  and batch precedence tests, pCloud stable-download/conflict tests, and Tag studio UI tests.

### Known limitations

- Artwork mutation, Android Chromaprint generation, AcoustID configuration UI, and
  atomic remote replacement are not enabled.
- Live pCloud account validation, production signing, physical-device accessibility,
  and Android 17 runtime validation remain external gates.

## [0.1.2] - 2026-08-02

### Added

- Dedicated now-playing destination with large artwork fallback, title and filename
  context, seekable elapsed/remaining timeline, transport controls, queue position,
  up-next preview, and one-tap queue/folder/metadata navigation.
- Canonical metadata domain records for provenance, confidence, tag snapshots,
  `Keep`/`Clear`/`Set` patches, revision-or-hash-guarded edit plans, and deterministic
  common-field, candidate, and track-sequencing batch operations.
- `metadata-tags` module using a replaceable jaudiotagger adapter for real local tag
  inspection, copy-on-write staging, SHA-256 guarding, tag reread, and field verification.
- `metadata-online` module with an identified, HTTPS MusicBrainz recording client,
  serialized request-rate gate, secure XML parser, Cover Art Archive references, and
  opt-in AcoustID/Chromaprint lookup contracts without embedded service keys.
- Comprehensive Android UX modernization and metadata maintenance specifications,
  including the guarded pCloud remote-replacement state machine and audit boundaries.

### Changed

- Mini-player now opens the first-class player and displays thin playback progress.
- Queue rows use one compact overflow menu while retaining move-up/down alternatives,
  containing-folder navigation, metadata inspection, and removal.
- Provider inspection uses a grouped adaptive bottom sheet instead of an oversized
  blocking dialog.
- Settings disclose the exact metadata-tool status and the fact that remote file
  replacement remains disabled until conditional upload and readback are implemented.

### Security

- Local metadata edits never modify source bytes in place; failed candidates are
  removed and intended fields must pass reread verification.
- MusicBrainz XML parsing rejects document types and external entities, and online
  matching remains explicit, rate-limited, provenance-preserving, and non-mutating.
- Added jaudiotagger's LGPL 2.1-or-later notice and complete license text to the
  repository and APK asset set.

### Testing

- Added metadata plan, sequencing, revision/hash guard, real WAV staged-edit,
  MusicBrainz query/parser, rate-gate, and dedicated now-playing Compose tests.

### Known limitations

- The metadata editor UI, Android Chromaprint implementation, artwork writes, and
  expected-revision pCloud replacement are specified but intentionally not enabled.
- Live pCloud account validation, production signing, physical-device accessibility,
  and Android 17 runtime validation remain external release gates.

## [0.1.1] - 2026-08-02

### Fixed

- Manual release dispatch now checks out, validates, rebuilds, attests, and publishes
  the explicitly requested immutable tag rather than operating on the workflow branch.
- GitHub release publication receives the release tag explicitly, fixing the failed
  final publication step seen in the first `v0.1.0` rebuild attempt.

### Security

- Pinned every third-party GitHub Action to a reviewed immutable commit SHA while
  preserving Dependabot-managed version comments.
- Added a committed SHA-256 for the Gradle Wrapper JAR and made wrapper integrity a
  doctor, CI, and release-metadata gate.

### Testing

- Release validation now rejects floating GitHub Action references, missing release
  manifests, malformed wrapper checksums, and wrapper byte drift.
- Release jobs print and verify the exact tag-to-commit target before building.

### Known limitations

- This patch changes release engineering only; the installable APK remains the
  folder-first `0.1.0` product behavior with version metadata advanced to `0.1.1`.

## [0.1.0] - 2026-08-02

### Added

- Adaptive Material 3 Android application with compact bottom navigation and an
  expanded navigation rail/list-detail layout.
- Folder-first library browser with stable-ID breadcrumbs, deterministic sorting,
  refresh/loading/error/empty states, and raw metadata/identity inspection.
- Play, replace, play-next, append, direct-folder, and recursive-subtree queue
  operations with cancellation, partial-result reporting, duplicate collapse,
  move/remove/select/clear controls, and containing-folder navigation.
- Media3 background playback, mini-player, now-playing controls, seeking, system
  media integration, stable media IDs, just-in-time stream resolution, and one
  bounded link refresh for eligible HTTP 401/403 expiry responses.
- Durable DataStore queue/progress snapshots, completion policy, and smart rewind.
- Official pCloud Android OAuth flow with user-supplied client ID, documented US/EU
  API-host validation, encrypted Android Keystore token storage, and disconnect.
- Deterministic built-in demo library with locally generated PCM/WAV media so the
  complete browse/queue/playback experience is useful and testable without an
  account, credentials, network, or private fixtures.
- Dynamic system color plus a custom badger/cloud project identity.
- In-app privacy, version, license, and dependency-notice summary.
- Native Linux `0.2.0` parity specification covering shared Kotlin contracts,
  Compose Desktop, mpv, SQLite, Secret Service/KWallet, MPRIS, XDG, and packaging.
- Tag-driven GitHub release workflow with checksums, release evidence, artifact
  attestation, and explicit signing/live-provider validation status.
- Repository health files including contributing/security/conduct policies,
  CODEOWNERS, Dependabot, pull-request template, citation metadata, and issue routing.

### Changed

- Upgraded the pinned build image to Eclipse Temurin JDK 21.
- Compiled against Android API 37 while deliberately targeting stable API 36 until
  the protected Android 17 compatibility matrix is complete.
- Upgraded to current stable Compose, AndroidX, DataStore, coroutines, Media3, and
  pCloud SDK dependencies selected for this release.
- Made Robolectric's Android 16 runtime an explicit checksum-verified offline test
  fixture instead of an implicit network side effect.
- Refined the release roadmap: `0.2.0` is exclusively the native Linux parity line;
  offline/long-form and metadata maintenance move to later minor releases.

### Security

- OAuth tokens are encrypted with Android Keystore AES-GCM and excluded from backup.
- Passwords are never accepted by the native pCloud path.
- Signed stream URLs are resolved immediately before playback and never persisted.
- Only documented `api.pcloud.com` and `eapi.pcloud.com` hosts are accepted.
- Cleartext traffic, app-data backup, analytics, and a mandatory project backend are
  disabled or absent.

### Testing

- Added queue reducer, recursive traversal, cancellation/partial-result, identity,
  progress, smart-rewind, pCloud-session, demo-source, WAV, DataStore round-trip,
  and Robolectric Compose navigation/rendering tests.
- Android lint passes with zero errors and zero warnings; deliberate target/Kotlin
  policy notices remain informational.
- The Docker-backed release gate validates SemVer/changelog/license agreement,
  specification traceability, all module tests, lint, and APK assembly.

### Known limitations

- Public CI validates the deterministic demo source and provider contracts, but live
  pCloud OAuth, account-region, large-folder, codec, and expiring-link behavior still
  require the documented maintainer sandbox checklist because no credentials are
  embedded or available in public automation.
- The attached APK is an installable debug-signed demonstration build. Production
  signing keys remain an external maintainer boundary.
- Full localization extraction, physical-device TalkBack review, Android 17 runtime
  validation, offline pinning, saved roots, Android Auto, and metadata mutation are
  tracked as explicit follow-up gates rather than silently claimed complete.

## [0.0.1] - 2026-08-02

### Added

- Specification-first product, architecture, UX, testing, build, and release contracts.
- Docker-pinned Android SDK and Gradle build with checksum-verified toolchain inputs.
- Source-neutral folder, track, sorting, queue, inspection, and stream-resolution contracts.
- Native pCloud Java SDK adapter and WebDAV endpoint model.
- Media3 background playback service bootstrap.
- GitHub Actions verification for specifications, tests, lint, and debug APK assembly.
- Reproducible build evidence and Linux client architecture.

### Changed

- Adopted Semantic Versioning with `VERSION` as the canonical version source.
- Licensed original project code under MIT; dependencies retain their own licenses.

### Known limitations

- This release is an architectural bootstrap, not yet an end-user pCloud player.
- Live pCloud OAuth, folder UI, persisted queue/progress, and production playback flows
  are intentionally scheduled for `0.1.0`.

[Unreleased]: https://github.com/fkr-0/properpcloud/compare/v0.6.0...HEAD
[0.6.0]: https://github.com/fkr-0/properpcloud/compare/v0.5.5...v0.6.0
[0.5.5]: https://github.com/fkr-0/properpcloud/compare/v0.5.4...v0.5.5
[0.5.4]: https://github.com/fkr-0/properpcloud/compare/v0.5.3...v0.5.4
[0.5.3]: https://github.com/fkr-0/properpcloud/compare/v0.5.2...v0.5.3
[0.5.2]: https://github.com/fkr-0/properpcloud/compare/v0.5.1...v0.5.2
[0.5.1]: https://github.com/fkr-0/properpcloud/compare/v0.5.0...v0.5.1
[0.5.0]: https://github.com/fkr-0/properpcloud/compare/v0.4.2-rc.2...v0.5.0
[0.4.2-rc.2]: https://github.com/fkr-0/properpcloud/compare/v0.4.2-rc.1...v0.4.2-rc.2
[0.4.2-rc.1]: https://github.com/fkr-0/properpcloud/compare/v0.4.1-rc.5...v0.4.2-rc.1
[0.4.1-rc.5]: https://github.com/fkr-0/properpcloud/compare/v0.4.1-rc.4...v0.4.1-rc.5
[0.4.1-rc.4]: https://github.com/fkr-0/properpcloud/compare/v0.4.1-rc.3...v0.4.1-rc.4
[0.4.1-rc.3]: https://github.com/fkr-0/properpcloud/compare/v0.4.1-rc.2...v0.4.1-rc.3
[0.4.1-rc.2]: https://github.com/fkr-0/properpcloud/compare/v0.4.0-rc.1...v0.4.1-rc.2
[0.4.0-rc.1]: https://github.com/fkr-0/properpcloud/compare/v0.3.2...v0.4.0-rc.1
[0.3.5]: https://github.com/fkr-0/properpcloud/commit/d3f42dba2296e1ddbee5fa711f4f633d840c14d8
[0.3.4]: https://github.com/fkr-0/properpcloud/commit/71c7c199b312b4a2b40b0f85fe1fb77b51c5c96a
[0.3.3]: https://github.com/fkr-0/properpcloud/commit/3e5ebe4adea6d54b4f832bc726d867f81bd661b3
[0.3.2]: https://github.com/fkr-0/properpcloud/compare/v0.3.1...v0.3.2
[0.3.1]: https://github.com/fkr-0/properpcloud/compare/v0.3.0...v0.3.1
[0.3.0]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.11...v0.3.0
[0.2.0-rc.11]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.10...v0.2.0-rc.11
[0.2.0-rc.10]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.8...v0.2.0-rc.10
[0.2.0-rc.9]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.8...f3138e0d102514ec7edfa403639729bf02a4c8aa
[0.2.0-rc.8]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.7...v0.2.0-rc.8
[0.2.0-rc.7]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.6...v0.2.0-rc.7
[0.2.0-rc.6]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.5...v0.2.0-rc.6
[0.2.0-rc.5]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.4...v0.2.0-rc.5
[0.2.0-rc.4]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.2...v0.2.0-rc.4
[0.2.0-rc.3]: https://github.com/fkr-0/properpcloud/commit/638ac07e69ccfa59a16e0f6df5e1862a0eb6beb2
[0.2.0-rc.2]: https://github.com/fkr-0/properpcloud/compare/v0.2.0-rc.1...v0.2.0-rc.2
[0.2.0-rc.1]: https://github.com/fkr-0/properpcloud/compare/v0.1.10...v0.2.0-rc.1
[0.1.10]: https://github.com/fkr-0/properpcloud/compare/v0.1.9...v0.1.10
[0.1.9]: https://github.com/fkr-0/properpcloud/compare/v0.1.8...v0.1.9
[0.1.8]: https://github.com/fkr-0/properpcloud/compare/v0.1.7...v0.1.8
[0.1.7]: https://github.com/fkr-0/properpcloud/compare/v0.1.6...v0.1.7
[0.1.6]: https://github.com/fkr-0/properpcloud/compare/v0.1.5...v0.1.6
[0.1.5]: https://github.com/fkr-0/properpcloud/compare/v0.1.4...v0.1.5
[0.1.4]: https://github.com/fkr-0/properpcloud/compare/v0.1.3...v0.1.4
[0.1.3]: https://github.com/fkr-0/properpcloud/compare/v0.1.2...v0.1.3
[0.1.2]: https://github.com/fkr-0/properpcloud/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/fkr-0/properpcloud/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/fkr-0/properpcloud/compare/v0.0.1...v0.1.0
[0.0.1]: https://github.com/fkr-0/properpcloud/releases/tag/v0.0.1
