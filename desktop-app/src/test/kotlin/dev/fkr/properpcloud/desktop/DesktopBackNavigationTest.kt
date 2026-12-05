package dev.fkr.properpcloud.desktop

import dev.fkr.properpcloud.core.model.AudioFolder
import dev.fkr.properpcloud.core.model.BackRootProof
import dev.fkr.properpcloud.core.model.AudioTabDefaults
import dev.fkr.properpcloud.core.model.BackAction
import dev.fkr.properpcloud.core.model.NodeId
import dev.fkr.properpcloud.core.model.SourceId
import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopBackNavigationTest {
    private val source = SourceId("demo")
    private val root = AudioFolder(source, NodeId("root"), null, "Root")
    private val child = AudioFolder(source, NodeId("child"), root.id, "Child")
    private val base = DesktopUiState(currentFolder = root, breadcrumbs = listOf(root),
        verifiedBackRoot = BackRootProof.from(root, AudioTabDefaults.collection().active.definition))

    @Test fun verifiedTabRootWithProviderParentAndStaleProof() {
        val nav = DesktopBackNavigation()
        val atTab = base.copy(currentFolder = child, breadcrumbs = listOf(child),
            verifiedBackRoot = BackRootProof.from(child, base.audioTabs.active.definition))
        assertEquals(BackAction.WarnExit, nav.back(atTab, false, 0))
        assertEquals(BackAction.Stay, nav.back(atTab.copy(verifiedBackRoot = null), false, 1))
        assertEquals(BackAction.WarnExit, nav.back(atTab, false, 2))
        assertEquals(BackAction.Exit, nav.back(atTab, false, 3))
    }

    @Test fun modalSearchParentAndRootAreOrdered() {
        val nav = DesktopBackNavigation()
        val deep = base.copy(currentFolder = child, breadcrumbs = listOf(root, child), searchExpanded = true)
        assertEquals(BackAction.DismissOverlay, nav.back(deep, true, 0))
        assertEquals(BackAction.CloseSearch, nav.back(deep, false, 1))
        assertEquals(BackAction.Parent, nav.back(deep.copy(searchExpanded = false), false, 2))
        assertEquals(BackAction.WarnExit, nav.back(base, false, 3))
        assertEquals(BackAction.Exit, nav.back(base, false, 4))
    }

    @Test fun unverifiedSingleBreadcrumbAndBusyRootCannotExit() {
        val nav = DesktopBackNavigation()
        val truncated = base.copy(currentFolder = child, breadcrumbs = listOf(child))
        assertEquals(BackAction.Stay, nav.back(truncated, false, 0))
        assertEquals(BackAction.Stay, nav.back(truncated, false, 1))
        assertEquals(BackAction.WarnExit, nav.back(base, false, 2))
        assertEquals(BackAction.Stay, nav.back(base.copy(busy = true), false, 3))
    }

    @Test fun inlineInspectionCannotFallThroughToRootExit() {
        val nav = DesktopBackNavigation()
        assertEquals(BackAction.WarnExit, nav.back(base, false, 0))
        val inspecting = base.copy(inspection = mapOf("name" to "fixture.wav"))
        assertEquals(BackAction.DismissOverlay, nav.back(inspecting, false, 1))
        assertEquals(BackAction.DismissOverlay, nav.back(inspecting, false, 2))
        assertEquals(BackAction.WarnExit, nav.back(base, false, 3))
        assertEquals(BackAction.Exit, nav.back(base, false, 4))
    }

    @Test fun inlineInspectionPrecedesSearchAndParent() {
        val nav = DesktopBackNavigation()
        val deep = base.copy(currentFolder = child, breadcrumbs = listOf(root, child), searchExpanded = true)
        val inspecting = deep.copy(inspection = mapOf("name" to "fixture.wav"))
        assertEquals(BackAction.DismissOverlay, nav.back(inspecting, false, 0))
        assertEquals(BackAction.CloseSearch, nav.back(deep, false, 1))
        assertEquals(BackAction.Parent, nav.back(deep.copy(searchExpanded = false), false, 2))
    }

    @Test fun lifecycleAndNonBackPointerDisarm() {
        val nav = DesktopBackNavigation()
        assertEquals(BackAction.WarnExit, nav.back(base, false, 0))
        nav.interacted()
        assertEquals(BackAction.WarnExit, nav.back(base, false, 1))
        nav.pointerDown(1, 2)
        assertEquals(BackAction.WarnExit, nav.back(base, false, 3))
        nav.markBackPointer(2, 4)
        nav.pointerDown(2, 4)
        assertEquals(BackAction.Exit, nav.back(base, false, 5))
    }
}
