# 0.4.1 P1 repairs — 2026-12-05

Baseline: f897400230211ac82ba75f4e2c50c845570d0249 (immutable RC.3 source).

- Android wide library now hosts the complete primary queue; compact uses the primary Queue destination, without the obsolete secondary Open Queue action. Bookmarks remain accessible.
- Desktop clear takes the playback load gate before the queue mutation boundary, invalidates the old request, and stops prior media before releasing the gate. Single-track enqueue reduces under the queue mutation lock; late load success is generation guarded.
- RC.3 release run 47465444715, job 145500954120, and Android CI run 47465444561, job 145500953191, both failed the current candidate changelog comparison assertion. Updated current and historical comparison links; no old tag modified.

## Verification

Isolated Gradle cache session 10338 exited 0, BUILD SUCCESSFUL in 1m42s (56 tasks, 31 executed). Targeted Android: AndroidBackNavigationTest 4, ProperpcloudAppTest 24, PrimaryQueuePaneTest 5. Desktop: DesktopFolderQueueTest 1, DesktopQueueClearConcurrencyTest 1. All 35 passed, no skips/errors/failures. Host checks 168/168 and 14 specification documents, 21 requirements, 22 use cases passed.

The concurrency regression holds the playback gate and uses a fake IPC peer to verify stop ordering, not physical audio output. The initial negative run was blocked before compilation by shared Gradle cache contention; no claim of an executed pre-fix falsification. No physical Android, live pCloud, final G4 integration or installed Flatpak qualification is implied.
