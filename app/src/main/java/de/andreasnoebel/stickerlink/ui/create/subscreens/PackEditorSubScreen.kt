package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.components.sharedSticker
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.CreationUiState
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.Metadata
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.PendingImport
import de.andreasnoebel.stickerlink.ui.create.components.ImportFromUrlDialog
import de.andreasnoebel.stickerlink.ui.create.components.MetadataSheet
import de.andreasnoebel.stickerlink.ui.create.components.PendingStickerTile
import de.andreasnoebel.stickerlink.ui.create.components.ReorderState
import de.andreasnoebel.stickerlink.ui.create.components.SaveReminderDialog
import de.andreasnoebel.stickerlink.ui.create.components.StickerActionsSheet
import de.andreasnoebel.stickerlink.ui.create.components.StickerPackNameField
import de.andreasnoebel.stickerlink.ui.create.components.StickerTile
import de.andreasnoebel.stickerlink.ui.create.components.TrayIconSheet
import de.andreasnoebel.stickerlink.ui.create.components.dragToReorder
import de.andreasnoebel.stickerlink.ui.create.components.rememberReorderState
import java.io.File
import kotlinx.coroutines.launch

/** Creates or edits a sticker pack: tray icon, name and stickers on one screen. */
@Composable
fun PackEditorSubScreen(
    uiState: CreationUiState,
    isEditing: Boolean,
    onNameChanged: (String) -> Unit = {},
    onMetadataChanged: (Metadata) -> Unit = {},
    onTrayIconPicked: (File) -> Unit = {},
    onRemoveSticker: (File) -> Unit = {},
    onRestoreSticker: (File, Int) -> Unit = { _, _ -> },
    onMoveSticker: (sticker: File, target: File) -> Unit = { _, _ -> },
    onCancelImport: (PendingImport) -> Unit = {},
    onEditSticker: (File) -> Unit = {},
    onPickEmojis: (File) -> Unit = {},
    onPickSound: (File) -> Unit = {},
    onFailedEditsShown: () -> Unit = {},
    onAddFromLocalDevice: () -> Unit = {},
    onAddFromSevenTv: () -> Unit = {},
    onAddFromURL: (String) -> Unit = {},
    onSaveClicked: () -> Unit = {},
    onClose: () -> Unit = {}
) {
    var showMetadata by rememberSaveable { mutableStateOf(false) }
    var showTrayIconSheet by rememberSaveable { mutableStateOf(false) }
    var showImportFromUrl by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var selectedSticker by remember { mutableStateOf<File?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val removedMessage = stringResource(R.string.sticker_removed)
    val undoLabel = stringResource(R.string.undo)

    val removeSticker: (File) -> Unit = { sticker ->
        val index = uiState.stickers.indexOf(sticker)
        onRemoveSticker(sticker)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                removedMessage, undoLabel, duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                onRestoreSticker(sticker, index)
            }
        }
    }

    if (uiState.failedEdits > 0) {
        val message = pluralStringResource(
            R.plurals.edit_failed, uiState.failedEdits, uiState.failedEdits
        )
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Long)
            onFailedEditsShown()
        }
    }

    BackHandler(enabled = uiState.hasUnsavedChanges) { showDiscardDialog = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = {
                        if (uiState.hasUnsavedChanges) showDiscardDialog = true else onClose()
                    }, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close))
                    }
                },
                actions = {
                    Button(
                        onClick = onSaveClicked, enabled = uiState.canSave,
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Text(stringResource(if (isEditing) R.string.save else R.string.create))
                    }
                    MoreMenu(onShowMetadata = { showMetadata = true })
                }
            )
        },
        bottomBar = {
            SourceBar(
                enabled = uiState.freeSlots > 0,
                onAddFromLocalDevice = onAddFromLocalDevice,
                onAddFromSevenTv = onAddFromSevenTv,
                onAddFromURL = { showImportFromUrl = true }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        val packHeader: @Composable () -> Unit = {
            PackHeader(
                uiState = uiState,
                onTrayIconClicked = { showTrayIconSheet = true },
                onNameChanged = onNameChanged
            )
        }
        val gridState = rememberLazyGridState()
        val stickersByKey = uiState.stickers.associateBy { it.path }
        val reorderState = rememberReorderState(
            gridState,
            isMovable = { it in stickersByKey },
            onMove = { key, target ->
                val sticker = stickersByKey[key]
                val targetSticker = stickersByKey[target]
                if (sticker != null && targetSticker != null) onMoveSticker(sticker, targetSticker)
            }
        )
        val stickers: LazyGridScope.() -> Unit = {
            stickerItems(
                stickers = uiState.stickers,
                stickersWithSound = uiState.sounds.keys,
                processedStickers = uiState.processedStickers,
                pendingImports = uiState.pendingImports,
                reorderState = reorderState,
                onStickerClicked = { selectedSticker = it },
                onMoveSticker = onMoveSticker,
                onCancelImport = onCancelImport
            )
        }

        BoxWithConstraints(
            Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .fillMaxSize()
        ) {
            if (maxWidth >= TWO_PANE_MIN_WIDTH) {
                Row {
                    Box(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    ) { packHeader() }
                    StickerGrid(gridState, Modifier.weight(1f), stickers)
                }
            } else {
                StickerGrid(gridState) {
                    item(key = "header", span = { GridItemSpan(maxLineSpan) }) { packHeader() }
                    stickers()
                }
            }
        }
    }

    if (showMetadata) {
        MetadataSheet(uiState.metadata, onMetadataChanged, onDismiss = { showMetadata = false })
    }
    selectedSticker?.let { sticker ->
        StickerActionsSheet(
            sticker = sticker,
            onDismiss = { selectedSticker = null },
            emojis = uiState.emojis[sticker].orEmpty(),
            onEdit = { onEditSticker(sticker) },
            hasSound = sticker in uiState.sounds,
            onPickEmojis = { onPickEmojis(sticker) },
            onPickSound = { onPickSound(sticker) },
            onUseAsTrayIcon = { onTrayIconPicked(sticker) },
            onRemove = { removeSticker(sticker) }
        )
    }
    if (showTrayIconSheet) {
        TrayIconSheet(
            stickers = uiState.stickers,
            onDismiss = { showTrayIconSheet = false },
            onPicked = onTrayIconPicked
        )
    }
    if (showImportFromUrl) {
        ImportFromUrlDialog(
            onDownloadRequested = {
                showImportFromUrl = false
                onAddFromURL(it)
            },
            onDismissRequested = { showImportFromUrl = false }
        )
    }
    if (showDiscardDialog) {
        SaveReminderDialog(
            abort = { showDiscardDialog = false },
            confirm = {
                showDiscardDialog = false
                onClose()
            }
        )
    }
}

private val TWO_PANE_MIN_WIDTH = 600.dp

@Composable
private fun StickerGrid(
    state: LazyGridState,
    modifier: Modifier = Modifier,
    content: LazyGridScope.() -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(96.dp),
        state = state,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(16.dp),
        modifier = modifier.fillMaxSize(),
        content = content
    )
}

private fun LazyGridScope.stickerItems(
    stickers: List<File>,
    stickersWithSound: Set<File>,
    processedStickers: Set<File>,
    pendingImports: List<PendingImport>,
    reorderState: ReorderState,
    onStickerClicked: (File) -> Unit,
    onMoveSticker: (sticker: File, target: File) -> Unit,
    onCancelImport: (PendingImport) -> Unit
) {
    itemsIndexed(stickers, key = { _, sticker -> sticker.path }) { index, sticker ->
        val isLifted = reorderState.isLifted(sticker.path)
        val scale by animateFloatAsState(if (sticker.path == reorderState.draggedKey) 1.1f else 1f)
        val moveActions = listOfNotNull(
            stickers.getOrNull(index - 1)?.let { stringResource(R.string.move_forward) to it },
            stickers.getOrNull(index + 1)?.let { stringResource(R.string.move_back) to it }
        ).map { (label, target) ->
            CustomAccessibilityAction(label) { onMoveSticker(sticker, target); true }
        }
        StickerTile(
            sticker = sticker,
            contentDescription = stringResource(R.string.sticker_position, index + 1),
            onClick = { onStickerClicked(sticker) },
            isProcessing = sticker in processedStickers,
            hasSound = sticker in stickersWithSound,
            imageModifier = Modifier
                .sharedSticker(sticker.path)
                .dragToReorder(reorderState, sticker.path),
            modifier = Modifier
                .zIndex(if (isLifted) 1f else 0f)
                .then(if (isLifted) Modifier else Modifier.animateItem())
                .graphicsLayer {
                    val offset = reorderState.offsetOf(sticker.path)
                    translationX = offset.x
                    translationY = offset.y
                    scaleX = scale
                    scaleY = scale
                }
                .semantics { customActions = moveActions }
        )
    }
    items(pendingImports, key = { it.id }) {
        PendingStickerTile(
            preview = it.preview,
            onCancel = { onCancelImport(it) },
            modifier = Modifier.animateItem()
        )
    }
}

@Composable
private fun PackHeader(
    uiState: CreationUiState,
    onTrayIconClicked: () -> Unit,
    onNameChanged: (String) -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        TrayIcon(uiState.stickerTrayIcon, enabled = uiState.stickers.isNotEmpty(), onTrayIconClicked)
        Spacer(Modifier.size(8.dp))
        StickerPackNameField(uiState.stickerPackName, uiState.suggestedName, onNameChanged)
        Text(
            hint(uiState),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
private fun TrayIcon(trayIcon: File?, enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.title_pick_tray_icon)
    Box {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(96.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (trayIcon == null) {
                    Icon(
                        painterResource(R.drawable.ic_emoji_emotions),
                        description,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(48.dp)
                    )
                } else {
                    AsyncImage(
                        model = trayIcon,
                        contentDescription = description,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                    )
                }
            }
        }
        if (enabled) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(4.dp, 4.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_edit),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(6.dp)
                        .size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MoreMenu(onShowMetadata: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, shapes = IconButtonDefaults.shapes()) {
            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.setting_default_metadata)) },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_person), contentDescription = null)
                },
                onClick = {
                    expanded = false
                    onShowMetadata()
                }
            )
        }
    }
}

/** Everything stickers can be added from. */
@Composable
private fun SourceBar(
    enabled: Boolean,
    onAddFromLocalDevice: () -> Unit,
    onAddFromSevenTv: () -> Unit,
    onAddFromURL: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        SourceButton(
            stringResource(R.string.import_device),
            painterResource(R.drawable.ic_photo_library),
            enabled, onAddFromLocalDevice, Modifier.weight(1f)
        )
        SourceButton(
            stringResource(R.string.import_seven_tv),
            painterResource(R.drawable.seventv_icon),
            enabled, onAddFromSevenTv, Modifier.weight(1f)
        )
        SourceButton(
            stringResource(R.string.import_url),
            painterResource(R.drawable.ic_link),
            enabled, onAddFromURL, Modifier.weight(1f)
        )
    }
}

@Composable
private fun SourceButton(
    text: String,
    icon: Painter,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(
            shape = MaterialTheme.shapes.large, pressedShape = MaterialTheme.shapes.small
        ),
        contentPadding = PaddingValues(12.dp),
        modifier = modifier
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, Modifier.size(24.dp))
            Text(text, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Tells the user what is still missing before the pack can be saved. */
@Composable
private fun hint(uiState: CreationUiState): String {
    val pending = uiState.pendingImports.size
    val processed = uiState.processedStickers.size
    val missing = uiState.missingStickers
    val surplus = uiState.surplusStickers
    return when {
        pending > 0 -> pluralStringResource(R.plurals.hint_importing, pending, pending)
        processed > 0 -> pluralStringResource(R.plurals.hint_editing, processed, processed)
        missing > 0 -> pluralStringResource(R.plurals.hint_add_stickers, missing, missing)
        surplus > 0 -> pluralStringResource(R.plurals.hint_remove_stickers, surplus, surplus)
        uiState.effectiveName.isBlank() -> stringResource(R.string.hint_enter_name)
        uiState.stickerTrayIcon == null -> stringResource(R.string.hint_pick_tray_icon)
        else -> stringResource(
            R.string.hint_reorder, uiState.stickers.size, StickerCreationViewModel.MAX_STICKERS
        )
    }
}

@Preview
@Composable
private fun PreviewCreate() {
    PackEditorSubScreen(CreationUiState(), isEditing = false)
}

@Preview(widthDp = 800, heightDp = 360)
@Composable
private fun PreviewEditLandscape() {
    PackEditorSubScreen(
        CreationUiState(stickerPackName = "Pack", stickers = List(12) { File("$it") }),
        isEditing = true
    )
}
