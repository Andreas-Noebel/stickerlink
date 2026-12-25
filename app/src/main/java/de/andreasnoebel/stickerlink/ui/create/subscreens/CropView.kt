package de.andreasnoebel.stickerlink.ui.create.subscreens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.libwebp.ImageShape
import de.andreasnoebel.stickerlink.libwebp.StickerRenderer
import de.andreasnoebel.stickerlink.ui.create.components.thinned
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json

private val MARGIN = 24.dp
private val TOUCH_DISTANCE = 32.dp

/** Large photos can't be drawn on the screen as they are. */
private const val MAX_IMAGE_SIZE = 1_024

private val ShapeSaver = Saver<ImageShape, String>(
    save = { Json.encodeToString(it) }, restore = { Json.decodeFromString(it) }
)

/**
 * Chooses the part of an image that is used, on top of the editor.
 *
 * @param byHand draws around the part with a finger instead of using a rectangle
 */
@Composable
internal fun CropView(
    image: Bitmap,
    initialShape: ImageShape,
    byHand: Boolean,
    onDone: (ImageShape) -> Unit,
    onCancel: () -> Unit
) {
    var shape by rememberSaveable(stateSaver = ShapeSaver) { mutableStateOf(initialShape) }
    BackHandler(onBack = onCancel)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (byHand) R.string.cut_out else R.string.crop)) },
                navigationIcon = {
                    IconButton(onClick = onCancel, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.cancel))
                    }
                },
                actions = {
                    TextButton(
                        onClick = { shape = shape.wholeImage() }, enabled = !shape.isWholeImage,
                        shapes = ButtonDefaults.shapes()
                    ) { Text(stringResource(R.string.whole_image)) }
                    Button(
                        onClick = { onDone(shape) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                        shapes = ButtonDefaults.shapes()
                    ) { Text(stringResource(R.string.done)) }
                }
            )
        }
    ) { innerPadding ->
        Column(
            Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            CropArea(
                image, shape, onShapeChanged = { shape = it }, byHand,
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
            Text(
                stringResource(if (byHand) R.string.cut_out_hint else R.string.crop_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            )
        }
    }
}

@Composable
private fun CropArea(
    image: Bitmap,
    shape: ImageShape,
    onShapeChanged: (ImageShape) -> Unit,
    byHand: Boolean,
    modifier: Modifier
) {
    val shown = remember(image, shape.quarterTurns, shape.isMirrored) {
        StickerRenderer.shape(image.reduced(), shape.wholeImage()).asImageBitmap()
    }
    // Always the current values, because the gestures are not started again
    var currentShape by remember { mutableStateOf(shape) }
    currentShape = shape
    val line = remember { mutableStateListOf<Offset>() }
    val description = stringResource(R.string.original_image)

    Canvas(
        modifier
            .semantics { contentDescription = description }
            .pointerInput(shown, byHand) {
                awaitEachGesture {
                    val area = imageArea(
                        Size(size.width.toFloat(), size.height.toFloat()),
                        shown.width, shown.height, MARGIN.toPx()
                    )
                    fun fraction(position: Offset) = Offset(
                        ((position.x - area.left) / area.width).coerceIn(0f, 1f),
                        ((position.y - area.top) / area.height).coerceIn(0f, 1f)
                    )

                    val down = awaitFirstDown()
                    down.consume()
                    if (byHand) {
                        line += fraction(down.position)
                        drag(down.id) {
                            it.consume()
                            line += fraction(it.position)
                        }
                        currentShape.cutOut(line.toList())?.let(onShapeChanged)
                        line.clear()
                    } else {
                        val start = currentShape.partInView()
                        val sides = start.sidesAt(
                            fraction(down.position), TOUCH_DISTANCE.toPx() / area.width,
                            TOUCH_DISTANCE.toPx() / area.height
                        ) ?: return@awaitEachGesture
                        drag(down.id) {
                            it.consume()
                            val distance = it.position - down.position
                            val part = start.dragged(
                                sides, Offset(distance.x / area.width, distance.y / area.height)
                            )
                            onShapeChanged(currentShape.withPartInView(part))
                        }
                    }
                }
            }
    ) {
        val area = imageArea(size, shown.width, shown.height, MARGIN.toPx())
        drawImage(
            shown,
            dstOffset = IntOffset(area.left.roundToInt(), area.top.roundToInt()),
            dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt())
        )
        fun position(point: Offset) =
            Offset(area.left + point.x * area.width, area.top + point.y * area.height)

        if (line.isNotEmpty()) {
            val path = Path()
            line.forEachIndexed { index, point ->
                val (x, y) = position(point)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawLine(path)
            return@Canvas
        }
        val part = shape.partInView().let { Rect(position(it.topLeft), position(it.bottomRight)) }
        var selection = Path().apply { addRect(part) }
        if (shape.outline.isNotEmpty()) {
            val outline = shape.outline.chunked(2).flatMap { (x, y) -> shape.toView(x, y).toList() }
            val path = StickerRenderer.smoothPath(outline, area.width, area.height).asComposePath()
            path.translate(area.topLeft)
            selection = Path.combine(PathOperation.Intersect, selection, path)
        }
        if (!shape.isWholeImage) {
            val hidden = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(area)
                addPath(selection)
            }
            drawPath(hidden, Color.Black.copy(alpha = 0.6f))
            if (shape.outline.isNotEmpty()) drawLine(selection)
        }
        if (!byHand) drawHandles(part)
    }
}

/** Two colors, so that it is visible on every image. */
private fun DrawScope.drawLine(path: Path) {
    fun stroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(path, Color.Black.copy(alpha = 0.5f), style = stroke(5.dp.toPx()))
    drawPath(path, Color.White, style = stroke(3.dp.toPx()))
}

private fun DrawScope.drawHandles(part: Rect) {
    drawLine(Path().apply { addRect(part) })
    for (corner in listOf(part.topLeft, part.topRight, part.bottomLeft, part.bottomRight)) {
        drawCircle(Color.Black.copy(alpha = 0.5f), 10.dp.toPx(), corner)
        drawCircle(Color.White, 9.dp.toPx(), corner)
    }
}

private fun Bitmap.reduced(): Bitmap {
    val scale = MAX_IMAGE_SIZE / max(width, height).toFloat()
    return if (scale >= 1) this else Bitmap.createScaledBitmap(
        this, max((width * scale).toInt(), 1), max((height * scale).toInt(), 1), true
    )
}

/** As large as possible in the middle, with some space for touching the corners. */
private fun imageArea(space: Size, width: Int, height: Int, margin: Float): Rect {
    val scale = min((space.width - 2 * margin) / width, (space.height - 2 * margin) / height)
        .coerceAtLeast(0.001f)
    val size = Size(width * scale, height * scale)
    return Rect(Offset((space.width - size.width) / 2, (space.height - size.height) / 2), size)
}

/** The used rectangle as it is seen, as fractions of the turned image. */
internal fun ImageShape.partInView(): Rect {
    val (x1, y1) = toView(left, top)
    val (x2, y2) = toView(right, bottom)
    return Rect(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2))
}

internal fun ImageShape.withPartInView(part: Rect): ImageShape {
    val (x1, y1) = toOriginal(part.left, part.top)
    val (x2, y2) = toOriginal(part.right, part.bottom)
    return copy(
        left = min(x1, x2), top = min(y1, y2), right = max(x1, x2), bottom = max(y1, y2)
    )
}

/** Returns null for lines that are too short to go around something. */
internal fun ImageShape.cutOut(line: List<Offset>): ImageShape? {
    val points = line.thinned(minDistance = 0.005f)
    if (points.size < 3) return null
    val step = (points.size + ImageShape.MAX_POINTS - 1) / ImageShape.MAX_POINTS
    val used = points.filterIndexed { index, _ -> index % step == 0 }
    val part = Rect(
        used.minOf { it.x }, used.minOf { it.y }, used.maxOf { it.x }, used.maxOf { it.y }
    )
    if (part.width < ImageShape.MIN_SIZE || part.height < ImageShape.MIN_SIZE) return null
    return withPartInView(part).copy(
        outline = used.flatMap { toOriginal(it.x, it.y).toList() }
    )
}

/** Which sides of a rectangle are dragged. All of them move the whole rectangle. */
internal data class Sides(
    val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean
)

/** Returns null for a point that is neither at a side nor inside. */
internal fun Rect.sidesAt(point: Offset, distanceX: Float, distanceY: Float): Sides? {
    if (point.x !in left - distanceX..right + distanceX) return null
    if (point.y !in top - distanceY..bottom + distanceY) return null
    val toLeft = abs(point.x - left)
    val toRight = abs(point.x - right)
    val toTop = abs(point.y - top)
    val toBottom = abs(point.y - bottom)
    // Both sides are close if the rectangle is small
    val sides = Sides(
        left = toLeft <= distanceX && toLeft < toRight,
        top = toTop <= distanceY && toTop < toBottom,
        right = toRight <= distanceX && toRight <= toLeft,
        bottom = toBottom <= distanceY && toBottom <= toTop
    )
    return if (sides == Sides(false, false, false, false)) Sides(true, true, true, true) else sides
}

internal fun Rect.dragged(sides: Sides, distance: Offset): Rect {
    if (sides == Sides(true, true, true, true)) return translate(
        distance.x.coerceIn(-left, 1 - right), distance.y.coerceIn(-top, 1 - bottom)
    )
    // The part that has already been chosen can be smaller
    val minWidth = min(width, ImageShape.MIN_SIZE)
    val minHeight = min(height, ImageShape.MIN_SIZE)
    return Rect(
        left = if (sides.left) (left + distance.x).coerceIn(0f, right - minWidth) else left,
        top = if (sides.top) (top + distance.y).coerceIn(0f, bottom - minHeight) else top,
        right = if (sides.right) (right + distance.x).coerceIn(left + minWidth, 1f) else right,
        bottom = if (sides.bottom) (bottom + distance.y).coerceIn(top + minHeight, 1f) else bottom
    )
}
