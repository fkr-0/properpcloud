# 0.4.1 A — Primary queue workspace qualification

## Scope and provenance

- OCP: `PROPERPCLOUD-PROPERPCLOUD-041-QUEUE-UI-FINAL-20261205-20261205-C24FFA`; dispatch `a2494c1a86e640dba06bccdcd444a483`.
- Baseline: `77aab8725d0d034a462cffe80593b51ca44eab56`.
- Worktree: `/home/user/.ws-bridge/worktrees/properpcloud-62f57390`.
- This is component qualification, not an integrated release qualification. No physical device, real pCloud account or full native window was exercised.
- All fixtures are local synthetic media identities; the Linux images are actual Compose/Skiko output from the component, not mockups.

## Layout contract

```text
Compact Android Now Playing        Wide Android Now Playing (>=760dp)
+-------------------------+        +--------------------+--------------------+
| Back / Now playing      |        | Back / Now playing                      |
+-------------------------+        +--------------------+--------------------+
| Player details          |        | Player details     | Queue / count      |
| Artwork + title         |        | Artwork + title    | Current / next     |
| Transport + options     |        | Transport/options  | Clear / playlists  |
| (scrollable)            |        | (scrollable)       | Shuffle / repeat   |
+-------------------------+        |                    | Scrollable rows    |
| Queue / count / actions |        |                    | Drag / row actions |
| Current / next          |        +--------------------+--------------------+
| Scrollable rows         |
+-------------------------+

Host destination (B)               Linux host (B)
+-------------------------+        +-------------------+---------------------+
| Primary Queue           |        | Browser / player  | Persistent queue    |
| Same queue component    |        |                   | Same controller     |
| Persistent navigation   |        |                   | Keyboard + touch    |
+-------------------------+        +-------------------+---------------------+
```

The compact player and queue receive bounded, independent scrolling regions; the wide layout uses side-by-side panes. The 760dp breakpoint and equal weights are local design choices, not a physical-device measurement. A primary queue destination is the host contract, not an additional Open Queue dialog. Preserve the existing library and playback surface rather than redesigning settings or Tag Studio.

## Implementation and ownership

- `app/src/main/java/dev/fkr/properpcloud/app/ui/NowPlayingScreen.kt`: removes the secondary queue action/preview and embeds the full pane; retains player details, transport and audiobook preferences; optional back callback for B.
- `app/src/main/java/dev/fkr/properpcloud/app/ui/PrimaryQueuePane.kt`: controller-command adapter, complete lazy list, current/next semantics, selection, move/remove, drag handle, confirmed clear, saved playlists, shuffle/repeat (music mode), build progress/cancel, partial and playback error states. Positional slots tolerate repeated stable track identities without duplicate lazy keys. Shuffle labels describe queue order rather than promising playback order.
- `desktop-app/src/main/kotlin/dev/fkr/properpcloud/desktop/PrimaryQueuePane.kt`: actual Compose pane extracted from prior desktop host, with current/next, keyboard selection indicators and existing keyboard routing contract, movement, remove, playlist, shuffle/repeat, playback loading/error, and optional confirmed atomic clear. Missing clear authority hides that command; never simulate clear by repeated removals.
- `app/src/test/java/dev/fkr/properpcloud/app/ui/PrimaryQueuePaneTest.kt`, `desktop-app/src/test/kotlin/dev/fkr/properpcloud/desktop/PrimaryQueuePaneTest.kt`: behavior tests use controller-command recorders and reducer-driven state, not independent production queue state.
- `spec/ux.yml`: queue/Now Playing contract only; `CHANGELOG.md`: lane-A Unreleased bullet.

No persistence, source resolution, playback recovery, controller adapters, host navigation or release metadata modified by A. Production controller remains the authority for durable queue state.

## Acceptance receipts — 2026-12-05

| Gate | Result |
| --- | --- |
| Android narrow and wide player direct queue access | PASS |
| Android mutation callbacks, cancel clear negative, repeated-identity long-list scrolling, pending build | PASS |
| Android existing host/player regression tests | PASS (21) |
| Linux native offscreen component render, selection/move/remove and confirm/cancel clear | PASS |
| Linux missing atomic clear callback negative, duplicate identity | PASS |
| Linux existing keyboard state/shortcut tests | PASS (5) |
| Spec validation / Python suite | PASS (14 spec documents, 21 requirements, 22 use cases; 165 Python tests) |
| Host-level direct queue navigation, Linux wide/compact host integration | pending B |
| Atomic Linux clear controller and end-to-end persistence | pending C/integration |
| Physical touch gestures, screen reader and full window visual review | not exercised |

Android XML receipts (5 + 21 tests, zero skips/failures/errors):
- `app/build/test-results/testDebugUnitTest/TEST-dev.fkr.properpcloud.app.ui.PrimaryQueuePaneTest.xml` SHA256 `6680158f1bf41c4b474d1ab9965a125510e67b84e48cbae243eef7878035e215`.
- `app/build/test-results/testDebugUnitTest/TEST-dev.fkr.properpcloud.app.ui.ProperpcloudAppTest.xml` SHA256 `15aba882520868d9537281500957081b7c1bd1811b1be1383389342db2ebf3f5`.

Linux XML receipts (2 + 4 + 1 tests, zero skips/failures/errors):
- `desktop-app/build/test-results/test/TEST-dev.fkr.properpcloud.desktop.PrimaryQueuePaneTest.xml` SHA256 `515c415d805a769ede26376cc5f713f9d0bac92c0419a32f2e6896b306459ae8`.
- `desktop-app/build/test-results/test/TEST-dev.fkr.properpcloud.desktop.DesktopShortcutsTest.xml` SHA256 `151096332249c312d5c83de93320033d8685643b6bf630faff2c33bdfc5c9ed0`.
- `desktop-app/build/test-results/test/TEST-dev.fkr.properpcloud.desktop.DesktopKeyboardStateTest.xml` SHA256 `41c1f18521deef21a130e7f0d5f5bd35bb489492da24039db07fa7960f195c0c`.

XML digests identify the actual observed run; reruns have differing timestamps/host IDs. Logs under ignored `build/queue-041-{android,linux}.log`.

## Reproduction

From an isolated worktree with the existing pinned Android build image and populated Gradle dependency cache:

```bash
make robolectric-runtime
PROPERPCLOUD_GRADLE_CACHE=/home/user/code/properpcloud/.cache/gradle \
  bash scripts/docker-run.sh --offline --no-configuration-cache \
  :app:testDebugUnitTest --tests '*PrimaryQueuePaneTest' --tests '*ProperpcloudAppTest'
make spec
```

Linux native renderer initially failed with `libGL.so.1` missing in the pinned Android image. The successful run used a disposable container with Ubuntu 26.04 GL/X11/font packages installed inside it only. Base image remains `properpcloud/android-build:2026.08` (image SHA256 `0a81fd689f3ef449c549f6dbc9e9727dd5f818b2859fb38a4ed6432d332b5b72`), Gradle 9.9.1. Ubuntu package repository state is not independently pinned; image hashes below identify the observed run, not a promised bit-for-bit future rendering.

```bash
docker run --rm --user 0 --entrypoint bash \
  -e HOST_UID="$(id -u)" -e HOST_GID="$(id -g)" \
  -e PROPERPCLOUD_QUEUE_RENDER=1 -e HOME=/tmp/properpcloud-home \
  -e GRADLE_USER_HOME=/gradle-cache \
  -v "$PWD:/workspace" \
  -v /home/user/code/properpcloud/.cache/gradle:/gradle-cache \
  -w /workspace properpcloud/android-build:2026.08 -c '
    set -e
    apt-get update
    apt-get install -y --no-install-recommends libgl1 libx11-6 libxext6 \
      libxi6 libxrender1 libxtst6 libxrandr2 libfontconfig1 fonts-dejavu-core
    exec setpriv --reuid "$HOST_UID" --regid "$HOST_GID" --clear-groups \
      ./gradlew --offline --no-configuration-cache :desktop-app:test \
      --tests "*PrimaryQueuePaneTest" --tests "*DesktopShortcutsTest" \
      --tests "*DesktopKeyboardStateTest"
  '
```

The native renderer test is opt-in (`PROPERPCLOUD_QUEUE_RENDER=1`), so the default Android-centric build image does not regress; the explicit qualification run must have zero skipped renderer tests. Missing native libraries in an opted-in run fail the test, not silently pass.

## Screens and previews

Generated by `ImageComposeScene` using real desktop queue component:

| Committed artifact | Size | SHA256 |
| --- | --- | --- |
| [Populated](041-queue-ui-desktop-populated.png) | 440 × 720 | `9099b3cefd4d8a8d7e78faa0d30c8f73b73335166bcaec02750dbcc64801e124` |
| [Empty](041-queue-ui-desktop-empty.png) | 440 × 720 | `dd3d68ea3a992f4e737b1ce77ced14f9a70c7ff3e8e97a84ee9d485ff6a604f6` |
| [Compact](041-queue-ui-desktop-compact.png) | 360 × 720 | `26ac90d79f24f4c9822249a655693a3fa5070b3cd24e0752e3c2bf24920496a1` |

Android source includes two actual Compose @Preview configurations (360×420dp and 420×720dp); no Android screenshot is claimed. Linux PNGs were verified as nonempty RGBA files with stated dimensions and semantic render assertions; not manually inspected in a running native window.

## Integration handoff and review gate

Coordination channel `queue-041-integration`: B acknowledged ownership in note 9614, A acknowledged in 9615 and communicated final API in 9616. Proposed reviewed merge order: B core navigation → C atomic clear/controller → A components/spec → B host composition. No host files touched by A.

- Android B: call `PrimaryQueuePane(state, actions, modifier)` from primary Queue destination and the persistent wide host. The component includes playlist save/load; remove redundant legacy queue chrome, not functionality. Pass navigation callback to `NowPlayingScreen(state, actions, onBack)`.
- Linux B: replace legacy private host queue pane with `PrimaryQueuePane(state, controller, selectedIndex, keyboardFocused, onSelected, modifier, onClear)`; preserve keyboard navigation and selection. Pass C's actual atomic clear command, not a stub.
- Integrated review: assert no secondary Open Queue action in primary workspace; browse/playback simultaneous in wide mode; primary destination on compact; queue mutations persist through process restart; no regression to playback recovery. Run both test suites on the merged tree, and verify host layouts at compact and wide bounds. C owns controller and queue construction qualification. Gesture accuracy at variable row heights and extreme compact screen heights remain physical/visual review items; explicit accessible move controls are available.

No push, tag, publication or stable version bump. v0.4.0-rc.1 remains immutable.
