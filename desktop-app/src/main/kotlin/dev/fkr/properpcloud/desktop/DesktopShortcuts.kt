package dev.fkr.properpcloud.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key

enum class DesktopFocusTarget {
    LIBRARY,
    QUEUE,
}

sealed interface DesktopShortcut {
    data object PlayPause : DesktopShortcut
    data object Next : DesktopShortcut
    data object Previous : DesktopShortcut
    data class Seek(val deltaMillis: Long) : DesktopShortcut
    data class AdjustVolume(val delta: Float) : DesktopShortcut
    data object FocusLibrary : DesktopShortcut
    data object FocusQueue : DesktopShortcut
    data object ShowHelp : DesktopShortcut
    data class SelectLibrary(val delta: Int) : DesktopShortcut
    data class OpenLibrary(val operation: LibraryKeyboardOperation) : DesktopShortcut
    data class SelectQueue(val delta: Int) : DesktopShortcut
    data object PlayQueueSelection : DesktopShortcut
    data object RemoveQueueSelection : DesktopShortcut
    data class MoveQueueSelection(val delta: Int) : DesktopShortcut
    data class PageSelection(val direction: Int) : DesktopShortcut
    data class SelectEdge(val last: Boolean) : DesktopShortcut
    data object ParentFolder : DesktopShortcut
    data object LeaveTextField : DesktopShortcut
}

enum class LibraryKeyboardOperation {
    OPEN_OR_PLAY,
    APPEND,
    PLAY_REPLACE,
    INSPECT,
}

fun resolveDesktopShortcut(
    event: KeyEvent,
    focus: DesktopFocusTarget,
    modalOpen: Boolean,
    bindings: KeyBindings,
    typing: Boolean,
): DesktopShortcut? = resolveDesktopShortcut(
    key = event.key,
    focus = focus,
    modalOpen = modalOpen,
    ctrl = event.isCtrlPressed,
    alt = event.isAltPressed,
    shift = event.isShiftPressed,
    bindings = bindings,
    typing = typing,
)

internal fun resolveDesktopShortcut(
    key: Key,
    focus: DesktopFocusTarget,
    modalOpen: Boolean = false,
    ctrl: Boolean = false,
    alt: Boolean = false,
    shift: Boolean = false,
    bindings: KeyBindings = KeyBindings(),
    typing: Boolean = false,
): DesktopShortcut? {
    if (modalOpen) return null
    if (typing) {
        // The text field owns everything that types, edits or moves the caret.
        return when {
            key == Key.Escape -> DesktopShortcut.LeaveTextField
            key == Key.F1 -> DesktopShortcut.ShowHelp
            ctrl && key == Key.L -> DesktopShortcut.FocusLibrary
            ctrl && key == Key.Q -> DesktopShortcut.FocusQueue
            key == Key.Enter || key == Key.PageUp || key == Key.PageDown -> resolveDesktopShortcut(
                key, focus, ctrl = ctrl, alt = alt, shift = shift, bindings = bindings,
            )
            else -> null
        }
    }
    bindings.action(KeyChord(key, ctrl, alt, shift))?.let { return boundShortcut(it, focus) }
    return when {
        key == Key.F1 -> DesktopShortcut.ShowHelp
        ctrl && key == Key.L -> DesktopShortcut.FocusLibrary
        ctrl && key == Key.Q -> DesktopShortcut.FocusQueue
        key == Key.Spacebar -> DesktopShortcut.PlayPause
        ctrl && key == Key.DirectionRight -> DesktopShortcut.Next
        ctrl && key == Key.DirectionLeft -> DesktopShortcut.Previous
        !ctrl && !alt && !shift && key == Key.DirectionRight -> DesktopShortcut.Seek(30_000)
        !ctrl && !alt && !shift && key == Key.DirectionLeft -> DesktopShortcut.Seek(-30_000)
        !ctrl && !alt && !shift && key == Key.DirectionUp -> DesktopShortcut.AdjustVolume(0.05f)
        !ctrl && !alt && !shift && key == Key.DirectionDown -> DesktopShortcut.AdjustVolume(-0.05f)
        focus == DesktopFocusTarget.LIBRARY && ctrl && key == Key.DirectionDown -> DesktopShortcut.SelectLibrary(1)
        focus == DesktopFocusTarget.LIBRARY && ctrl && key == Key.DirectionUp -> DesktopShortcut.SelectLibrary(-1)
        focus == DesktopFocusTarget.LIBRARY && key == Key.Enter && alt ->
            DesktopShortcut.OpenLibrary(LibraryKeyboardOperation.INSPECT)
        focus == DesktopFocusTarget.LIBRARY && key == Key.Enter && ctrl ->
            DesktopShortcut.OpenLibrary(LibraryKeyboardOperation.PLAY_REPLACE)
        focus == DesktopFocusTarget.LIBRARY && key == Key.Enter && shift ->
            DesktopShortcut.OpenLibrary(LibraryKeyboardOperation.APPEND)
        focus == DesktopFocusTarget.LIBRARY && key == Key.Enter ->
            DesktopShortcut.OpenLibrary(LibraryKeyboardOperation.OPEN_OR_PLAY)
        focus == DesktopFocusTarget.QUEUE && ctrl && key == Key.DirectionDown -> DesktopShortcut.SelectQueue(1)
        focus == DesktopFocusTarget.QUEUE && ctrl && key == Key.DirectionUp -> DesktopShortcut.SelectQueue(-1)
        focus == DesktopFocusTarget.QUEUE && key == Key.Enter -> DesktopShortcut.PlayQueueSelection
        focus == DesktopFocusTarget.QUEUE && key == Key.Delete -> DesktopShortcut.RemoveQueueSelection
        focus == DesktopFocusTarget.QUEUE && key == Key.DirectionUp && alt -> DesktopShortcut.MoveQueueSelection(-1)
        focus == DesktopFocusTarget.QUEUE && key == Key.DirectionDown && alt -> DesktopShortcut.MoveQueueSelection(1)
        else -> null
    }
}

private fun boundShortcut(action: KeyAction, focus: DesktopFocusTarget): DesktopShortcut {
    val library = focus == DesktopFocusTarget.LIBRARY
    fun select(delta: Int) = if (library) DesktopShortcut.SelectLibrary(delta) else DesktopShortcut.SelectQueue(delta)
    return when (action) {
        KeyAction.SELECT_NEXT -> select(1)
        KeyAction.SELECT_PREVIOUS -> select(-1)
        KeyAction.PAGE_DOWN -> DesktopShortcut.PageSelection(1)
        KeyAction.PAGE_UP -> DesktopShortcut.PageSelection(-1)
        KeyAction.FIRST -> DesktopShortcut.SelectEdge(last = false)
        KeyAction.LAST -> DesktopShortcut.SelectEdge(last = true)
        KeyAction.OPEN -> if (library) {
            DesktopShortcut.OpenLibrary(LibraryKeyboardOperation.OPEN_OR_PLAY)
        } else {
            DesktopShortcut.PlayQueueSelection
        }
        KeyAction.PARENT -> DesktopShortcut.ParentFolder
        KeyAction.SHIFT_DOWN -> if (library) DesktopShortcut.PageSelection(1) else DesktopShortcut.MoveQueueSelection(1)
        KeyAction.SHIFT_UP -> if (library) DesktopShortcut.PageSelection(-1) else DesktopShortcut.MoveQueueSelection(-1)
    }
}
