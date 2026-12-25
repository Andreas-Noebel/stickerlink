package de.andreasnoebel.stickerlink.ui.create.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Lets the user hold an item of a grid and drag it to another position. */
class ReorderState(
    private val gridState: LazyGridState,
    private val scope: CoroutineScope,
    private val isMovable: (key: Any) -> Boolean,
    private val onMove: (key: Any, targetKey: Any) -> Unit
) {
    var draggedKey by mutableStateOf<Any?>(null)
        private set

    // Where the dragged item is shown, regardless of its current place in the grid
    private var position by mutableStateOf(Offset.Zero)

    // A dropped item slides to its place
    private var droppedKey by mutableStateOf<Any?>(null)
    private val droppedOffset = Animatable(Offset.Zero, Offset.VectorConverter)

    /** Whether the item is drawn at a different place than the grid has given it. */
    fun isLifted(key: Any) = key == draggedKey || key == droppedKey

    /** How far the item is away from its place in the grid. */
    fun offsetOf(key: Any): Offset = when (key) {
        draggedKey -> itemInfo(key)?.let { position - it.offset.toOffset() } ?: Offset.Zero
        droppedKey -> droppedOffset.value
        else -> Offset.Zero
    }

    fun start(key: Any) {
        val item = itemInfo(key) ?: return
        droppedKey = null
        position = item.offset.toOffset()
        draggedKey = key
    }

    fun drag(amount: Offset) {
        position += amount
        moveToPosition()
    }

    fun stop() {
        val key = draggedKey ?: return
        val offset = offsetOf(key)
        droppedKey = key
        draggedKey = null
        scope.launch {
            droppedOffset.snapTo(offset)
            droppedOffset.animateTo(Offset.Zero)
            if (droppedKey == key) droppedKey = null
        }
    }

    /** Scrolls while the dragged item touches the upper or lower edge. */
    suspend fun scrollAtEdges() {
        while (draggedKey != null) {
            withFrameNanos {}
            val item = draggedKey?.let(::itemInfo) ?: continue
            val layout = gridState.layoutInfo
            val above = position.y - layout.viewportStartOffset
            val below = position.y + item.size.height - layout.viewportEndOffset
            val distance = if (above < 0) above else if (below > 0) below else 0f
            if (distance != 0f && gridState.scrollBy(distance / 8) != 0f) moveToPosition()
        }
    }

    private fun moveToPosition() {
        val key = draggedKey ?: return
        val item = itemInfo(key) ?: return
        val center = position + Offset(item.size.width / 2f, item.size.height / 2f)
        val target = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
            val start = it.offset.toOffset()
            val size = it.size.toSize()
            it.key != key && isMovable(it.key)
                    && center.x >= start.x && center.x < start.x + size.width
                    && center.y >= start.y && center.y < start.y + size.height
        } ?: return
        // The grid would otherwise follow its first visible item to the new position
        val first = gridState.firstVisibleItemIndex
        if (item.index == first || target.index == first) {
            gridState.requestScrollToItem(first, gridState.firstVisibleItemScrollOffset)
        }
        onMove(key, target.key)
    }

    private fun itemInfo(key: Any): LazyGridItemInfo? =
        gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
}

@Composable
fun rememberReorderState(
    gridState: LazyGridState,
    isMovable: (key: Any) -> Boolean,
    onMove: (key: Any, targetKey: Any) -> Unit
): ReorderState {
    val scope = rememberCoroutineScope()
    val currentIsMovable by rememberUpdatedState(isMovable)
    val currentOnMove by rememberUpdatedState(onMove)
    val state = remember(gridState) {
        ReorderState(gridState, scope, { currentIsMovable(it) }, { a, b -> currentOnMove(a, b) })
    }
    LaunchedEffect(state.draggedKey) { state.scrollAtEdges() }
    return state
}

/** Has to be inside of anything clickable, so that dropping an item is not also a click. */
@Composable
fun Modifier.dragToReorder(state: ReorderState, key: Any): Modifier {
    val haptics = LocalHapticFeedback.current
    return pointerInput(state, key) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                state.start(key)
            },
            onDrag = { change, amount ->
                change.consume()
                state.drag(amount)
            },
            onDragEnd = state::stop,
            onDragCancel = state::stop
        )
    }
}
