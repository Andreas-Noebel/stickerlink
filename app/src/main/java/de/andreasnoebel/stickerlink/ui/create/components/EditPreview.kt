package de.andreasnoebel.stickerlink.ui.create.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.libwebp.ImageFrame
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.StickerRenderer
import de.andreasnoebel.stickerlink.libwebp.StickerTrim
import de.andreasnoebel.stickerlink.libwebp.TextArea
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shows the sticker exactly as it will be created, while [edit] changes. The image can be moved
 * with one finger and zoomed with two.
 *
 * @param frames null while loading
 * @param placeholder image that is shown while loading
 * @param pausedAt shows only the image at this time of the original animation, in milliseconds
 * @param onFrameShown called with the time of the image in the original animation
 * @param textArea of the selected text, which gets a frame and a dot for turning it
 * @param onTransform movement as a fraction of the sticker, the change of the zoom and the rotation
 * @param onDraw called while drawing with all points of the line as fractions of the sticker, and
 * at last with isFinished. The finger draws instead of moving something if this is not null.
 * @param onPress called with the position as a fraction of the sticker
 */
@Composable
fun EditPreview(
    frames: List<ImageFrame>?,
    edit: StickerEdit,
    onTransform: (pan: Offset, zoom: Float, turn: Float) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: Any? = null,
    pausedAt: Int? = null,
    onFrameShown: (time: Int) -> Unit = {},
    textArea: TextArea? = null,
    onPress: (position: Offset) -> Unit = {},
    onTextRotated: (rotation: Float) -> Unit = {},
    onDraw: ((points: List<Offset>, isFinished: Boolean) -> Unit)? = null
) {
    val currentEdit by rememberUpdatedState(edit)
    val currentOnTransform by rememberUpdatedState(onTransform)
    val currentOnDraw by rememberUpdatedState(onDraw)
    val currentOnPress by rememberUpdatedState(onPress)
    val currentPausedAt by rememberUpdatedState(pausedAt)
    val currentOnFrameShown by rememberUpdatedState(onFrameShown)
    var sticker by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(frames) {
        if (frames.isNullOrEmpty()) return@LaunchedEffect
        val durations = frames.map { it.duration }
        val startTimes = durations.runningFold(0) { time, duration -> time + duration }
        var trim: StickerTrim? = null
        var played = emptyList<StickerTrim.Frame>()
        var position = 0
        var end: Long? = null
        while (true) {
            val shownEdit = currentEdit
            val time = currentPausedAt
            if (shownEdit.trim != trim) {
                trim = shownEdit.trim
                played = trim.select(durations).ifEmpty { StickerTrim().select(durations) }
                position = 0
                end = null
            }
            val index = if (time != null) frames.indexAt(time) else played[position].index
            if (end == null) end = now() + played[position].duration
            currentOnFrameShown(time ?: startTimes[index])
            sticker = withContext(Dispatchers.Default) {
                StickerRenderer.render(frames[index].image, shownEdit)
            }
            // Changes are shown immediately, not only with the next frame
            val remaining = if (time != null) Long.MAX_VALUE else (end - now()).coerceAtLeast(1)
            val changed = withTimeoutOrNull(remaining) {
                snapshotFlow { currentEdit to currentPausedAt }.first { it != shownEdit to time }
            }
            if (time != null) {
                end = null
            } else if (changed == null || now() >= end) {
                position = (position + 1) % played.size
                end = null
            }
        }
    }

    val lineColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.4f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.large)
            // A color, so that black and white borders are visible
            .background(MaterialTheme.colorScheme.primaryContainer)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val position = awaitFirstDown().position
                    currentOnPress(Offset(position.x / size.width, position.y / size.height))
                }
            }
            .pointerInput(onDraw != null) {
                if (currentOnDraw != null) awaitEachGesture {
                    fun fraction(position: Offset) =
                        Offset(position.x / size.width, position.y / size.height)

                    val down = awaitFirstDown()
                    val points = mutableListOf(fraction(down.position))
                    currentOnDraw?.invoke(points.toList(), false)
                    drag(down.id) { change ->
                        change.consume()
                        // Fast movements contain several positions
                        change.historical.mapTo(points) { fraction(it.position) }
                        points += fraction(change.position)
                        currentOnDraw?.invoke(points.toList(), false)
                    }
                    // Where the finger was lifted
                    currentEvent.changes.firstOrNull { it.id == down.id }
                        ?.let { points += fraction(it.position) }
                    currentOnDraw?.invoke(points.toList(), true)
                } else
                // Zooming with two fingers does not turn the text by accident
                detectTransformGestures(panZoomLock = true) { _, pan, zoom, turn ->
                    currentOnTransform(Offset(pan.x / size.width, pan.y / size.height), zoom, turn)
                }
            }
            .drawWithContent {
                drawContent()
                // The edge of the sticker
                drawRoundRect(
                    lineColor,
                    cornerRadius = CornerRadius(24.dp.toPx()),
                    style = Stroke(
                        2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(8.dp.toPx(), 8.dp.toPx())
                        )
                    )
                )
                textArea?.let { drawFrame(it) }
            }
    ) {
        sticker?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = stringResource(R.string.preview),
                modifier = Modifier.fillMaxSize()
            )
        } ?: if (placeholder != null) {
            AsyncImage(placeholder, contentDescription = null, Modifier.fillMaxSize())
        } else {
            CircularWavyProgressIndicator()
        }
        if (textArea != null && sticker != null) RotationHandle(textArea, onTextRotated)
    }
}

/** Two colors, so that it is visible on every image. */
private fun DrawScope.drawFrame(area: TextArea) {
    val path = Path().apply {
        area.corners().forEachIndexed { index, (x, y) ->
            if (index == 0) moveTo(x * size.width, y * size.height)
            else lineTo(x * size.width, y * size.height)
        }
        close()
    }
    drawPath(path, Color.Black.copy(alpha = 0.5f), style = Stroke(3.dp.toPx()))
    drawPath(path, Color.White, style = Stroke(1.dp.toPx()))
}

/** A dot at the corner of the text. It is easier to use than two fingers on a small text. */
@Composable
private fun BoxScope.RotationHandle(area: TextArea, onRotated: (Float) -> Unit) {
    val currentArea by rememberUpdatedState(area)
    val currentOnRotated by rememberUpdatedState(onRotated)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val description = stringResource(R.string.turn_text)
    val touchSize = 48.dp
    val dotSize = 20.dp
    Layout(
        content = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(touchSize)
                    .onPlaced { coordinates = it }
                    .semantics { contentDescription = description }
                    .pointerInput(Unit) {
                        fun angleOf(position: Offset): Float? {
                            // The dot moves along with the finger
                            val dot = coordinates?.takeIf { it.isAttached } ?: return null
                            val parent = dot.parentLayoutCoordinates ?: return null
                            val point = parent.localPositionOf(dot, position)
                            val x = point.x - currentArea.centerX * parent.size.width
                            val y = point.y - currentArea.centerY * parent.size.height
                            return Math.toDegrees(atan2(y, x).toDouble()).toFloat()
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            val startAngle = angleOf(down.position) ?: return@awaitEachGesture
                            val startRotation = currentArea.rotation
                            drag(down.id) { change ->
                                change.consume()
                                angleOf(change.position)?.let {
                                    currentOnRotated((startRotation + it - startAngle).snapped())
                                }
                            }
                        }
                    }
            ) {
                Box(
                    Modifier
                        .size(dotSize)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .border(2.dp, Color.White, CircleShape)
                )
            }
        },
        modifier = Modifier.matchParentSize()
    ) { measurables, constraints ->
        val dot = measurables.single().measure(Constraints())
        val (width, height) = constraints.maxWidth to constraints.maxHeight
        layout(width, height) {
            val (x, y) = currentArea.corners()[2]
            // Always completely visible
            val margin = minOf(dotSize.toPx(), width.toFloat(), height.toFloat()) / 2
            dot.place(
                ((x * width).coerceIn(margin, width - margin) - dot.width / 2).roundToInt(),
                ((y * height).coerceIn(margin, height - margin) - dot.height / 2).roundToInt()
            )
        }
    }
}

/** Makes it easy to get straight texts. */
private fun Float.snapped(): Float {
    val rotation = asRotation()
    val straight = (rotation / 90).roundToInt() * 90f
    return if (abs(rotation - straight) < 4) straight else rotation.roundToInt().toFloat()
}

private fun now() = System.nanoTime() / 1_000_000
