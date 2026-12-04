# Core media and source API

Package: `dev.fkr.properpcloud.core.model`

## Stable identities

```kotlin
@JvmInline value class SourceId(val value: String)
@JvmInline value class NodeId(val value: String)
```

Both values reject blank strings. A node is unique only together with its source. Persist or compare the pair, not the node string alone.

`MediaIdentity.encode` produces a reversible internal composite key using a unit-separator delimiter. Consumers should use `MediaIdentity.decode` instead of parsing the format themselves.

## Media nodes

```kotlin
sealed interface MediaNode {
    val sourceId: SourceId
    val id: NodeId
    val parentId: NodeId?
    val name: String
    val modifiedAtEpochMillis: Long?
}
```

`AudioFolder` permits a null parent for a source root. `AudioTrack` requires a parent folder and may carry optional content type, size, disc, track, tagged title, and duration hints.

`AudioTrack.filenameStem` removes only the final filename extension and remains available when no embedded title exists.

## AudioSource

```kotlin
interface AudioSource {
    val id: SourceId
    val root: AudioFolder

    suspend fun list(folderId: NodeId): List<MediaNode>
    suspend fun load(nodeId: NodeId): MediaNode
    suspend fun resolveStream(trackId: NodeId): StreamHandle
    suspend fun inspect(nodeId: NodeId): NodeInspection
}
```

### Method contracts

- `list` returns direct children only. Recursive traversal belongs to `FolderQueueAssembler`.
- `load` returns a folder or playable audio node and rejects unsupported node kinds.
- `resolveStream` returns a currently usable capability. Callers must tolerate expiration and resolution failure.
- `inspect` is read-only and returns display-safe fields. Secrets and signed URLs are forbidden.

## StreamHandle

```kotlin
data class StreamHandle(
    val url: String,
    val expiresAtEpochMillis: Long? = null,
    val contentType: String? = null,
)
```

The URL may be a short-lived HTTPS capability or a local `file:` URI. It exists only between resolution and playback loading. Its string representation redacts the URL.

## Playback container manifest (additive domain contract)

`PlaybackMediaManifest` describes one stable `PlaybackMediaItemId(SourceId, NodeId)`.
Neither provider URLs, titles, nor stream indices are stable media identities.
Optional `durationMillis` and `tags` represent observed container metadata,
independent of the writable `TagField` / `TagMutation` editor.

`PlaybackMediaStream` carries an opaque `PlaybackStreamKey` scoped to the
producing adapter/session, a kind (AUDIO, VIDEO, TEXT, UNKNOWN), optional language,
label, codec/MIME hints, default/forced/accessibility flags, and separate
`PlaybackSupport` and `PlaybackSelection` observations. Keys are unique within
one manifest, **not** persistent across reopen or stream re-resolution. Unknown,
unsupported and selected are not mutually inferred. A MIME hint never establishes
decoder support; absent fields and empty stream lists are valid.

`PlaybackContainerChapter(index, startMillis, title?, durationMillis?)` is an
ordered entry **inside the same media item**. Indices are contiguous from zero;
starts strictly increase and durations may not overlap the next chapter or exceed
the known global duration. This is not a folder chapter `NodeId` and does not
replace `AudiobookBookId(sourceId, bookNodeId)`.

This is **model-only**. No Android/Media3, desktop mpv, provider, or UI adapter
is claimed to populate or consume it yet.

## MetadataContentSource

`MetadataContentSource.prepareMetadataSource` downloads or copies a provider file into a caller-selected staging destination and returns `PreparedMetadataSource` with revision, content hash, and size evidence. Implementations must delete partial output on failure.
