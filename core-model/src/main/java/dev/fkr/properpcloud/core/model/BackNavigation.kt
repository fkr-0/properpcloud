package dev.fkr.properpcloud.core.model

/** Proof from an actual source ancestry resolution, bound to the active tab boundary. */
data class BackRootProof(val sourceId: SourceId, val rootId: NodeId, val tabId: AudioTabId, val tabRootPath: String) {
    fun matches(root: AudioFolder?, tab: AudioTabDefinition): Boolean =
        root != null && root.sourceId == sourceId && root.id == rootId &&
            tab.id == tabId && tab.rootPath == tabRootPath

    companion object {
        fun from(root: AudioFolder, tab: AudioTabDefinition) =
            BackRootProof(root.sourceId, root.id, tab.id, tab.rootPath)
    }
}

/** Host-supplied navigation context. Scope must identify the account/source AND active root/tab. */
data class BackContext<S>(
    val screen: S,
    val scope: String,
    val overlay: Boolean = false,
    val search: Boolean = false,
    val hasParent: Boolean = false,
    val trueRoot: Boolean = false,
    val location: String? = null,
    val transitionPending: Boolean = false,
    val fallbackScreen: S? = null,
)

sealed interface BackAction<out S> {
    data object DismissOverlay : BackAction<Nothing>
    data object CloseSearch : BackAction<Nothing>
    data class ReturnTo<S>(val screen: S) : BackAction<S>
    data object Parent : BackAction<Nothing>
    data object WarnExit : BackAction<Nothing>
    data object Exit : BackAction<Nothing>
    /** A root has not yet been established (loading, failure, or transition). */
    data object Stay : BackAction<Nothing>
}

data class BackResult<S>(val state: BackNavigation<S>, val action: BackAction<S>)

/**
 * Restore an actual ancestor chain from stable source/node identities, not visit history.
 * A preferred root (e.g. active tab) limits ascent when it is an ancestor. Explicit
 * reveal/bookmark navigation outside that tree falls back to the provider root.
 * An incomplete, cyclic or foreign chain is an error, never a successful root.
 */
suspend fun AudioSource.resolveBackBreadcrumbs(
    folder: AudioFolder,
    preferredRootId: NodeId = root.id,
    maxAncestors: Int = 256,
): List<AudioFolder> {
    require(maxAncestors > 0)
    val reverse = mutableListOf<AudioFolder>()
    val visited = mutableSetOf<NodeId>()
    var current = folder
    repeat(maxAncestors) {
        check(current.sourceId == id && visited.add(current.id)) { "Invalid folder ancestry" }
        reverse += current
        if (current.id == preferredRootId || current.id == root.id) return reverse.asReversed()
        val parentId = checkNotNull(current.parentId) { "Folder ancestry ended before a known root" }
        val parent = load(parentId) as? AudioFolder ?: error("Folder parent is unavailable")
        check(parent.id == parentId) { "Folder parent identity mismatch" }
        current = parent
    }
    error("Folder ancestry exceeds limit")
}

/**
 * Portable back policy; timestamps must come from a monotonic clock.
 * History records screens, not folder visits; folder hierarchy is supplied by the host.
 * No armed exit survives restoration. Hosts call interacted() on non-back input and
 * lifecycle changes, and observe() on navigation changes.
 */
data class BackNavigation<S>(
    val context: BackContext<S>,
    val history: List<S> = emptyList(),
    private val armedAt: Long? = null,
) {
    fun interacted(): BackNavigation<S> = copy(armedAt = null)

    fun observe(next: BackContext<S>): BackNavigation<S> = when {
        next == context -> this
        next.scope != context.scope -> BackNavigation(next)
        next.screen != context.screen -> BackNavigation(next, history + context.screen)
        else -> copy(context = next, armedAt = null)
    }

    /** Only invoke for a committed back action, not predictive-gesture progress. */
    fun back(nowMillis: Long): BackResult<S> {
        val safe = interacted()
        return when {
            context.overlay -> BackResult(safe, BackAction.DismissOverlay)
            context.search -> BackResult(safe, BackAction.CloseSearch)
            context.transitionPending -> BackResult(safe, BackAction.Stay)
            history.isNotEmpty() -> BackResult(
                BackNavigation(context.copy(screen = history.last(), trueRoot = false), history.dropLast(1)),
                BackAction.ReturnTo(history.last()),
            )
            context.fallbackScreen != null && context.fallbackScreen != context.screen -> BackResult(
                BackNavigation(context.copy(screen = context.fallbackScreen, trueRoot = false)),
                BackAction.ReturnTo(context.fallbackScreen),
            )
            context.hasParent -> BackResult(safe, BackAction.Parent)
            !context.trueRoot -> BackResult(safe, BackAction.Stay)
            armedAt != null && nowMillis >= armedAt &&
                nowMillis - armedAt < EXIT_INTERVAL_MILLIS -> BackResult(safe, BackAction.Exit)
            else -> BackResult(copy(armedAt = nowMillis), BackAction.WarnExit)
        }
    }

    companion object {
        const val EXIT_INTERVAL_MILLIS = 2_000L
        const val EXIT_WARNING = "Pressing back again will exit"
    }
}
