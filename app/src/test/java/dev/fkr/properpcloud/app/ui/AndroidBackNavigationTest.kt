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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.view.KeyEvent
import android.view.Window
import dev.fkr.properpcloud.app.BackInteractionWindowCallback
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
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

    @Test fun windowCallbackForwardsKeysAndOnlyNonBackDownDisarmsExit() {
        val nav = AndroidBackNavigation()
        val delivered = mutableListOf<KeyEvent>()
        val delegate = Proxy.newProxyInstance(
            Window.Callback::class.java.classLoader,
            arrayOf(Window.Callback::class.java),
        ) { _, method, args ->
            check(method.name == "dispatchKeyEvent")
            val event = args[0] as KeyEvent
            delivered += event
            event.keyCode != KeyEvent.KEYCODE_BACK
        } as Window.Callback
        val callback = BackInteractionWindowCallback(delegate, nav)
        val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)
        val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_A)
        val back = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)
        assertEquals(BackAction.WarnExit, nav.back(base, 0))
        assertEquals(true, callback.dispatchKeyEvent(down))
        assertEquals(BackAction.WarnExit, nav.back(base, 1))
        assertEquals(true, callback.dispatchKeyEvent(up))
        assertEquals(false, callback.dispatchKeyEvent(back))
        assertEquals(BackAction.Exit, nav.back(base, 2))
        assertEquals(listOf(down, up, back), delivered)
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
