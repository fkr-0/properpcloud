package dev.fkr.properpcloud.app.ui

import dev.fkr.properpcloud.app.data.SourceKind
import dev.fkr.properpcloud.core.model.BackAction
import dev.fkr.properpcloud.core.model.BackContext
import dev.fkr.properpcloud.core.model.BackNavigation

/** Activity-owned history; the armed exit is deliberately never saved. */
class AndroidBackNavigation {
    private var navigation: BackNavigation<AppDestination>? = null
    private var backPointer: Pair<Long, Long>? = null

    fun interacted() {
        navigation = navigation?.interacted()
    }

    internal fun markBackPointer(id: Long, time: Long) {
        backPointer = id to time
    }

    internal fun pointerDown(id: Long, time: Long) {
        if (backPointer != id to time) interacted()
        backPointer = null
    }

    fun observe(state: AppUiState) {
        val next = state.backContext()
        navigation = navigation?.observe(next) ?: BackNavigation(next)
    }

    fun back(state: AppUiState, nowMillis: Long): BackAction<AppDestination> {
        observe(state)
        val result = checkNotNull(navigation).back(nowMillis)
        navigation = result.state
        return result.action
    }
}

internal fun AppUiState.backContext(): BackContext<AppDestination> {
    val library = destination == AppDestination.LIBRARY
    val folder = currentFolder
    val last = breadcrumbs.lastOrNull()
    val matching = folder != null && last?.id == folder.id && last.sourceId == folder.sourceId
    val parent = breadcrumbs.getOrNull(breadcrumbs.lastIndex - 1)
    val verified = verifiedBackRoot?.matches(breadcrumbs.firstOrNull(), audioTabs.active.definition) == true &&
        verifiedBackRoot.sourceId == folder?.sourceId && sourceKind.id == folder.sourceId.value
    val hasParent = verified && matching && parent != null && folder?.parentId == parent.id && folder.sourceId == parent.sourceId
    val pending = library && (loading || refreshing)
    val knownRoot = (verified && matching && breadcrumbs.size == 1) ||
        (sourceKind == SourceKind.NONE && folder == null && breadcrumbs.isEmpty() && errorMessage == null)
    val scope = listOf(sourceKind.id, pCloudConnected, serverConnected,
        audioTabs.activeTabId.value, audioTabs.active.definition.rootPath).joinToString("|")
    return BackContext(
        screen = destination,
        scope = scope,
        overlay = inspection != null,
        search = library && search.expanded,
        hasParent = library && hasParent,
        trueRoot = library && !pending && knownRoot,
        location = folder?.let { "${it.sourceId.value}:${it.id.value}" },
        transitionPending = pending,
        fallbackScreen = AppDestination.LIBRARY.takeUnless { library },
    )
}
