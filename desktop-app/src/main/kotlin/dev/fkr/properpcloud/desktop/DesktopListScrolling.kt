package dev.fkr.properpcloud.desktop

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** Rows that fit on screen, less one so a page jump keeps a line of context. */
internal fun LazyListState.pageSize(): Int = (fullyVisibleRange()?.count() ?: 1).minus(1).coerceAtLeast(1)

private fun LazyListState.fullyVisibleRange(): IntRange? {
    val layout = layoutInfo
    val visible = layout.visibleItemsInfo.filter {
        it.offset >= layout.viewportStartOffset && it.offset + it.size <= layout.viewportEndOffset
    }
    return if (visible.isEmpty()) null else visible.first().index..visible.last().index
}

/** Scrolls just far enough to keep the keyboard selection on screen. */
@Composable
internal fun FollowSelection(listState: LazyListState, selectedIndex: Int, itemCount: Int) {
    LaunchedEffect(selectedIndex) {
        if (selectedIndex !in 0 until itemCount) return@LaunchedEffect
        val range = listState.fullyVisibleRange() ?: return@LaunchedEffect
        when {
            selectedIndex < range.first -> listState.scrollToItem(selectedIndex)
            selectedIndex > range.last -> listState.scrollToItem((selectedIndex - range.count() + 1).coerceAtLeast(0))
        }
    }
}

/** The platform default is nearly invisible on dark surfaces. */
@Composable
internal fun BoxScope.ListScrollbar(listState: LazyListState) {
    val color = MaterialTheme.colorScheme.onSurface
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(listState),
        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        style = LocalScrollbarStyle.current.copy(
            unhoverColor = color.copy(alpha = 0.35f),
            hoverColor = color.copy(alpha = 0.6f),
        ),
    )
}
