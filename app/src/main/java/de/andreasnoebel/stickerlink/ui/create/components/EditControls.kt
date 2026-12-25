package de.andreasnoebel.stickerlink.ui.create.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import kotlin.math.roundToInt

private val LABEL_WIDTH = 72.dp
private const val MAX_PADDING = 96
private const val MAX_BORDER = 32
private const val SUGGESTED_BORDER = 8

private val COLORS = listOf(
    R.string.color_white to Color.White,
    R.string.color_black to Color.Black,
    R.string.color_red to Color(0xFFE53935),
    R.string.color_orange to Color(0xFFFB8C00),
    R.string.color_yellow to Color(0xFFFDD835),
    R.string.color_green to Color(0xFF43A047),
    R.string.color_teal to Color(0xFF00897B),
    R.string.color_blue to Color(0xFF1E88E5),
    R.string.color_purple to Color(0xFF8E24AA),
    R.string.color_pink to Color(0xFFEC407A)
)

@Composable
fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.width(LABEL_WIDTH)
        )
        // The value also changes from outside, for example when zooming with two fingers
        val state = remember(range) { SliderState(value, trackRange = range) }
        state.value = value
        Slider(
            state = state,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = label
                    stateDescription = valueText
                }
        )
        Text(
            valueText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 52.dp)
        )
    }
}

/** @param description of a color, in case there are several pickers on a screen */
@Composable
fun ColorPicker(
    selected: Int?,
    onColorPicked: (Int) -> Unit,
    isActive: Boolean = true,
    description: @Composable (color: String) -> String = { it },
    firstItem: @Composable () -> Unit = {}
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 8.dp)
    ) {
        firstItem()
        COLORS.forEach { (name, color) ->
            val isSelected = isActive && color.toArgb() == selected
            val label = description(stringResource(name))
            Surface(
                selected = isSelected,
                onClick = { onColorPicked(color.toArgb()) },
                shape = CircleShape,
                color = color,
                contentColor = if (color.luminance() > 0.5f) Color.Black else Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .size(40.dp)
                    .semantics { contentDescription = label }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSelected) Icon(
                        painterResource(R.drawable.ic_check), contentDescription = null
                    )
                }
            }
        }
        Spacer(Modifier.size(8.dp))
    }
}

/** Something to choose from that has a label in front, like [LabeledSlider]. */
@Composable
fun LabeledRow(label: String, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.width(LABEL_WIDTH)
        )
        content()
    }
}

/** Padding and border of a sticker. */
@Composable
fun FrameControls(edit: StickerEdit, onEditChanged: (StickerEdit) -> Unit) {
    LabeledSlider(
        stringResource(R.string.padding), "${edit.padding}",
        edit.padding.toFloat(), 0f..MAX_PADDING.toFloat()
    ) { onEditChanged(edit.copy(padding = it.roundToInt())) }
    LabeledSlider(
        stringResource(R.string.border), "${edit.borderWidth}",
        edit.borderWidth.toFloat(), 0f..MAX_BORDER.toFloat()
    ) { onEditChanged(edit.copy(borderWidth = it.roundToInt())) }

    ColorPicker(
        edit.borderColor,
        onColorPicked = {
            // Picking a color without having a border is meant to add one
            val width = if (edit.borderWidth == 0) SUGGESTED_BORDER else edit.borderWidth
            onEditChanged(edit.copy(borderColor = it, borderWidth = width))
        },
        isActive = edit.borderWidth > 0
    )
}
