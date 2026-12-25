package de.andreasnoebel.stickerlink.ui.create.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.libwebp.DrawnLine
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.ui.components.ConnectedButtons
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

private const val MIN_WIDTH = 2
private const val MAX_WIDTH = 80
private const val RED = 0xFFE53935.toInt()

/** What the finger draws with. */
@Serializable
data class Pen(val width: Int = 12, val color: Int = RED, val isEraser: Boolean = false)

/** Adds a line, or as much of it as there is space for. */
internal fun StickerEdit.withLine(points: List<Offset>, pen: Pen): StickerEdit {
    val line = points.thinned(minDistance = maxOf(0.005f, pen.width / 512f / 8))
        .take(DrawnLine.MAX_POINTS - drawnPoints)
        // Nothing far outside is visible
        .flatMap { listOf(it.x.coerceIn(-0.5f, 1.5f), it.y.coerceIn(-0.5f, 1.5f)) }
    if (line.isEmpty() || pen.isEraser && drawing.isEmpty()) return this
    return copy(drawing = drawing + DrawnLine(line, pen.width, pen.color, pen.isEraser))
}

/** Rounds to thousandths and leaves out points that are too close, because both need less space. */
internal fun List<Offset>.thinned(minDistance: Float): List<Offset> {
    val points = mutableListOf<Offset>()
    for (point in this) {
        val rounded =
            Offset((point.x * 1_000).roundToInt() / 1_000f, (point.y * 1_000).roundToInt() / 1_000f)
        if (points.isEmpty() || (rounded - points.last()).getDistance() >= minDistance) {
            points += rounded
        }
    }
    return points
}

@Composable
fun DrawControls(
    pen: Pen,
    onPenChanged: (Pen) -> Unit,
    hasDrawing: Boolean,
    isFull: Boolean,
    onClear: () -> Unit
) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        ConnectedButtons(
            labels = listOf(stringResource(R.string.pen), stringResource(R.string.eraser)),
            selectedIndex = if (pen.isEraser) 1 else 0,
            onSelected = { onPenChanged(pen.copy(isEraser = it == 1)) }
        )
        LabeledSlider(
            stringResource(R.string.line_width), "${pen.width}",
            pen.width.toFloat(), MIN_WIDTH.toFloat()..MAX_WIDTH.toFloat()
        ) { onPenChanged(pen.copy(width = it.roundToInt())) }
        LabeledRow(stringResource(R.string.color)) {
            ColorPicker(
                pen.color,
                // Picking a color is meant for drawing with it
                onColorPicked = { onPenChanged(pen.copy(color = it, isEraser = false)) },
                isActive = !pen.isEraser
            )
        }
        TextButton(onClick = onClear, enabled = hasDrawing, shapes = ButtonDefaults.shapes()) {
            Icon(painterResource(R.drawable.ic_delete), contentDescription = null)
            Text(stringResource(R.string.clear_drawing), Modifier.padding(start = 8.dp))
        }
        Text(
            stringResource(if (isFull) R.string.drawing_full else R.string.draw_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isFull) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
