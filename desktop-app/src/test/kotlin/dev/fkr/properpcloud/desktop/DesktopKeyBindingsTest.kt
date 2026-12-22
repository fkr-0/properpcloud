package dev.fkr.properpcloud.desktop

import androidx.compose.ui.input.key.Key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class DesktopKeyBindingsTest {
    private val vim = KeyBindings(KeyPreset.VIM)
    private val library = DesktopFocusTarget.LIBRARY
    private val queue = DesktopFocusTarget.QUEUE

    private fun withStore(content: String? = null, block: (KeyBindingsStore, Path) -> Unit) {
        val root = Files.createTempDirectory("properpcloud-keys-")
        try {
            val file = root.resolve("keybindings.json")
            content?.let { Files.writeString(file, it) }
            block(KeyBindingsStore(file), file)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun `every preset key parses`() {
        KeyPreset.entries.flatMap { it.bindings.values.flatten() }.forEach { assertNotNull(it, parseKeyChord(it)) }
    }

    @Test
    fun `page and edge keys work without the vim preset`() {
        assertEquals(DesktopShortcut.PageSelection(1), resolveDesktopShortcut(Key.PageDown, library))
        assertEquals(DesktopShortcut.PageSelection(-1), resolveDesktopShortcut(Key.PageUp, queue))
        assertEquals(DesktopShortcut.SelectEdge(last = true), resolveDesktopShortcut(Key.MoveEnd, library))
        assertNull(resolveDesktopShortcut(Key.J, library))
    }

    @Test
    fun `vim keys follow the focused pane`() {
        assertEquals(DesktopShortcut.SelectLibrary(1), resolveDesktopShortcut(Key.J, library, bindings = vim))
        assertEquals(DesktopShortcut.SelectQueue(-1), resolveDesktopShortcut(Key.K, queue, bindings = vim))
        assertEquals(DesktopShortcut.PageSelection(1), resolveDesktopShortcut(Key.J, library, shift = true, bindings = vim))
        assertEquals(DesktopShortcut.MoveQueueSelection(1), resolveDesktopShortcut(Key.J, queue, shift = true, bindings = vim))
        assertEquals(DesktopShortcut.ParentFolder, resolveDesktopShortcut(Key.H, library, bindings = vim))
    }

    @Test
    fun `typing keeps letters spaces and arrows in the text field`() {
        listOf(Key.J, Key.Spacebar, Key.DirectionLeft, Key.MoveHome).forEach {
            assertNull(resolveDesktopShortcut(it, library, bindings = vim, typing = true))
        }
        assertEquals(DesktopShortcut.LeaveTextField, resolveDesktopShortcut(Key.Escape, library, typing = true))
        assertEquals(DesktopShortcut.PageSelection(1), resolveDesktopShortcut(Key.PageDown, library, typing = true))
    }

    @Test
    fun `overrides replace preset keys and survive a preset change`() = withStore(
        """{"preset":"vim","bindings":{"parent":["j","Backspace"]}}""",
    ) { store, _ ->
        val loaded = store.load()
        assertEquals(DesktopShortcut.ParentFolder, resolveDesktopShortcut(Key.J, library, bindings = loaded))
        assertNull(loaded.problem)

        val switched = store.selectPreset(KeyPreset.DEFAULT)
        assertEquals(KeyPreset.DEFAULT, switched.preset)
        assertEquals(listOf("j", "Backspace"), store.load().text[KeyAction.PARENT])
    }

    @Test
    fun `preset choice persists from a missing file`() = withStore { store, _ ->
        store.selectPreset(KeyPreset.VIM)
        assertEquals(KeyPreset.VIM, store.load().preset)
    }

    @Test
    fun `an unreadable file is reported and never overwritten`() = withStore("{not json") { store, file ->
        assertNotNull(store.load().problem)
        store.selectPreset(KeyPreset.VIM)
        assertEquals("{not json", Files.readString(file))
    }
}
