package dev.fkr.properpcloud.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.fkr.properpcloud.core.model.PrecisionSeek
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pitch-bend style precision scrubber for long-form media. Pressing the handle opens a fader
 * spanning the full display width; dragging left/right moves from the current position to
 * -10 % / +10 % of the full length, and releasing jumps there. The handle sits in the middle
 * above the main timeline, matching the fader's centre.
 */
@Composable
fun PrecisionScrubber(
    positionMillis: Long,
    durationMillis: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPosition by rememberUpdatedState(positionMillis)
    val commit by rememberUpdatedState(onSeek)
    var active by remember { mutableStateOf(false) }
    var fader by remember { mutableFloatStateOf(0f) }
    var anchor by remember { mutableLongStateOf(0L) }
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    // Finger travel from the centre to either edge; the knob uses the same travel so it tracks the finger.
    val halfWidthPx = with(LocalDensity.current) { (screenWidth / 2 - 26.dp).toPx() }.coerceAtLeast(1f)
    val span = PrecisionSeek.spanMillis(durationMillis)

    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .height(32.dp)
                .testTag("precision-scrubber")
                .semantics {
                    contentDescription =
                        "Precision scrubber. Press and drag sideways to jump up to ${formatScrubberTime(span)} back or forward."
                }
                .pointerInput(durationMillis, halfWidthPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        anchor = currentPosition
                        fader = 0f
                        active = true
                        var released = false
                        while (!released) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            fader = ((change.position.x - down.position.x) / halfWidthPx).coerceIn(-1f, 1f)
                            change.consume()
                            released = !change.pressed
                        }
                        if (released) {
                            commit(PrecisionSeek.targetPositionMillis(anchor, durationMillis, fader))
                        }
                        active = false
                        fader = 0f
                    }
                },
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("◂", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                Text("Fine seek", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                Text("▸", style = MaterialTheme.typography.labelLarge)
            }
        }
        if (active) {
            Popup(
                popupPositionProvider = remember {
                    object : PopupPositionProvider {
                        override fun calculatePosition(
                            anchorBounds: IntRect,
                            windowSize: IntSize,
                            layoutDirection: LayoutDirection,
                            popupContentSize: IntSize,
                        ) = IntOffset(0, (anchorBounds.top - popupContentSize.height).coerceAtLeast(0))
                    }
                },
                properties = PopupProperties(focusable = false, clippingEnabled = false),
            ) {
                FaderOverlay(
                    width = screenWidth,
                    halfWidthPx = halfWidthPx,
                    fader = fader,
                    anchor = anchor,
                    durationMillis = durationMillis,
                    spanMillis = span,
                )
            }
        }
    }
}

@Composable
private fun FaderOverlay(
    width: androidx.compose.ui.unit.Dp,
    halfWidthPx: Float,
    fader: Float,
    anchor: Long,
    durationMillis: Long,
    spanMillis: Long,
) {
    val target = PrecisionSeek.targetPositionMillis(anchor, durationMillis, fader)
    val delta = target - anchor
    val sign = if (delta < 0) "−" else if (delta > 0) "+" else "±"
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.width(width).testTag("precision-fader"),
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${formatScrubberTime(target)}  ·  $sign${formatScrubberTime(abs(delta))}",
                style = MaterialTheme.typography.titleMedium,
                color = primary,
            )
            Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
                // Track, with a centre mark at the current position.
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(4.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                Box(Modifier.width(2.dp).height(28.dp).background(MaterialTheme.colorScheme.outline))
                Box(
                    Modifier
                        .offset { IntOffset((fader * halfWidthPx).roundToInt(), 0) }
                        .size(28.dp)
                        .background(primary, CircleShape),
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Text("−${formatScrubberTime(spanMillis)} (−10%)", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                Text("now", style = MaterialTheme.typography.labelSmall)
                Text(
                    "+${formatScrubberTime(spanMillis)} (+10%)",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
    }
}

internal fun formatScrubberTime(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0) / 1_000
    val hours = totalSeconds / 3_600
    val minutes = totalSeconds % 3_600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}
