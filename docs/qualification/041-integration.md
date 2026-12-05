# 0.4.1 integration checkpoint — 2026-12-05

Status: partial integration; not release acceptance.

Owner-directed integration of completed queue lanes and shared Back policy above both CI repairs. The immutable v0.4.0-rc.1 tag still identifies 475052b8c76e092b39d3ef166568ced387c89ecf. VERSION unchanged until release-wide qualification.

| Source | Exact input commit | Merge |
| --- | --- | --- |
| Flatpak repair baseline | 4a8180b1a9f8c5eb0bc2a6e03d25a5db32ef2fa3 | retained |
| B shared Back reducer / ancestry | 252975c749161da3e4ae7d8f95fc980c24b0af85 | 0f5276e |
| C recursive folder queue plan / controllers | ebf0abb6fc5f8d91b7c9991e07f17ae646f84099 | c79a49e |
| A primary queue components / tests | 7be6993ebebed9fb3b2f08ed21a8b8f99120c71e | d3ead93 |

All merges were conflict-free. Verified each input is an ancestor of d3ead93d778e8ca746c37cb2d35524ff7bf917c9, clean checkout, git diff --check passes. Lane A and C OCP records terminal complete; B host/ancestry integration remains active. Component qualification records retain their original scope, not full-app qualification.

## Fresh merged-tree verification

    make local-check
    make spec
    bash scripts/docker-run.sh --offline --no-configuration-cache --warning-mode none :core-model:test :desktop-app:test :app:testDebugUnitTest --tests '*MainViewModelTest' --tests '*PrimaryQueuePaneTest'

Session 8133 exited 0; Gradle BUILD SUCCESSFUL in 40s, 58 tasks (20 executed, 2 from cache, 36 up-to-date). Host checks 167/167, spec 14 documents / 21 requirements / 22 use cases. XML results: core 85 pass, desktop 62 pass and 2 opt-in native render tests skipped, targeted Android 19 pass. Zero failures/errors. QueueModel 18, BackNavigation 10, DesktopFolderQueueTest 1, Android MainViewModel 14 and PrimaryQueuePane 5 executed successfully. Native render tests were qualified separately in lane A, not rerun here.

## Remaining integration gate

- B/G2 must wire A queue components into both host layouts, unify player Back with shared policy, resolve verified active root and ancestry, dismiss actual inspector, and preserve both CI fixes in Main.kt. C's exact controller commit is integrated; navigation-only controller handoff authorized by integrator. Coordination note 9623 records baseline and ownership.
- Desktop primary Play must become recursive by default, both primary play/enqueue actions must route through C. Wire optional explicit direct-only enqueue with accessible alternative; add atomic desktop Clear and actual host-level tests.
- Run integrated host/adapter tests and real recursive media playback qualification; opt-in native render gate and installed Flatpak smoke remain outstanding. No physical device or live provider claim.
- Root filesystem reported only 2.2 GiB available; avoid large duplicate build outputs until storage recovered. No push, tag or publication in this checkpoint.
