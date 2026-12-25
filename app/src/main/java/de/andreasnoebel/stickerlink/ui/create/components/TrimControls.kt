package de.andreasnoebel.stickerlink.ui.create.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.libwebp.ImageFrame
import de.andreasnoebel.stickerlink.libwebp.StickerTrim
import de.andreasnoebel.stickerlink.libwebp.StickerTrim.Companion.total
import de.andreasnoebel.stickerlink.ui.components.ConnectedButtons
import java.text.NumberFormat
import kotlin.math.roundToInt

private val SPEEDS = listOf(0.5f, 1f, 1.5f, 2f)
private const val THUMBNAILS = 8
internal val TRIM_HEIGHT = 56.dp

/**
 * Chooses the part of an animation and its speed.
 *
 * @param shownTime of the preview in the original animation, in milliseconds
 * @param onDrag called with the time that is being chosen, and with null at the end
 */
@Composable
fun TrimControls(
    frames: List<ImageFrame>,
    trim: StickerTrim,
    shownTime: () -> Int,
    onTrimChanged: (StickerTrim) -> Unit,
    onDrag: (time: Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val total = remember(frames) { frames.map { it.duration }.total() }
    val end = trim.endIn(total)
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        val state = remember(total) {
            RangeSliderState(trim.start.toFloat(), end.toFloat(), trackRange = 0f..total.toFloat())
        }
        // Both ends can move at once, and neither may pass the other one on the way
        if (trim.start > state.endValue) state.endValue = end.toFloat()
        state.startValue = trim.start.toFloat()
        state.endValue = end.toFloat()

        RangeSlider(
            state = state,
            onValueChange = {
                val changed = trim.withRange(
                    it.start.roundToInt(), it.endInclusive.roundToInt(), total
                )
                val movesStart = it.start.roundToInt() != trim.start
                onTrimChanged(changed)
                onDrag(if (movesStart) changed.start else changed.endIn(total) - 1)
            },
            onValueChangeFinished = { onDrag(null) },
            startThumb = { TrimHandle() },
            endThumb = { TrimHandle() },
            track = { Thumbnails(frames, total, trim.start, end, shownTime) },
            // The start is so close to the edge that moving it would go back otherwise
            modifier = Modifier.systemGestureExclusion()
        )
        Row {
            Text(
                stringResource(R.string.trim_range, trim.start / 1000f, end / 1000f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(
                    R.string.trim_length, trim.durationIn(total) / 1000f,
                    StickerTrim.MAX_DURATION / 1000
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.speed),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(end = 16.dp)
            )
            val format = remember { NumberFormat.getInstance() }
            ConnectedButtons(
                labels = SPEEDS.map { "${format.format(it)}×" },
                selectedIndex = SPEEDS.indexOf(trim.speed),
                onSelected = { onTrimChanged(trim.copy(speed = SPEEDS[it])) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun TrimHandle() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(16.dp, TRIM_HEIGHT)
            .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
    ) {
        Box(
            Modifier
                .size(2.dp, 20.dp)
                .background(MaterialTheme.colorScheme.onPrimary, CircleShape)
        )
    }
}

/** Pictures of the whole animation, with everything darkened that is left out. */
@Composable
private fun Thumbnails(
    frames: List<ImageFrame>,
    total: Int,
    start: Int,
    end: Int,
    shownTime: () -> Int
) {
    val images = remember(frames) {
        List(THUMBNAILS) { index ->
            val time = ((index + 0.5) / THUMBNAILS * total).roundToInt()
            frames[frames.indexAt(time)].image.asImageBitmap()
        }
    }
    val hidden = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
    val line = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .height(TRIM_HEIGHT)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .drawWithContent {
                drawContent()
                fun position(time: Int) = size.width * time / total
                val left = position(start)
                val right = position(end)
                drawRect(hidden, size = Size(left, size.height))
                drawRect(hidden, Offset(right, 0f), Size(size.width - right, size.height))
                val width = 3.dp.toPx()
                drawRect(line, Offset(left, 0f), Size(right - left, width))
                drawRect(line, Offset(left, size.height - width), Size(right - left, width))
                val shown = position(shownTime().coerceIn(start, end))
                drawRect(Color.White, Offset(shown - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
            }
    ) {
        images.forEach {
            Image(
                it, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

/** The image that is shown at a time of the original animation. */
internal fun List<ImageFrame>.indexAt(time: Int): Int {
    var end = 0L
    return indexOfFirst {
        end += it.duration
        time < end
    }.takeIf { it != -1 } ?: lastIndex
}
