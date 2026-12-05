# 0.4.1 C — Folder queue qualification

## Identity and scope

- OCP: PROPERPCLOUD-PROPERPCLOUD-041-FOLDER-QUEUE-FINAL-20261205-20261205-DE4C39
- Dispatch: 702e85151c204c06a459aa3073fd2092; generation 0.
- Base: 77aab8725d0d034a462cffe80593b51ca44eab56.
- Isolated managed worktree: /home/user/.ws-bridge/worktrees/properpcloud-e279a558.
- Packet: 957fe54f-e9c4-4547-a301-a6587bbc3204.
- Scope: shared queue planning, Android ViewModel and Linux controller commands, their tests, queue spec hunks. No live credentials, pushes, tags, stable version changes or edits to other lanes' UI files.

## Contract

Both command adapters resolve candidates via FolderQueueAssembler then apply FolderQueuePlan against the preexisting queue. Default recursion traverses each folder's playable direct children then visits descendants breadth-first; FolderQueueBuilder sorts direct tracks under the selected track sort policy with natural filename tie-breaking, and folders in natural order. Ordering is identical for Play and Enqueue with the same source snapshot and selected sort policy; cross-client sort preferences can differ. The root need not contain any direct audio. Nonrecursive explicitly resolves only the direct tracks.

Identity is (sourceId, nodeId), not display name or transient stream URL. First discovery wins within a scan. Existing stable-ID collapse semantics mean append skips IDs already queued and preserves the existing prefix, even if it already contains duplicate entries. For a disjoint seed, appended suffix equals the full replacement sequence; for an overlapping seed, it equals that sequence filtered by existing stable IDs. Append into an empty queue selects index zero without autoplay; a nonempty queue keeps its current index. Play replaces only after successful discovery and selects the first entry; the preexisting Android audiobook resume policy can select a saved chapter and position. Linux play resolves the current track at position zero; append does not issue a replacement mpv load. Android passes the existing stable item's position and playing/paused intent when setting the Media3 timeline. This preserves logical progress, not a guarantee of gapless buffering or uninterrupted audio.

The generic listing API supplies a complete per-folder List, not pages. Traversal has one in-flight listing and a cap of 10,000 visited folders; repeated folder IDs terminate cycles. Source adapters are responsible for exhausting native pagination if introduced; live account pagination was not qualified. Unsupported non-audio entries are filtered. A missing/unreadable child, listing exception, foreign source identity, or folder-limit overflow makes the result partial. Omission diagnostics contain exception class rather than raw provider messages. Partial or empty plans return the same queue object, generation unchanged; no implicit partial acceptance, including when some playable candidates were found. CancellationException propagates even on the last listing. Both controllers reject superseded requests, changed queue/tab/source snapshots; Android additionally checks queue mutation revision. Linux serializes folder commit and queue update with its playback collector, and cancels outstanding scans on close. This does not claim global serialization of every unrelated desktop state mutation or every possible adversarial race.

## Executable evidence, 2026-12-05 UTC

Run from the worktree using the pinned Docker build image; the cache path is host-specific and may be omitted on an independently provisioned checkout.

    PROPERPCLOUD_GRADLE_CACHE=/home/user/code/properpcloud/.cache/gradle bash scripts/docker-run.sh :core-model:test --tests dev.fkr.properpcloud.core.model.QueueModelTest :desktop-app:test --tests dev.fkr.properpcloud.desktop.DesktopFolderQueueTest :app:testDebugUnitTest --tests dev.fkr.properpcloud.app.ui.MainViewModelTest --offline --no-configuration-cache

Robolectric runtime was verified by scripts/fetch-robolectric-runtime.sh. Result: BUILD SUCCESSFUL in 33s, exit 0. Core suite was already up-to-date from a separate successful 18s Docker execution; 33 tests total, zero failures, errors or skips.

| Suite | Tests | XML receipt (SHA-256) |
| --- | ---: | --- |
| core-model/build/test-results/test/TEST-dev.fkr.properpcloud.core.model.QueueModelTest.xml | 18 | 73f50ae446366f7fd9dc85eb0172a17e9c37019e92b9bc2ae79293c8d65da544 |
| desktop-app/build/test-results/test/TEST-dev.fkr.properpcloud.desktop.DesktopFolderQueueTest.xml | 1 | 5d8e6fca6828a71fbff7e1867cd25f2ca06995be057e26351601ad94ade828c5 |
| app/build/test-results/testDebugUnitTest/TEST-dev.fkr.properpcloud.app.ui.MainViewModelTest.xml | 14 | 4d8d164126b9df6a4f7b5a13e7afc8be9cdef936627fb4106cb5013705a32c7a |

Core positive and falsifying negative: folderPlanParityWithSeededQueueAndDirectOnly constructs root without direct media, mixed child and grandchild, expected 2.mp3, 10.mp3, 1.mp3, seed index 1 and exact append suffix. Direct-only at root is no-op, direct-only at mixed child excludes grandchild. partialAndEmptyScanCannotReplaceOrAppend checks identity/generation preservation even with a nonempty partial scan. providerCancellationIsNotAnOmissionEvenAtLastFolder and traversalLimitAndCyclesAreBounded exercise cancellation and bounds.

Android production command adapter: folderCommandsResolveSameDescendantsAndPreserveActivePlaybackOnAppend invokes MainViewModel.enqueueFolder with the generated local audiobook tree, seeded current item and playing position 1234 ms. Asserts direct-only no-op, exact append suffix and replacement order, active selection/position/play intent, failed and cancelled scans preserve queue, and generated WAV RIFF bytes. The playback connection is a fake; no real Android device or Media3 decoder claim.

Linux production command adapter: folderCommandsResolveSameDescendantsAndRejectIncompleteOrStaleScan invokes DesktopController.enqueueFolder against DesktopDemoAudioSource, seeded queue, direct-only no-op, exact append suffix and replacement sequence, partial child failure, stale scan after manual enqueue, generated WAV RIFF bytes and actual Unix IPC loadfile command. The mpv IPC peer is deterministic fake, not a decoder.

Separate real decoder/persistence receipt:

    PROPERPCLOUD_GRADLE_CACHE=/home/user/code/properpcloud/.cache/gradle bash scripts/docker-run.sh :desktop-app:createDistributable --offline --no-configuration-cache
    desktop-app/build/compose/binaries/main/app/properpcloud/bin/properpcloud --smoke

Docker packaging BUILD SUCCESSFUL in 15s; host command exit 0: properpcloud desktop smoke: OK (3 tracks, filename search, mpv IPC, SQLite reopen, queue/progress/history/filter restore). Existing smoke exercises actual generated WAV playback with host mpv and null audio output, but uses direct Numbered tracks folder; it is not proof of recursive GUI playback or a physical sound device.

Specification check: make spec exit 0; 165 Python tests OK; 14 documents, 21 requirements, 22 use cases validated. Gradle emitted existing deprecation/compiler warnings; no test failures. Test outputs are ignored build artifacts; commands and source tests are durable.

## Integration / remaining verification

Lane C's core and both controller adapters are implemented and tested. Release-wide GUI acceptance is not yet asserted. At the base snapshot Android primary calls already pass recursive=true. DesktopUi.kt keyboard primary play and folder header at original lines 209 and 864 explicitly pass recursive=false; A/B must set these to recursive=true, retaining an explicitly labelled direct-only option if desired. Optional direct-only APPEND is supported by both controllers but long-press/context menu presentation is not implemented here. Coordination note b8f0a7b1-42af-4887-ba36-e069063b2d91 in release-041-integration records exact handoff. No acknowledgement or integration merge has been observed. Proposed reviewed merge order: C first, then A/B UI/navigation, resolving overlapping controller hunks by retaining C's plan and stale checks. After merge rerun the three suites and UI-level primary action tests; run real local recursive playback smoke if feasible. Live provider and actual Android device playback remain unqualified.

Proposed shared changelog entry for release integrator: "Use one recursive folder queue plan for Play and Enqueue across Android and Linux; preserve the active queue and progress on append and reject empty, incomplete, cancelled or stale scans." Shared CHANGELOG is intentionally untouched by C pending integration ownership.
