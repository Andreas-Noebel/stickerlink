package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.libwebp.DrawnLine
import de.andreasnoebel.stickerlink.libwebp.ImageFrame
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.StickerRenderer
import de.andreasnoebel.stickerlink.libwebp.StickerText
import de.andreasnoebel.stickerlink.ui.components.ConnectedButtons
import de.andreasnoebel.stickerlink.ui.components.sharedSticker
import de.andreasnoebel.stickerlink.ui.create.components.DrawControls
import de.andreasnoebel.stickerlink.ui.create.components.EditHistory
import de.andreasnoebel.stickerlink.ui.create.components.EditPreview
import de.andreasnoebel.stickerlink.ui.create.components.FrameControls
import de.andreasnoebel.stickerlink.ui.create.components.LabeledSlider
import de.andreasnoebel.stickerlink.ui.create.components.MAX_TEXT_SIZE
import de.andreasnoebel.stickerlink.ui.create.components.MIN_TEXT_SIZE
import de.andreasnoebel.stickerlink.ui.create.components.Pen
import de.andreasnoebel.stickerlink.ui.create.components.TextControls
import de.andreasnoebel.stickerlink.ui.create.components.TrimControls
import de.andreasnoebel.stickerlink.ui.create.components.asRotation
import de.andreasnoebel.stickerlink.ui.create.components.indexAt
import de.andreasnoebel.stickerlink.ui.create.components.withLine
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json

/**
 * Changes size, position, padding, border and text of a sticker, and the used part of an animation.
 *
 * @param frames of the original image, null while loading and empty if it can't be loaded
 * @param sticker how it looks before editing, shown while loading
 * @param onDone is also told whether padding and border should be used for all stickers
 */
@Composable
fun EditStickerSubScreen(
    initialEdit: StickerEdit,
    frames: List<ImageFrame>?,
    sticker: File? = null,
    onDone: (edit: StickerEdit, frameForAll: Boolean) -> Unit = { _, _ -> },
    onNavigateBack: () -> Unit = {}
) {
    val history = rememberSaveable(saver = EditHistory.Saver) { EditHistory(initialEdit) }
    val edit = history.edit
    val tabs = if (frames.orEmpty().size > 1) EditTab.entries else EditTab.entries - EditTab.TRIM
    var selectedTab by rememberSaveable { mutableStateOf(EditTab.IMAGE) }
    val tab = selectedTab.takeIf { it in tabs } ?: EditTab.IMAGE
    var shownTime by remember { mutableIntStateOf(0) }
    var draggedTime by remember { mutableStateOf<Int?>(null) }
    var selectedText by rememberSaveable { mutableIntStateOf(0) }
    // Undoing can remove texts. Touches need the current value, even before the next recomposition.
    fun currentTextIndex() = selectedText.coerceAtMost(history.edit.texts.lastIndex)
    val textIndex = currentTextIndex()
    val textArea = remember(edit.texts[textIndex]) { StickerRenderer.areaOf(edit.texts[textIndex]) }
    var frameForAll by rememberSaveable { mutableStateOf(false) }
    var pen by rememberSaveable(stateSaver = PenSaver) { mutableStateOf(Pen()) }
    var currentLine by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var cropByHand by rememberSaveable { mutableStateOf<Boolean?>(null) }

    val byHand = cropByHand
    if (byHand != null && !frames.isNullOrEmpty()) {
        CropView(
            frames[frames.indexAt(edit.trim.start)].image, edit.shape, byHand,
            onDone = {
                if (it != edit.shape) history.change(edit.withPartOf(it), isSingleStep = true)
                cropByHand = null
            },
            onCancel = { cropByHand = null }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_edit_sticker)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = history::undo, enabled = history.canUndo,
                        shapes = IconButtonDefaults.shapes()
                    ) { Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo)) }
                    ResetMenu(
                        enabled = edit != StickerEdit(),
                        onReset = { history.change(StickerEdit()) }
                    )
                    Button(
                        onClick = { onDone(edit.withoutBlankTexts(), frameForAll) },
                        enabled = !frames.isNullOrEmpty(),
                        modifier = Modifier.padding(horizontal = 8.dp),
                        shapes = ButtonDefaults.shapes()
                    ) { Text(stringResource(R.string.done)) }
                }
            )
        }
    ) { innerPadding ->
        val preview: @Composable (Modifier) -> Unit = { modifier ->
            if (frames?.isEmpty() == true) {
                Text(
                    stringResource(R.string.sticker_not_editable),
                    textAlign = TextAlign.Center,
                    modifier = modifier.padding(32.dp)
                )
            } else {
                EditPreview(
                    frames, if (currentLine.isEmpty()) edit else edit.withLine(currentLine, pen),
                    onTransform = { pan, zoom, turn ->
                        // There can be several movements until the next recomposition
                        val current = history.edit
                        val image = frames?.firstOrNull()?.image
                        if (image != null) when (tab) {
                            EditTab.IMAGE -> {
                                val (width, height) =
                                    current.shape.sizeOf(image.width, image.height)
                                history.change(current.transformedBy(pan, zoom, width, height))
                            }

                            EditTab.TEXT -> history.change(
                                current.changeText(currentTextIndex()) {
                                    it.transformedBy(pan, zoom, turn)
                                }
                            )

                            EditTab.DRAW, EditTab.TRIM -> {}
                        }
                    },
                    modifier.sharedSticker(sticker?.path),
                    placeholder = sticker,
                    pausedAt = draggedTime,
                    onFrameShown = { shownTime = it },
                    textArea = textArea.takeIf { tab == EditTab.TEXT },
                    onPress = { position ->
                        if (tab == EditTab.TEXT) {
                            val texts = history.edit.texts
                            val pressed = texts.indices.filter {
                                StickerRenderer.areaOf(texts[it])
                                    ?.contains(position.x, position.y, margin = 0.02f) == true
                            }
                            // The selected text can also be moved if another one covers it
                            if (currentTextIndex() !in pressed) {
                                pressed.lastOrNull()?.let { selectedText = it }
                            }
                        }
                    },
                    onTextRotated = { rotation ->
                        history.change(history.edit.changeText(currentTextIndex()) {
                            StickerRenderer.keepInside(it.copy(rotation = rotation))
                        })
                    },
                    onDraw = if (tab != EditTab.DRAW) null else { points, isFinished ->
                        if (isFinished) {
                            history.change(history.edit.withLine(points, pen), isSingleStep = true)
                        }
                        currentLine = if (isFinished) emptyList() else points
                    }
                )
            }
        }
        val controls: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier) {
                ConnectedButtons(
                    labels = tabs.map { stringResource(it.label) },
                    selectedIndex = tabs.indexOf(tab),
                    onSelected = { selectedTab = tabs[it] },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    role = Role.Tab
                )
                when (tab) {
                    EditTab.IMAGE -> ImageControls(
                        edit, onEditChanged = history::change,
                        shapeButtons = {
                            ShapeButtons(
                                isEnabled = !frames.isNullOrEmpty(),
                                onCrop = { cropByHand = false },
                                onCutOut = { cropByHand = true },
                                onTurn = { history.change(edit.turned(), isSingleStep = true) },
                                onMirror = { history.change(edit.mirrored(), isSingleStep = true) }
                            )
                        },
                        frameForAll, onFrameForAllChanged = { frameForAll = it }
                    )

                    EditTab.TEXT -> TextControls(
                        edit.texts, textIndex, onSelected = { selectedText = it },
                        onTextsChanged = { history.change(edit.withTexts(it)) }
                    )

                    EditTab.DRAW -> DrawControls(
                        pen, onPenChanged = { pen = it },
                        hasDrawing = edit.drawing.isNotEmpty(),
                        isFull = edit.drawnPoints >= DrawnLine.MAX_POINTS,
                        onClear = {
                            history.change(edit.copy(drawing = emptyList()), isSingleStep = true)
                        }
                    )

                    EditTab.TRIM -> TrimControls(
                        frames.orEmpty(), edit.trim, { shownTime },
                        onTrimChanged = { history.change(edit.copy(trim = it)) },
                        onDrag = { draggedTime = it }
                    )
                }
            }
        }

        BoxWithConstraints(
            Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .fillMaxSize()
        ) {
            // The keyboard must not change the layout, because the text field would lose its focus
            if (maxWidth > maxHeight) {
                Row(Modifier.imePadding()) {
                    preview(Modifier.padding(16.dp).weight(1f, fill = false))
                    controls(Modifier.weight(1f))
                }
            } else {
                BoxWithConstraints(Modifier.imePadding()) {
                    val previewSize = maxHeight / 2
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        preview(
                            Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .widthIn(max = previewSize)
                        )
                        controls(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private val PenSaver = Saver<Pen, String>(
    save = { Json.encodeToString(it) }, restore = { Json.decodeFromString(it) }
)

private enum class EditTab(@StringRes val label: Int) {
    IMAGE(R.string.image), TEXT(R.string.text), DRAW(R.string.draw), TRIM(R.string.trim)
}

@Composable
private fun ResetMenu(enabled: Boolean, onReset: () -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }, shapes = IconButtonDefaults.shapes()) {
            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.reset)) },
                enabled = enabled,
                onClick = {
                    isOpen = false
                    onReset()
                }
            )
        }
    }
}

/** Keeps a part of the image within the sticker, so that it can't get lost. */
internal fun StickerEdit.transformedBy(
    pan: Offset, zoom: Float, imageWidth: Int, imageHeight: Int
): StickerEdit {
    val newZoom = (this.zoom * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
    val space = 1 - 2f * (padding + borderWidth) / 512
    val longestSide = max(imageWidth, imageHeight).toFloat()
    val limitX = 0.4f + newZoom * imageWidth / longestSide / 2
    val limitY = 0.4f + newZoom * imageHeight / longestSide / 2
    // Zooming keeps the center of the sticker in place
    val growth = newZoom / this.zoom
    return copy(
        zoom = newZoom,
        offsetX = (offsetX * growth + pan.x / space).coerceIn(-limitX, limitX),
        offsetY = (offsetY * growth + pan.y / space).coerceIn(-limitY, limitY)
    )
}

private fun StickerEdit.changeText(index: Int, change: (StickerText) -> StickerText) =
    withTexts(texts.mapIndexed { i, text -> if (i == index) change(text) else text })

internal fun StickerText.transformedBy(pan: Offset, zoom: Float, turn: Float = 0f) = if (content.isBlank()) this
else StickerRenderer.keepInside(
    copy(
        size = (size * zoom).roundToInt().coerceIn(MIN_TEXT_SIZE, MAX_TEXT_SIZE),
        rotation = (rotation + turn).asRotation(),
        centerX = centerX + pan.x,
        centerY = centerY + pan.y
    )
)

private const val MIN_ZOOM = 0.5f
private const val MAX_ZOOM = 3f

@Composable
private fun ShapeButtons(
    isEnabled: Boolean,
    onCrop: () -> Unit,
    onCutOut: () -> Unit,
    onTurn: () -> Unit,
    onMirror: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        for ((icon, label, onClick) in listOf(
            Triple(R.drawable.ic_crop, R.string.crop, onCrop),
            Triple(R.drawable.ic_content_cut, R.string.cut_out, onCutOut),
            Triple(R.drawable.ic_rotate_90_degrees_cw, R.string.turn, onTurn),
            Triple(R.drawable.ic_flip, R.string.mirror, onMirror)
        )) {
            FilledTonalButton(
                onClick = onClick,
                enabled = isEnabled,
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painterResource(icon), contentDescription = null)
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageControls(
    edit: StickerEdit,
    onEditChanged: (StickerEdit) -> Unit,
    shapeButtons: @Composable () -> Unit,
    frameForAll: Boolean,
    onFrameForAllChanged: (Boolean) -> Unit
) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        shapeButtons()
        LabeledSlider(
            stringResource(R.string.sticker_size),
            stringResource(R.string.percent, (edit.zoom * 100).roundToInt()),
            edit.zoom * 100, MIN_ZOOM * 100..MAX_ZOOM * 100
        ) {
            // The image is moved as well, so that the same part stays in the middle
            val zoom = it.roundToInt() / 100f
            val growth = zoom / edit.zoom
            onEditChanged(
                edit.copy(
                    zoom = zoom, offsetX = edit.offsetX * growth, offsetY = edit.offsetY * growth
                )
            )
        }
        FrameControls(edit, onEditChanged)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    frameForAll, role = Role.Switch, onValueChange = onFrameForAllChanged
                )
                .padding(vertical = 12.dp)
        ) {
            Text(
                stringResource(R.string.frame_for_all),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp)
            )
            Switch(checked = frameForAll, onCheckedChange = null)
        }
    }
}

@Preview
@Composable
private fun PreviewEditSticker() {
    EditStickerSubScreen(StickerEdit(borderWidth = 8), frames = null)
}
