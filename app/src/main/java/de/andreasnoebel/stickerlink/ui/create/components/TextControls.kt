package de.andreasnoebel.stickerlink.ui.create.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.StickerFont
import de.andreasnoebel.stickerlink.libwebp.StickerRenderer
import de.andreasnoebel.stickerlink.libwebp.StickerText
import kotlin.math.abs
import kotlin.math.roundToInt

const val MIN_TEXT_SIZE = 24
const val MAX_TEXT_SIZE = 200
private const val MAX_TEXT_LENGTH = 100

private val NEW_POSITIONS = listOf(0.15f, 0.85f, 0.5f)

/** Where a new text covers the others the least. */
internal fun newTextPosition(texts: List<StickerText>) =
    NEW_POSITIONS.maxBy { y -> texts.minOf { abs(it.centerY - y) } }

/** Any angle in degrees as a value from -180 to 180. */
internal fun Float.asRotation() = (this + 180).mod(360f) - 180

/** Changes the texts of a sticker. One of them is selected, which can also be a blank one. */
@Composable
fun TextControls(
    texts: List<StickerText>,
    selectedIndex: Int,
    onSelected: (index: Int) -> Unit,
    onTextsChanged: (List<StickerText>) -> Unit
) {
    val text = texts[selectedIndex]
    fun change(newText: StickerText) = onTextsChanged(
        texts.mapIndexed { index, old -> if (index == selectedIndex) newText else old }
    )
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        OutlinedTextField(
            value = text.content,
            onValueChange = { change(text.copy(content = it.take(MAX_TEXT_LENGTH))) },
            label = { Text(stringResource(R.string.text_on_sticker)) },
            trailingIcon = if (texts.size == 1 && text.content.isEmpty()) null else {
                {
                    IconButton(onClick = {
                        onTextsChanged(texts.filterIndexed { index, _ -> index != selectedIndex })
                        onSelected((selectedIndex - 1).coerceAtLeast(0))
                    }) {
                        Icon(
                            painterResource(R.drawable.ic_delete),
                            stringResource(R.string.remove_text)
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        TextSelection(
            texts, selectedIndex, onSelected,
            onAdd = {
                onTextsChanged(
                    texts + text.copy(
                        content = "", rotation = 0f,
                        centerX = 0.5f, centerY = newTextPosition(texts)
                    )
                )
                onSelected(texts.size)
            }
        )
        LabeledRow(stringResource(R.string.font)) {
            FontPicker(text.font, onFontPicked = {
                change(StickerRenderer.keepInside(text.copy(font = it)))
            })
        }
        LabeledSlider(
            stringResource(R.string.sticker_size), "${text.size}",
            text.size.toFloat(), MIN_TEXT_SIZE.toFloat()..MAX_TEXT_SIZE.toFloat()
        ) { change(text.copy(size = it.roundToInt())) }
        LabeledSlider(
            stringResource(R.string.rotation),
            stringResource(R.string.degrees, text.rotation.roundToInt()),
            text.rotation, -180f..180f
        ) { change(text.copy(rotation = it.roundToInt().toFloat())) }
        LabeledRow(stringResource(R.string.color)) {
            ColorPicker(text.color, onColorPicked = { change(text.copy(color = it)) })
        }
        LabeledRow(stringResource(R.string.outline)) {
            ColorPicker(
                text.outlineColor,
                onColorPicked = { change(text.copy(outlineColor = it)) },
                description = { stringResource(R.string.outline_color, it) },
                firstItem = {
                    AutomaticColor(text.outlineColor == null) {
                        change(text.copy(outlineColor = null))
                    }
                }
            )
        }
        Text(
            stringResource(R.string.text_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TextSelection(
    texts: List<StickerText>, selectedIndex: Int, onSelected: (Int) -> Unit, onAdd: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        if (texts.size > 1) texts.forEachIndexed { index, text ->
            val name = text.content.trim().replace('\n', ' ')
                .ifEmpty { stringResource(R.string.new_text) }
            FilterChip(
                selected = index == selectedIndex,
                onClick = { onSelected(index) },
                label = {
                    Text(
                        if (name.length > 12) name.take(11) + "…" else name,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
        TextButton(
            onClick = onAdd,
            enabled = texts.size < StickerEdit.MAX_TEXTS && texts.none { it.content.isBlank() }
        ) {
            Icon(
                painterResource(R.drawable.ic_add), contentDescription = null, Modifier.size(18.dp)
            )
            Text(stringResource(R.string.add_text), Modifier.padding(start = 8.dp))
        }
    }
}

@get:StringRes
private val StickerFont.label
    get() = when (this) {
        StickerFont.BOLD -> R.string.font_bold
        StickerFont.COMIC -> R.string.font_comic
        StickerFont.HANDWRITING -> R.string.font_handwriting
        StickerFont.TYPEWRITER -> R.string.font_typewriter
    }

@Composable
private fun FontPicker(selected: StickerFont, onFontPicked: (StickerFont) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        StickerFont.entries.forEach { font ->
            FilterChip(
                selected = font == selected,
                onClick = { onFontPicked(font) },
                label = {
                    Text(
                        stringResource(font.label),
                        fontFamily = font.resource?.let { FontFamily(Font(it)) },
                        fontWeight = if (font.resource == null) FontWeight.Bold else null
                    )
                }
            )
        }
    }
}

@Composable
private fun AutomaticColor(isSelected: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.outline_color, stringResource(R.string.automatic))
    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = CircleShape,
        color = if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .size(40.dp)
            .semantics { contentDescription = description }
    ) {
        Box(contentAlignment = Alignment.Center) { Text("A") }
    }
}
