package uz.bellissimo.pdfcraft.ui.home

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration

/**
 * One drag of one item over one surface (the home list, or an open folder).
 * Positions are in window coordinates, so sources and targets anywhere on the surface agree.
 */
class DragController<T> {
    var item by mutableStateOf<T?>(null)
        private set
    var position by mutableStateOf(Offset.Zero)
        private set
    private var travelled by mutableFloatStateOf(0f)
    private val targets = mutableStateMapOf<String, Rect>()

    /** The target under the finger, if the item has left the spot it was picked up from. */
    val hovered: String? get() = if (item == null) null else targets.entries.firstOrNull { it.value.contains(position) }?.key

    fun start(what: T, at: Offset) {
        item = what
        position = at
        travelled = 0f
    }

    fun move(by: Offset) {
        position += by
        travelled += by.getDistance()
    }

    /** Ends the drag. Returns how far the finger went, to tell a hold from a drag. */
    fun stop(): Float {
        item = null
        return travelled
    }

    fun place(key: String, bounds: Rect) {
        targets[key] = bounds
    }

    fun remove(key: String) {
        targets.remove(key)
    }
}

/**
 * Hold to pick the item up. Letting go without moving calls [onHeld] (the item's menu);
 * letting go over a target calls [onDrop] with that target's key.
 */
@Composable
fun <T> Modifier.dragSource(controller: DragController<T>, item: T, onHeld: () -> Unit, onDrop: (T, String) -> Unit): Modifier {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val current = rememberUpdatedState(item)
    val held = rememberUpdatedState(onHeld)
    val dropped = rememberUpdatedState(onDrop)
    val haptics = LocalHapticFeedback.current
    val slop = LocalViewConfiguration.current.touchSlop
    return onGloballyPositioned { coordinates = it }.pointerInput(controller) {
        detectDragGesturesAfterLongPress(
            onDragStart = { at ->
                val origin = coordinates?.takeIf { it.isAttached }?.localToWindow(at) ?: at
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                controller.start(current.value, origin)
            },
            onDrag = { change, by ->
                change.consume()
                controller.move(by)
            },
            onDragEnd = {
                val target = controller.hovered
                val moved = controller.stop() > slop
                if (!moved) held.value() else if (target != null) dropped.value(current.value, target)
            },
            onDragCancel = { controller.stop() },
        )
    }
}

/** Makes this element a place to drop onto, known to the controller by [key] while it is on screen. */
@Composable
fun <T> Modifier.dropTarget(controller: DragController<T>, key: String): Modifier {
    DisposableEffect(controller, key) { onDispose { controller.remove(key) } }
    return onGloballyPositioned { controller.place(key, it.boundsInWindow()) }
}
