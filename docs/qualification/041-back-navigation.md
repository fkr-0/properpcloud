# 0.4.1 B — deterministic back navigation qualification

- Canonical OCP task: PROPERPCLOUD-PROPERPCLOUD-041-BACK-NAVIGATION-FINAL-20261205-20261205-C0C57B
- Dispatch attempt: 82c91575ff5e4c48a6c0c18c04787ff2
- Base: 77aab8725d0d034a462cffe80593b51ca44eab56; v0.4.0-rc.1 unchanged
- Managed worktree: /home/user/.ws-bridge/worktrees/properpcloud-d06aa1cd
- Status: PARTIAL, blocked on reviewed lane integration; not release acceptance.

## Design

Shared immutable reducer checks overlay, search, screen history, verified folder parent, then root. Pending transitions or unknown roots stay. First true-root back warns exactly 'Pressing back again will exit'; second before 2000 monotonic ms exits. Timeout, interaction, location/scope changes, lifecycle transitions disarm. The root is the verified active navigation boundary; explicit reveal outside a tab may use the actual provider root. Source/node stable IDs determine ancestry; broken/cyclic ancestry is rejected, never treated as root. The resolver is implemented and tested but not yet connected to the C-owned restore paths. Android/desktop adapter currently accepts a single breadcrumb only if actual provider parent is null (Android also accepts disconnected empty source); this intentionally prevents false exit pending active-root identity integration.

Android MainActivity owns non-persistent navigation instance, dispatch key and pause resets, exact Toast warning and finish callback; Compose BackHandler and visible library, players, queue, settings and metadata back use the reducer. Player visible back still needs A's onBack API; host-level predictive and overlay behavior beyond adapter tests unqualified. Linux uses same reducer, status warning, visible Back and Alt+Left release, focus reset; native window close/tray semantics unchanged. Persistent queue/playback actions are not modified; cross-lane playback regression still required. Activity recreation resets transient history, with fallback to library, not restored full screen stack.

## Owner paths and source receipts

- Core commit 252975c749161da3e4ae7d8f95fc980c24b0af85: core-model/src/{main,test}/java/dev/fkr/properpcloud/core/model/BackNavigation*.kt.
- Host commit 95d176d1bf9a3c3be9451cf23906254c9e1267c8: app/src/main/java/dev/fkr/properpcloud/app/MainActivity.kt; app/src/main/java/dev/fkr/properpcloud/app/ui/{ProperpcloudApp,AndroidBackNavigation}.kt; app/src/test/java/dev/fkr/properpcloud/app/ui/AndroidBackNavigationTest.kt; desktop-app/src/main/kotlin/dev/fkr/properpcloud/desktop/{DesktopUi,Main,DesktopBackNavigation}.kt; desktop-app/src/test/kotlin/dev/fkr/properpcloud/desktop/DesktopBackNavigationTest.kt.
- Spec navigation_model only; separate Unreleased changelog entry. No controller or A queue component paths changed. A note 9615 accepts proposed B core -> C -> A -> B host order, subject to review. A final commit 7be6993ebebed9fb3b2f08ed21a8b8f99120c71e observed, A note 9618. C commit ebf0abb6fc5f8d91b7c9991e07f17ae646f84099 observed; C note 9617 explicitly awaiting independent review. No blind integration, no main edits/push/tag.

## Executed qualification

Image observed: sha256:0a81fd689f3ef449c549f6dbc9e9727dd5f818b2859fb38a4ed6432d332b5b72.
Run from isolated worktree, independently for each module:

    export PROPERPCLOUD_GRADLE_CACHE=/home/user/code/properpcloud/.cache/gradle
    bash scripts/docker-run.sh :core-model:test --tests dev.fkr.properpcloud.core.model.BackNavigationTest --offline --configure-on-demand --no-configuration-cache
    bash scripts/docker-run.sh :app:testDebugUnitTest --tests dev.fkr.properpcloud.app.ui.AndroidBackNavigationTest --offline --configure-on-demand --no-configuration-cache
    bash scripts/docker-run.sh :desktop-app:test --tests dev.fkr.properpcloud.desktop.DesktopBackNavigationTest --offline --configure-on-demand --no-configuration-cache

| Test | Result | Receipt |
|---|---|---|
| Shared reducer and actual fixture ancestry | 10/10 | session 7698, exit 0; core-model/build/test-results/test/TEST-dev.fkr.properpcloud.core.model.BackNavigationTest.xml |
| Android adapter | 3/3 | sessions 7747 and 7829 (after queue toolbar change), exit 0; app/build/test-results/testDebugUnitTest/TEST-dev.fkr.properpcloud.app.ui.AndroidBackNavigationTest.xml |
| Desktop adapter | 3/3 | session 7771, exit 0; desktop-app/build/test-results/test/TEST-dev.fkr.properpcloud.desktop.DesktopBackNavigationTest.xml |

Negative assertions: first back never exits; elapsed >=2000 ms, negative clock delta, intervening input, lifecycle, scope or folder changes, loading, truncated restore, cyclic and broken ancestry do not authorize exit. Positive: history pops, search/overlay precede folder, known parent requests one step, true-root second back exits. These are JVM fixtures and adapter tests, not hardware/predictive gesture E2E proof. Existing playback/queue regression and full merged suite not run in G0.

## Remaining gate

See docs/qualification/041-back-navigation-gap-g0-c0c57b.md. Require explicit C controller navigation handoff and review before integrating ancestry; connect A visible player and queue pane, validate root boundary and restored history, inline inspector and overlay behavior, then run actual controller/host regression. No satisfaction-level COMPLETE claimed. Unique G1 prompt and native delivery status are checkpointed separately.

## G1 update — 2026-12-05

G1 isolated worktree /home/user/.ws-bridge/worktrees/properpcloud-3e608d78; source commit 7387a210e3a289092df1c8f34396052c98e4bf97. New Linux inspector precedence regression reproduced two unsafe fall-throughs on G0; after guard, 5/5 navigation plus 4/4 shortcuts pass in Docker. The host now consumes inline inspector Back pending the real dismissal action; it cannot yet dismiss that inspector. No controller writes or A/C merges; explicit C handoff requested in note 9619, no response observed. This is a fail-closed partial checkpoint, not a release candidate. See [G1 gap](041-back-navigation-gap-g1-c0c57b.md) for hashes, command, exact unresolved fact and G2 acceptance.

## G2 — integrated implementation and qualification (2026-12-05)

Canonical task `PROPERPCLOUD-041-BACK-NAVIGATION-G2-C0C57B`, attempt `4d77b7aff1da4c11ada50743d2e9c05f`; generation 2, remaining 8. Isolated managed worktree `/home/user/.ws-bridge/worktrees/properpcloud-6069b15b`. Integrated local baseline `d3ead93d778e8ca746c37cb2d35524ff7bf917c9` already contains B core, C and A in that order over CI repair 4a8180b. Preserved G0/G1 source and qualification via checked three-way application of the exact 252975c..7a09adc4994a9e9bd4a71ebcd665b25a5b6db8e1 host/docs diff; no reset of main. v0.4.0-rc.1 remains 56684494087eff8a6307829d617a36bdf77733d3.

### Handoff / ownership

C notes 9610/9617 permit reviewed overlap; G1 request 9619 did not itself receive a direct C reply. Integrator notes 9622/9623 explicitly confirm owner-directed C navigation/clear handoff and release of its main claims. G2 independently reviewed the exact C diff and checked the three test XMLs against C's report (18+14+1 tests). Review packet 957fe54f-e9c4-4547-a301-a6587bbc3204 approved/completed, review lease 940da94f-b95e-453f-bae7-b45de08c8d71, actual receipt at 2026-12-05T01:03:06.177Z. Verified C XML SHA256s: 73f50ae446366f7fd9dc85eb0172a17e9c37019e92b9bc2ae79293c8d65da544, 4d8d164126b9df6a4f7b5a13e7afc8be9cdef936627fb4106cb5013705a32c7a, 5d8e6fca6828a71fbff7e1867cd25f2ca06995be057e26351601ad94ade828c5. Claims efed463b-d492-4358-8c7b-aa43b250c20e (host, tests, docs, navigation spec, changelog), d7b52e31-b4de-44fc-8e1b-2f6d10048b8e (controller navigation/clear/state + tests), 06986d47-4232-411a-abbb-694f1002e571 (core BackNavigation.kt), bcab2384-eb35-4b0a-820b-e220d890ded0 (accessibility gate test). No edits to A component implementation or C folder planning. Exact paths are in the guarded commit, including the inherited B host set, MainViewModel/AppUiState/DesktopController, MainViewModelTest/DesktopFolderQueueTest/ProperpcloudAppTest, tests/test_current_host_gate_contracts.py and this report. Main, tag, remote and stable version untouched.

### Implemented

- Both controllers resolve actual source ancestry, including active pCloud tab boundary, at navigation/reveal and restore paths; only a published BackRootProof matching source/root/tab definition authorizes root exit. Unknown/failed chains clear proof. Explicit reveal outside the tab uses actual provider ancestry per the G0 resolver contract; stale restore candidate outside the tab falls back to tab root.
- Android player toolbar passes the same reducer callback as BackHandler; explicit Queue destination hosts A PrimaryQueuePane, without duplicate playlist controls. Linux host uses A PrimaryQueuePane with C-reviewed atomic clear: cancel pending scan, commit empty queue generation once under queue mutation lock, serialize playback stop with playback load mutex. Primary desktop Play is recursive. Linux inline inspector Back actually clears controller state; request generation fences late inspection results. Native window-close/tray behavior unchanged.
- Source gate for accessibility retargeted to actual A component, retaining semantic selected/current state checks. No change to account authorization or playback recovery policy. Exact warning and 2000 ms interval unchanged.

### Reproducible evidence

Set `PROPERPCLOUD_GRADLE_CACHE=/home/user/code/properpcloud/.cache/gradle`. Run from worktree: `make robolectric-runtime` (existing main cache jar copied into isolated .cache/robolectric and checksum verified). Pinned image as above.

    bash scripts/docker-run.sh :core-model:test --tests '*BackNavigationTest' --tests '*QueueModelTest' :app:testDebugUnitTest --tests '*MainViewModelTest' --tests '*ProperpcloudAppTest' --tests '*AndroidBackNavigationTest' --tests '*PrimaryQueuePaneTest' :desktop-app:test --tests '*DesktopFolderQueueTest' --tests '*DesktopBackNavigationTest' --tests '*DesktopShortcutsTest' --tests '*DesktopKeyboardStateTest' --tests '*PrimaryQueuePaneTest' --offline --configure-on-demand --no-configuration-cache
    make spec

Falsifying pre-fix test (session 8254, exit 1, two failures; ProperpcloudAppTest XML ec10af30da19cbd9f15e91f7496169dc348985e1a10cfee99961e189126e7c1a): actual player toolbar Back returned Library rather than Settings, queue destination lacked primary-queue-pane. Initial session 8218 was prerequisite failure (missing Robolectric jar), not behavioral evidence. Session 8348 exit 0: both failures fixed, 83 tests pass, two opt-in renderer tests skipped. Session 8363 exit 0: new generated controller fixture checks passed. Session 8404 exit 1: MainViewModelTest real IO publication timing race (expected deep breadcrumbs, still root); bounded wait for verified published folder added, session 8443 exit 0, Android 47/47. Session 8397 spec exit 2: old queue accessibility source location; retargeted to active component, session 8420 exit 0 (167 Python tests, 14 spec docs, 21 requirements, 22 use cases).

| Suite / actual XML receipt | Tests passed | SHA256 |
|---|---:|---|
| core-model BackNavigationTest (8348) | 10 | 80a85432f73bc13f27606dc0530bf481138f01644b38ddd2b284d53639cfbab8 |
| core-model QueueModelTest (8348) | 18 | 9aa0a15e5a61eb2cde9537e262b1394905a7c1b4d16701bbdf57c4aa484d73ed |
| app MainViewModelTest (8443) | 15 | b92fb30e0153062825cf77585061294b47cdf2da38f3febeeeabce55d705a5fc |
| app AndroidBackNavigationTest (8443) | 4 | 6e7e22d06097b7a64b82bd12636858a4ff2bab25c6034d8e18526465274b4508 |
| app ProperpcloudAppTest (8443) | 23 | 1916caf97535444f596fa0200e1ee74a0cf4a1fb4f889e57f65e245117aa3699 |
| app PrimaryQueuePaneTest (8443) | 5 | da5a969df4209a806d415c499eab56afc1ea8876389e410c750b3fa7ad5a484a |
| desktop DesktopBackNavigationTest (8404) | 6 | bb8d8d71c93f9a2483fbdc29086c60284b899e5312b928c94c1db8075348fb9e |
| desktop DesktopShortcutsTest (8404) | 4 | e4a14299c1de556ccc2768a0a23bd53178b7a2cb925a455e3283a0056248d163 |
| desktop DesktopFolderQueueTest (8404) | 1 | b13204b9cc8dc29f1a992880406ad4019f9afcf4a83c5d3fcf795af0cb555e8a |
| desktop DesktopKeyboardStateTest (8404) | 1 | c30cf8e56ae6c85429ff1f85e7a8893ab8b9c8e4e804a214831761ba7f659c1c |

XML paths follow <module>/build/test-results/{test,testDebugUnitTest}/TEST-<fully-qualified-class>.xml. 87 tests passed across the final per-module receipts; renderer status separately qualified below. Android fixture uses real controller/generated source, fake playback service, not hardware. Linux fixture uses real controller and generated WAV and deterministic fake mpv over Unix IPC, not physical decode. Verified actual deep reveal → parent → root → warning/second back, inspector dismissal before search/parent, queue untouched by navigation, atomic clear generation increment; real Compose host visible/dispatcher player Back equality and queue host tag. Adapter tests verify tab root with nonnull provider parent and stale/null proof. These do not prove a persisted pCloud subroot restore through the actual provider/controller or native window modal event dispatch. G2 remains PARTIAL until those exact remaining host/restore gates are demonstrated; see unique G2 gap report. No claim of physical predictive gesture or full native accessibility audit.

Native renderer: session 8455 exited zero but Gradle reported desktop-app:test UP-TO-DATE; NOT evidence. Session 8464 forced :desktop-app:test --rerun with PROPERPCLOUD_QUEUE_RENDER=1 and disposable GL/X11 dependencies (exact Docker command in 041-queue-ui.md, add --rerun and DesktopBackNavigationTest/DesktopFolderQueueTest selectors). Exit 0, actual desktop suite 14/14, zero skipped/errors/failures. XML SHA256 receipts: PrimaryQueuePaneTest 24ed68ccf816b3234e967c7e1fc57bb64ba2384211958cec34fd96d6ca539ab8; DesktopBackNavigationTest 3ed320222e96ef61bab32ccb919a635d7aa6c07916fe32eab41ced71fa1ad53e; DesktopShortcutsTest adc63cc444cef6ca07565f4255b0ee9f5226ee02535f8fb15da05da922ec1dd1; DesktopFolderQueueTest 6054da240efab4533ab0951516717b6c1b577d02dd982e7c89752b833f7b4dc7; DesktopKeyboardStateTest 37573d143e512862556af5250193da2a7c4e8763693cca17161f949efdf8b76a. Total final core 28 + Android 47 + desktop 14 = 89 tests passed; no skips. Native offscreen queue component rendering is not a native host/window modal test.
