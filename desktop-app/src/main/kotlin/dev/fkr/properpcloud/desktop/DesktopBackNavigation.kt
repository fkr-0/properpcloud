package dev.fkr.properpcloud.desktop

import dev.fkr.properpcloud.core.model.BackAction
import dev.fkr.properpcloud.core.model.BackContext
import dev.fkr.properpcloud.core.model.BackNavigation

/** Linux has persistent library/player/queue panes, not separate destination screens. */
class DesktopBackNavigation {
    private var navigation: BackNavigation<Unit>? = null
    private var backPointer: Pair<Long, Long>? = null

    fun interacted() {
        navigation = navigation?.interacted()
    }

    internal fun markBackPointer(id: Long, time: Long) {
        backPointer = id to time
    }

    internal fun pointerDown(id: Long, time: Long) {
        if (backPointer != (id to time)) interacted()
        backPointer = null
    }

    fun observe(state: DesktopUiState, modal: Boolean) {
        val next = state.backContext(modal)
        navigation = navigation?.observe(next) ?: BackNavigation(next)
    }

    fun back(state: DesktopUiState, modal: Boolean, nowMillis: Long): BackAction<Unit> {
        observe(state, modal)
        val result = checkNotNull(navigation).back(nowMillis)
        navigation = result.state
        return result.action
    }
}

internal fun DesktopUiState.backContext(modal: Boolean): BackContext<Unit> {
    val folder = currentFolder
    val last = breadcrumbs.lastOrNull()
    val matching = folder != null && last != null && last.id == folder.id && last.sourceId == folder.sourceId
    val parent = breadcrumbs.getOrNull(breadcrumbs.lastIndex - 1)
    val verified = verifiedBackRoot?.matches(breadcrumbs.firstOrNull(), audioTabs.active.definition) == true &&
        verifiedBackRoot.sourceId == folder?.sourceId
    val hasParent = verified && matching && folder != null && parent != null &&
        folder.parentId == parent.id && folder.sourceId == parent.sourceId
    val knownRoot = verified && matching && breadcrumbs.size == 1
    return BackContext(
        screen = Unit,
        scope = listOf(folder?.sourceId?.value, sourceName, connectedToPCloud,
            audioTabs.activeTabId.value, audioTabs.active.definition.rootPath).joinToString("|"),
        // Inline inspection is an overlay too; never arm exit or move folders through it.
        overlay = modal || inspection.isNotEmpty(),
        search = searchExpanded,
        hasParent = hasParent,
        trueRoot = !busy && knownRoot,
        location = folder?.let { "${it.sourceId.value}:${it.id.value}" },
        transitionPending = busy,
    )
}
