package dev.fkr.properpcloud.app.ui

import dev.fkr.properpcloud.app.data.SourceKind
import dev.fkr.properpcloud.core.model.AudioFolder
import dev.fkr.properpcloud.core.model.BackRootProof
import dev.fkr.properpcloud.core.model.AudioTabDefaults
import dev.fkr.properpcloud.core.model.BackAction
import dev.fkr.properpcloud.core.model.NodeId
import dev.fkr.properpcloud.core.model.SourceId
import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidBackNavigationTest {
    private val source = SourceId("server")
    private val root = AudioFolder(source, NodeId("root"), null, "Root")
    private val child = AudioFolder(source, NodeId("child"), root.id, "Child")
    private val base = AppUiState(sourceKind = SourceKind.SERVER, loading = false,
        currentFolder = root, breadcrumbs = listOf(root),
        verifiedBackRoot = BackRootProof.from(root, AudioTabDefaults.collection().active.definition))

    @Test fun verifiedTabRootWithProviderParentAndStaleProof() {
        val nav = AndroidBackNavigation()
        val atTab = base.copy(currentFolder = child, breadcrumbs = listOf(child),
            verifiedBackRoot = BackRootProof.from(child, base.audioTabs.active.definition))
        assertEquals(BackAction.WarnExit, nav.back(atTab, 0))
        assertEquals(BackAction.Stay, nav.back(atTab.copy(verifiedBackRoot = null), 1))
        assertEquals(BackAction.WarnExit, nav.back(atTab, 2))
        assertEquals(BackAction.Exit, nav.back(atTab, 3))
    }

    @Test fun previousScreenThenParentThenRootWarning() {
        val nav = AndroidBackNavigation()
        val deep = base.copy(currentFolder = child, breadcrumbs = listOf(root, child))
        val player = deep.copy(destination = AppDestination.PLAYER)
        nav.observe(deep)
        nav.observe(player)
        assertEquals(BackAction.ReturnTo(AppDestination.LIBRARY), nav.back(player, 0))
        assertEquals(BackAction.Parent, nav.back(deep, 1))
        assertEquals(BackAction.WarnExit, nav.back(base, 2))
        assertEquals(BackAction.Exit, nav.back(base, 3))
    }

    @Test fun truncatedRestoreCannotExit() {
        val nav = AndroidBackNavigation()
        val incomplete = base.copy(currentFolder = child, breadcrumbs = listOf(child))
        assertEquals(BackAction.Stay, nav.back(incomplete, 0))
        assertEquals(BackAction.Stay, nav.back(incomplete, 1))
    }

    @Test fun nonBackPointerDisarmsButBackPointerDoesNot() {
        val nav = AndroidBackNavigation()
        assertEquals(BackAction.WarnExit, nav.back(base, 0))
        nav.pointerDown(1, 1)
        assertEquals(BackAction.WarnExit, nav.back(base, 2))
        nav.markBackPointer(2, 3)
        nav.pointerDown(2, 3)
        assertEquals(BackAction.Exit, nav.back(base, 4))
    }
}
