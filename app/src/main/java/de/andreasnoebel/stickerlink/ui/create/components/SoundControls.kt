package de.andreasnoebel.stickerlink.ui.create.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.sound.SoundConverter
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundViewModel.SoundUiState
import kotlin.math.roundToLong

/** Chooses the part of a sound that is used for a sticker. */
@Composable
fun SoundControls(
    uiState: SoundUiState,
    onRangeChanged: (start: Long, end: Long) -> Unit,
    onWindowMoved: (start: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val range = uiState.range
    val window = uiState.window
    Column(modifier) {
        val state = remember(window) {
            RangeSliderState(
                range.start.toFloat(), range.end.toFloat(),
                trackRange = window.first.toFloat()..window.last.toFloat()
            )
        }
        // Both ends can move at once, and neither may pass the other one on the way
        if (range.start > state.endValue) state.endValue = range.end.toFloat()
        state.startValue = range.start.toFloat()
        state.endValue = range.end.toFloat()

        RangeSlider(
            state = state,
            onValueChange = { onRangeChanged(it.start.roundToLong(), it.endInclusive.roundToLong()) },
            startThumb = { TrimHandle() },
            endThumb = { TrimHandle() },
            track = { Waveform(uiState) },
            // The start is so close to the edge that moving it would go back otherwise
            modifier = Modifier.systemGestureExclusion()
        )
        Row(Modifier.padding(top = 12.dp)) {
            Text(
                stringResource(R.string.trim_range, range.start / 1000f, range.end / 1000f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(
                    R.string.sound_length, range.duration / 1000f,
                    SoundConverter.MAX_DURATION_MS / 1000f
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (uiState.hasWindow) {
            val label = stringResource(R.string.sound_position)
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 16.dp)
            )
            Slider(
                value = window.first.toFloat(),
                onValueChange = { onWindowMoved(it.roundToLong()) },
                valueRange = 0f..uiState.lastWindowStart.toFloat(),
                modifier = Modifier
                    .systemGestureExclusion()
                    .semantics { contentDescription = label }
            )
        }
    }
}

/** How loud the sound is, with everything pale that is left out. */
@Composable
private fun Waveform(uiState: SoundUiState) {
    val used = MaterialTheme.colorScheme.primary
    val unused = MaterialTheme.colorScheme.outlineVariant
    val line = MaterialTheme.colorScheme.onSurface
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(TRIM_HEIGHT)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        val window = uiState.window
        fun position(time: Long) =
            size.width * (time - window.first) / (window.last - window.first).coerceAtLeast(1)

        val left = position(uiState.range.start)
        val right = position(uiState.range.end)
        val step = size.width / uiState.peaks.size.coerceAtLeast(1)
        val width = step * 0.6f
        uiState.peaks.forEachIndexed { index, peak ->
            val center = (index + 0.5f) * step
            val height = (peak * size.height * 0.8f).coerceAtLeast(width)
            drawRoundRect(
                if (center in left..right) used else unused,
                Offset(center - width / 2, (size.height - height) / 2),
                Size(width, height), CornerRadius(width / 2)
            )
        }
        val border = 3.dp.toPx()
        drawRect(used, Offset(left, 0f), Size(right - left, border))
        drawRect(used, Offset(left, size.height - border), Size(right - left, border))
        uiState.position?.let {
            val shown = position(it).coerceIn(left, right)
            drawRect(line, Offset(shown - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
    }
}
