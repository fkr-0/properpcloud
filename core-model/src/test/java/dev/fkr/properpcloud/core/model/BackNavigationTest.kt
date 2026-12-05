package dev.fkr.properpcloud.core.model

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class BackNavigationTest {
    private val root = BackContext("library", "source/tab", trueRoot = true)
    private fun start() = BackNavigation(root)

    @Test fun firstBackNeverExitsAndSecondWithinWindowDoes() {
        val first = start().back(100)
        assertEquals(BackAction.WarnExit, first.action)
        assertEquals(BackAction.Exit, first.state.back(2099).action)
        assertEquals(BackAction.WarnExit, first.state.back(2100).action)
        assertEquals(BackAction.WarnExit, first.state.back(99).action)
    }

    @Test fun overlayAndSearchPrecedeScreenHistoryAndParent() {
        val library = root.copy(hasParent = true, trueRoot = false)
        val player = library.copy(screen = "player", overlay = true, search = true)
        val entered = BackNavigation(library).observe(player)
        val overlay = entered.back(0)
        assertEquals(BackAction.DismissOverlay, overlay.action)
        val search = overlay.state.observe(player.copy(overlay = false)).back(1)
        assertEquals(BackAction.CloseSearch, search.action)
        val screen = search.state.observe(player.copy(overlay = false, search = false)).back(2)
        assertEquals(BackAction.ReturnTo("library"), screen.action)
        assertEquals(BackAction.Parent, screen.state.observe(library).back(3).action)
    }

    @Test fun deepFoldersNeverArmExitAndEachBackRequestsOneParent() {
        val deep = root.copy(hasParent = true, trueRoot = false)
        var state = BackNavigation(deep)
        repeat(3) {
            val result = state.back(it.toLong())
            assertEquals(BackAction.Parent, result.action)
            state = result.state
        }
        assertEquals(BackAction.WarnExit, state.observe(root).back(4).action)
    }

    @Test fun screenStackPopsWithoutCreatingReverseHistory() {
        val player = root.copy(screen = "player", trueRoot = false)
        val settings = root.copy(screen = "settings", trueRoot = false)
        val state = start().observe(player).observe(settings)
        val first = state.back(0)
        assertEquals(BackAction.ReturnTo("player"), first.action)
        val second = first.state.observe(player).back(1)
        assertEquals(BackAction.ReturnTo("library"), second.action)
        assertEquals(BackAction.WarnExit, second.state.observe(root).back(2).action)
    }

    @Test fun interactionRestorationAndScopeChangesDisarm() {
        val armed = start().back(10).state
        assertEquals(BackAction.WarnExit, armed.interacted().back(11).action)
        assertEquals(BackAction.WarnExit, BackNavigation(root, armed.history).back(11).action)
        val switched = root.copy(scope = "different/root")
        assertEquals(BackAction.WarnExit, armed.observe(switched).back(11).action)
        val history = start().observe(root.copy(screen = "settings", trueRoot = false))
        assertEquals(emptyList<String>(), history.observe(switched).history)
    }

    @Test fun restoredSecondaryScreenFallsBackToLibraryBeforeFolderBack() {
        val secondary = root.copy(screen = "settings", trueRoot = false, fallbackScreen = "library")
        val restored = BackNavigation(secondary).back(0)
        assertEquals(BackAction.ReturnTo("library"), restored.action)
        assertEquals(BackAction.WarnExit, restored.state.observe(root).back(1).action)
    }

    @Test fun loadingAndLocationChangesPreventStaleExit() {
        val armed = start().back(10).state
        assertEquals(BackAction.Stay, armed.observe(root.copy(transitionPending = true)).back(11).action)
        assertEquals(BackAction.WarnExit, armed.observe(root.copy(location = "another-root")).back(11).action)
        val pending = root.copy(hasParent = true, trueRoot = false, transitionPending = true)
        assertEquals(BackAction.Stay, BackNavigation(pending).back(12).action)
    }

    private val sourceId = SourceId("example")
    private fun folder(id: String, parent: String?) = AudioFolder(sourceId, NodeId(id), parent?.let(::NodeId), id)
    private fun source(vararg folders: AudioFolder): AudioSource = object : AudioSource {
        override val id = sourceId
        override val root = folders.first()
        override suspend fun list(folderId: NodeId): List<MediaNode> = error("not used")
        override suspend fun load(nodeId: NodeId): MediaNode = folders.single { it.id == nodeId }
        override suspend fun resolveStream(trackId: NodeId): StreamHandle = error("not used")
        override suspend fun inspect(nodeId: NodeId): NodeInspection = error("not used")
    }

    @Test fun restoredDeepFolderUsesActualParentsAndStopsAtTabRoot() = runTest {
        val providerRoot = folder("root", null)
        val tab = folder("tab", "root")
        val nested = folder("nested", "tab")
        val deep = folder("deep", "nested")
        val source = source(providerRoot, tab, nested, deep)
        assertEquals(listOf(tab, nested, deep), source.resolveBackBreadcrumbs(deep, tab.id))
        assertEquals(listOf(providerRoot, tab, nested, deep), source.resolveBackBreadcrumbs(deep))
        assertEquals(listOf(tab), source.resolveBackBreadcrumbs(tab, tab.id))
        assertEquals(listOf(providerRoot), source.resolveBackBreadcrumbs(providerRoot, tab.id))
    }

    @Test fun brokenOrCyclicAncestryNeverBecomesRoot() = runTest {
        val providerRoot = folder("root", null)
        val orphan = folder("orphan", null)
        val cycle = folder("cycle", "cycle")
        val source = source(providerRoot, orphan, cycle)
        for (invalid in listOf(orphan, cycle)) {
            val result = runCatching { source.resolveBackBreadcrumbs(invalid) }
            assertEquals(true, result.isFailure)
        }
    }

    @Test fun unknownRootCannotArmOrExit() {
        val loading = root.copy(trueRoot = false)
        val armed = start().back(10).state
        assertEquals(BackAction.Stay, armed.observe(loading).back(11).action)
        assertEquals(BackAction.WarnExit, armed.observe(loading).observe(root).back(12).action)
    }
}
