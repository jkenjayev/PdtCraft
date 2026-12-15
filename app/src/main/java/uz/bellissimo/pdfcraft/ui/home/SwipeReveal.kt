package uz.bellissimo.pdfcraft.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** One button that a swipe reveals behind a file or folder. */
class SwipeAction(val icon: ImageVector, val label: String, val color: Color, val onClick: () -> Unit)

// Dark enough for a white icon to keep at least 3:1 contrast (WCAG non-text contrast).
internal val SwipeStar = Color(0xFFB26A00)
internal val SwipeTag = Color(0xFF4C8DF6)
internal val SwipeEdit = Color(0xFF4C8DF6)
internal val SwipeDelete = Color(0xFFB3261E)

/**
 * Swipe the content left to show [actions] behind it; swipe right, tap a button, or open
 * another item to hide them. In a row the buttons sit side by side ([vertical] false); on a
 * narrow tile they are stacked in one column ([vertical] true).
 *
 * [revealed] is kept by the screen, so only one item is open at a time. The gesture is added
 * outside the content's own gestures (tap, hold and drag), so a hold-and-drag that already
 * started keeps the finger, and a sideways swipe stops a hold from starting.
 */
@Composable
fun SwipeReveal(
    actions: List<SwipeAction>,
    revealed: Boolean,
    onRevealed: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    buttonSize: Dp = 52.dp,
    /** Width over height of the part the buttons cover, from the top (a tile's page); null covers it all. */
    coverAspect: Float? = null,
    /** What is behind the content where it is see-through: the screen's own colour. */
    background: Color = MaterialTheme.colorScheme.background,
    content: @Composable () -> Unit,
) {
    val width = if (vertical) buttonSize else buttonSize * actions.size
    val widthPx = with(LocalDensity.current) { width.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val changed = rememberUpdatedState(onRevealed)
    // Offsets are mirrored for right-to-left screens, so the finger's movement must be too: there
    // the buttons sit on the left and a swipe to the right shows them.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    LaunchedEffect(revealed, widthPx) { offset.animateTo(if (revealed) -widthPx else 0f) }

    // Clipped, so the content slides under its own edge instead of over its neighbour.
    Box(modifier.clipToBounds()) {
        if (offset.value < 0f) {
            Box(Modifier.matchParentSize()) {
                Box(if (coverAspect != null) Modifier.fillMaxWidth().aspectRatio(coverAspect) else Modifier.matchParentSize()) {
                    val strip = Modifier.align(Alignment.CenterEnd).width(width).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                    if (vertical) {
                        Column(strip) {
                            actions.forEach { action -> ActionButton(action, Modifier.fillMaxWidth().weight(1f)) { changed.value(false) } }
                        }
                    } else {
                        Row(strip) {
                            actions.forEach { action -> ActionButton(action, Modifier.width(buttonSize).fillMaxHeight()) { changed.value(false) } }
                        }
                    }
                }
            }
        }
        Box(
            // Opaque, so the buttons never show through the content while it slides (see-through
            // list rows, a tile's cut corner).
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }.background(background).pointerInput(widthPx) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val open = offset.value < -widthPx / 2
                        scope.launch { offset.animateTo(if (open) -widthPx else 0f) }
                        changed.value(open)
                    },
                    onDragCancel = { scope.launch { offset.animateTo(if (revealed) -widthPx else 0f) } },
                ) { change, by ->
                    change.consume()
                    val along = if (rtl) -by else by
                    scope.launch { offset.snapTo((offset.value + along).coerceIn(-widthPx, 0f)) }
                }
            }.semantics {
                // Screen readers cannot swipe: the same buttons are offered as actions.
                customActions = actions.map { action -> CustomAccessibilityAction(action.label) { action.onClick(); true } }
            },
        ) { content() }
    }
}

@Composable
private fun ActionButton(action: SwipeAction, modifier: Modifier, hide: () -> Unit) {
    Box(
        modifier.background(action.color).clickable(onClickLabel = action.label) { hide(); action.onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(action.icon, action.label, Modifier.size(22.dp), tint = Color.White) }
}
