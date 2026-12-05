# G0 exact remaining acceptance gap — C0C57B

Status: BLOCKED on coordinated host/controller integration; not on shared reducer implementation.

Observed: C's queue commit ebf0abb6fc5f8d91b7c9991e07f17ae646f84099 exists; C owns MainViewModel.kt and DesktopController.kt, with no explicit navigation handoff yet. A acknowledged host ownership and new PrimaryQueuePane / NowPlayingScreen(onBack) APIs (notes 9615 and 9616); A final commit 7be6993ebebed9fb3b2f08ed21a8b8f99120c71e verified in git; note 9618. C note 9617 says its packet is awaiting independent review. The handoff/review is still open. Do not write their owned files in parallel.

Smallest falsifiable remaining fact: a restored deep folder with a truncated one-element breadcrumb is currently treated as unknown, not as the actual parent; a non-provider active tab root also needs verified root identity. G0 fails closed, so no accidental exit, but Back can stay rather than navigate upward. Player visible Back remains on legacy callback until A integration. Linux inline inspector dismissal needs controller action. Activity recreation currently resets transient history, not saved history.

Reproduce existing safety and gap negative:

    PROPERPCLOUD_GRADLE_CACHE=/home/user/code/properpcloud/.cache/gradle bash scripts/docker-run.sh :core-model:test --tests dev.fkr.properpcloud.core.model.BackNavigationTest :app:testDebugUnitTest --tests dev.fkr.properpcloud.app.ui.AndroidBackNavigationTest :desktop-app:test --tests dev.fkr.properpcloud.desktop.DesktopBackNavigationTest --offline --configure-on-demand --no-configuration-cache

Existing adapter tests explicitly exercise unresolved root staying and core tests exercise actual parent ancestry. The integration acceptance must add real controller fixture: root R / active tab T / child D / grandchild G, restore G with only [G], press Back -> D, Back -> T, Back -> exact warning, second Back in 1999 ms -> exit; repeat after timeout or intervening action -> warning, not exit; mismatched source / cyclic ancestry -> no exit; repeat player visible and system Back returning to prior screen, queue entries and current position unchanged. Actual controller tests must fail before wiring resolver and pass afterwards. Run existing MainViewModelTest, DesktopFolderQueueTest and A queue component tests as regression. Preserve no-push/no-tag bounds.

Single child prompt: docs/qualification/041-back-navigation-g1-prompt.md. Intended task ID PROPERPCLOUD-041-BACK-NAVIGATION-G1-C0C57B; delivery receipt to be recorded in canonical checkpoint, never inferred from prompt existence.
