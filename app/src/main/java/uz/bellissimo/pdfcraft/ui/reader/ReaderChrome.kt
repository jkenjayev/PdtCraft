package uz.bellissimo.pdfcraft.ui.reader

import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.ui.theme.PdfCraftColors

/** A button of the floating toolbar or a tile of the "More" grid. */
class ToolAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** The floating pill at the bottom of the reader. */
@Composable
fun ReaderToolbar(actions: List<ToolAction>, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth().padding(horizontal = 24.dp), shape = RoundedCornerShape(50), shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            actions.forEach { action ->
                IconButton(onClick = action.onClick, Modifier.size(56.dp, 48.dp)) { Icon(action.icon, action.label, Modifier.size(28.dp)) }
            }
        }
    }
}

/**
 * A bottom sheet in the app's tinted-header style; [title], [subtitle] and [icon] are optional.
 * Without a title only a grabber sits above the content (menus, the More grid).
 */
@Composable
fun ToolSheet(
    onDismiss: () -> Unit, title: String? = null, subtitle: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null, tone: uz.bellissimo.pdfcraft.ui.components.Tone = uz.bellissimo.pdfcraft.ui.components.Tone.PRIMARY,
    fullHeight: Boolean = false,
    content: @Composable () -> Unit,
) {
    uz.bellissimo.pdfcraft.ui.components.TintedSheet(onDismiss, title, subtitle, icon, tone, fullHeight) { content() }
}

/** The "More" grid: four tiles to a row, icon in a soft square with its label underneath. */
@Composable
fun ActionGrid(actions: List<ToolAction>, columns: Int = 4) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        actions.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { action ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = action.label, onClick = action.onClick).padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) { Icon(action.icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary) }
                        Spacer(Modifier.height(6.dp))
                        Text(action.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** "Dim the screen" and "Warm tint": laid over the pages only, never written into a file. */
@Composable
fun PageShade(settings: Settings) {
    if (settings.warmPercent > 0) Box(Modifier.fillMaxSize().background(PdfCraftColors.Warm.copy(alpha = settings.warmPercent / 100f * 0.45f)))
    if (settings.dimPercent > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = settings.dimPercent / 100f)))
}

/** How far the content must move one way before the bars hide or come back. */
private const val BAR_SCROLL_THRESHOLD = 24

/** How long the bars take to slide away or back. */
internal const val BAR_ANIMATION_MS = 220

/**
 * Watches scrolling below it: once the content has moved [BAR_SCROLL_THRESHOLD] dp onward it calls
 * [onHidden] with true (reading on), and with false after the same distance back. Programmatic
 * jumps (search, go to page, zoom) do not pass through nested scrolling and leave the bars alone.
 */
@Composable
internal fun rememberHideOnScroll(enabled: Boolean, onHidden: (Boolean) -> Unit): NestedScrollConnection {
    val density = LocalDensity.current
    val report = rememberUpdatedState(onHidden)
    return remember(enabled, density) {
        val threshold = with(density) { BAR_SCROLL_THRESHOLD.dp.toPx() }
        object : NestedScrollConnection {
            var travelled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val dy = consumed.y
                if (!enabled || dy == 0f) return Offset.Zero
                if (travelled != 0f && (travelled > 0f) != (dy > 0f)) travelled = 0f
                travelled += dy
                if (travelled < -threshold) { report.value(true); travelled = 0f }
                if (travelled > threshold) { report.value(false); travelled = 0f }
                return Offset.Zero
            }
        }
    }
}

/**
 * A reader's title bar that folds away while [visible] is false, leaving only the status bar's
 * height, as in the text and spreadsheet readers (whose content sits below the bar).
 */
@Composable
internal fun CollapsingTopBar(visible: Boolean, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(BAR_ANIMATION_MS), expandFrom = Alignment.Top) + fadeIn(tween(BAR_ANIMATION_MS)),
        exit = shrinkVertically(tween(BAR_ANIMATION_MS), shrinkTowards = Alignment.Top) + fadeOut(tween(BAR_ANIMATION_MS)),
    ) { content() }
    if (!visible) Spacer(Modifier.statusBarsPadding())
}

private val THUMB_HEIGHT = 52.dp
private val THUMB_WIDTH = 6.dp
private val THUMB_TOUCH = 28.dp
private const val THUMB_HIDE_MS = 1200L

/**
 * A scroll bar for a reader's list: a thumb on the end edge that shows where you are while the
 * list moves and fades out shortly after it stops. Drag the thumb to jump through the document;
 * the list follows the finger smoothly. Hidden when everything fits on one screen.
 * [padding] keeps the track clear of bars drawn over the list.
 */
@Composable
internal fun BoxScope.ReaderScrollbar(state: LazyListState, padding: PaddingValues = PaddingValues(0.dp), color: Color = MaterialTheme.colorScheme.primary) {
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val scrollable = state.canScrollForward || state.canScrollBackward
    // Where the list is, 0 at the top and 1 at the very end.
    val fraction by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val total = info.totalItemsCount
            val first = info.visibleItemsInfo.firstOrNull()
            if (total <= 1 || first == null) 0f
            else if (!state.canScrollForward) 1f
            else {
                val within = if (first.size > 0) (-first.offset + info.viewportStartOffset).toFloat() / first.size else 0f
                val visible = info.visibleItemsInfo.size.coerceAtLeast(1)
                ((first.index + within.coerceIn(0f, 1f)) / (total - visible).coerceAtLeast(1)).coerceIn(0f, 1f)
            }
        }
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(state.isScrollInProgress, dragging) {
        if (state.isScrollInProgress || dragging) shown = true
        else { delay(THUMB_HIDE_MS); shown = false }
    }
    val alpha by animateFloatAsState(if (shown && scrollable) 1f else 0f, tween(BAR_ANIMATION_MS), label = "scrollbar")
    if (!scrollable && alpha == 0f) return
    BoxWithConstraints(Modifier.align(Alignment.TopEnd).fillMaxHeight().width(THUMB_TOUCH).padding(padding)) {
        val trackPx = with(LocalDensity.current) { (maxHeight - THUMB_HEIGHT).toPx() }.coerceAtLeast(1f)
        val at = if (dragging) dragFraction else fraction
        Box(
            Modifier.offset { IntOffset(0, (at * trackPx).toInt()) }.width(THUMB_TOUCH).height(THUMB_HEIGHT).graphicsLayer { this.alpha = alpha }
                .draggable(
                    rememberDraggableState { delta ->
                        dragFraction = (dragFraction + delta / trackPx).coerceIn(0f, 1f)
                        val total = state.layoutInfo.totalItemsCount
                        if (total > 0) {
                            val exact = dragFraction * (total - 1)
                            val index = exact.toInt()
                            val size = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
                            scope.launch { state.scrollToItem(index, ((exact - index) * size).toInt()) }
                        }
                    },
                    Orientation.Vertical,
                    enabled = alpha > 0f,
                    onDragStarted = { dragFraction = fraction; dragging = true },
                    onDragStopped = { dragging = false },
                ),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(Modifier.padding(end = 3.dp).width(if (dragging) THUMB_WIDTH + 2.dp else THUMB_WIDTH).fillMaxHeight().clip(RoundedCornerShape(50)).background(color.copy(alpha = if (dragging) 1f else 0.75f)))
        }
    }
}

