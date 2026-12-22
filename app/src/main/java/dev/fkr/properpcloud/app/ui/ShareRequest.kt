package dev.fkr.properpcloud.app.ui

import java.io.File

enum class ShareMode { LINK, FILE }

/** One-shot request for the Activity to open the Android share sheet. */
sealed interface ShareRequest {
    val title: String

    data class Link(override val title: String, val url: String) : ShareRequest
    data class Media(override val title: String, val file: File, val mimeType: String) : ShareRequest
}
