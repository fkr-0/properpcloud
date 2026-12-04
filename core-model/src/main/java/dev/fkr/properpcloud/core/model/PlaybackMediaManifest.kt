package dev.fkr.properpcloud.core.model

/** Stable identity is the source/node pair, never a URL, title, or stream index. */
data class PlaybackMediaItemId(val sourceId: SourceId, val nodeId: NodeId)

/** Opaque selection token valid only for the adapter/session that issued it. */
data class PlaybackStreamKey(val value: String) {
    init { require(value.isNotBlank()) { "stream key must not be blank" } }
}

enum class PlaybackStreamKind { AUDIO, VIDEO, TEXT, UNKNOWN }
enum class PlaybackSupport { UNKNOWN, SUPPORTED, UNSUPPORTED }
enum class PlaybackSelection { UNKNOWN, SELECTED, UNSELECTED }

/** Observed support and selection are independent; neither is inferred from codec hints. */
data class PlaybackStreamObservation(
    val support: PlaybackSupport = PlaybackSupport.UNKNOWN,
    val selection: PlaybackSelection = PlaybackSelection.UNKNOWN,
)

data class PlaybackMediaStream(
    val key: PlaybackStreamKey,
    val kind: PlaybackStreamKind,
    val language: String? = null,
    val label: String? = null,
    val codecHint: String? = null,
    val mimeTypeHint: String? = null,
    val isDefault: Boolean? = null,
    val isForced: Boolean? = null,
    val isAccessibility: Boolean? = null,
    val observation: PlaybackStreamObservation = PlaybackStreamObservation(),
)

/** A chapter is an ordered entry inside the same container, not a provider node. */
data class PlaybackContainerChapter(
    val index: Int,
    val startMillis: Long,
    val title: String? = null,
    val durationMillis: Long? = null,
) {
    init {
        require(index >= 0) { "chapter index must be nonnegative" }
        require(startMillis >= 0) { "chapter start must be nonnegative" }
        require(durationMillis == null || durationMillis >= 0) { "chapter duration must be nonnegative" }
        require(durationMillis == null || startMillis <= Long.MAX_VALUE - durationMillis) {
            "chapter end overflows"
        }
    }
}

/** Absence of a field or list does not imply a codec, metadata, or playback capability. */
data class PlaybackMediaManifest(
    val itemId: PlaybackMediaItemId,
    val durationMillis: Long? = null,
    val tags: Map<String, String> = emptyMap(),
    val streams: List<PlaybackMediaStream> = emptyList(),
    val chapters: List<PlaybackContainerChapter> = emptyList(),
) {
    init {
        require(durationMillis == null || durationMillis >= 0) { "duration must be nonnegative" }
        require(streams.map { it.key }.distinct().size == streams.size) { "duplicate stream key" }
        chapters.forEachIndexed { position, chapter ->
            require(chapter.index == position) { "chapter indices must be contiguous and ordered from zero" }
            require(durationMillis == null || chapter.startMillis <= durationMillis) { "chapter starts after media end" }
            require(durationMillis == null || chapter.durationMillis == null ||
                chapter.durationMillis <= durationMillis - chapter.startMillis) { "chapter exceeds media end" }
            if (position > 0) {
                val previous = chapters[position - 1]
                require(chapter.startMillis > previous.startMillis) { "chapter starts must strictly increase" }
                require(previous.durationMillis == null ||
                    previous.durationMillis <= chapter.startMillis - previous.startMillis) {
                    "chapter overlaps next chapter"
                }
            }
        }
    }
}
