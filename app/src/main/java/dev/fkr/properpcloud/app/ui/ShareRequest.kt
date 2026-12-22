package dev.fkr.properpcloud.app.ui

import java.io.File

enum class ShareMode { LINK, FILE }

/** One-shot request for the Activity to open the Android share sheet. */
sealed interface ShareRequest {
    data class Link(val title: String, val url: String) : ShareRequest
    data class Media(val title: String, val file: File, val mimeType: String) : ShareRequest
}
