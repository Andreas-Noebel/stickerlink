package de.andreasnoebel.stickerlink.ui.detail

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.components.AddedToWhatsAppLabel
import de.andreasnoebel.stickerlink.ui.components.DeleteConfirmationDialog
import de.andreasnoebel.stickerlink.ui.components.SoundBadge
import de.andreasnoebel.stickerlink.ui.components.rememberAddToWhatsApp
import de.andreasnoebel.stickerlink.ui.components.rememberFullSheetState
import de.andreasnoebel.stickerlink.ui.components.sharedSticker
import de.andreasnoebel.stickerlink.ui.components.stickerTile
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel.PackOverview
import de.andreasnoebel.stickerlink.ui.detail.components.StickerPackMetadata
import de.andreasnoebel.stickerlink.ui.detail.components.StickerPreview
import java.io.File

/** @param preview shown until the pack has been loaded */
@Composable
fun StickerPackDetailScreen(
    viewModel: StickerPackDetailViewModel,
    stickerPackIdentifier: String,
    onNavigateBack: () -> Unit,
    onEditStickerPack: () -> Unit,
    onShare: (name: String) -> Unit = {},
    onSaveAsFile: (name: String) -> Unit = {},
    preview: PackOverview? = null
) {
    val stickerPack by viewModel.stickerPack.collectAsState()
    val loadedTrayIcon by viewModel.trayIconUri.collectAsState()
    val loadedStickers by viewModel.stickerUris.collectAsState()
    val sounds by viewModel.sounds.collectAsState()
    val loadedStatus by viewModel.addedToWhatsApp.collectAsState()
    val trayIcon = if (loadedTrayIcon == Uri.EMPTY) preview?.trayIcon?.toUri() ?: Uri.EMPTY
    else loadedTrayIcon
    val stickers = loadedStickers.ifEmpty { preview?.stickers.orEmpty().map { it.toUri() } }
    val addedToWhatsApp = loadedStatus ?: preview?.addedToWhatsApp
    val addToWhatsApp = rememberAddToWhatsApp(
        onFinished = { viewModel.checkWhatsAppStatus(stickerPackIdentifier) }
    )

    var showConfirmDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showInfo by rememberSaveable { mutableStateOf(false) }

    StickerPackDetails(
        name = (stickerPack?.name ?: preview?.name).orEmpty(),
        publisher = stickerPack?.publisher.orEmpty(),
        trayIcon = trayIcon,
        stickers = stickers,
        sounds = sounds,
        addedToWhatsApp = addedToWhatsApp == true,
        enabled = stickerPack != null,
        onBack = onNavigateBack,
        onShowInfo = { showInfo = true },
        onDelete = { showConfirmDeleteDialog = true },
        onShare = { stickerPack?.let { onShare(it.name) } },
        onSaveAsFile = { stickerPack?.let { onSaveAsFile(it.name) } },
        onEdit = onEditStickerPack,
        onAddToWhatsApp = {
            stickerPack?.let { addToWhatsApp(stickerPackIdentifier, it.name, it.stickers.size) }
        }
    )

    if (showInfo) {
        @OptIn(ExperimentalMaterial3Api::class)
        ModalBottomSheet(
            onDismissRequest = { showInfo = false },
            sheetState = rememberFullSheetState()
        ) {
            StickerPackMetadata(
                stickerPack,
                Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
            )
        }
    }

    if (showConfirmDeleteDialog) {
        DeleteConfirmationDialog(
            onConfirmation = {
                viewModel.deleteStickerPack(
                    onSuccess = {
                        showConfirmDeleteDialog = false
                        onNavigateBack()
                    },
                    onError = {}
                )
            },
            onDismiss = { showConfirmDeleteDialog = false }
        )
    }
}

/** @param enabled false until the pack has been loaded */
@Composable
fun StickerPackDetails(
    name: String,
    publisher: String,
    trayIcon: Uri,
    stickers: List<Uri>,
    addedToWhatsApp: Boolean,
    sounds: Map<Uri, File> = emptyMap(),
    enabled: Boolean = true,
    onBack: () -> Unit = {},
    onShowInfo: () -> Unit = {},
    onDelete: () -> Unit = {},
    onEdit: () -> Unit = {},
    onAddToWhatsApp: () -> Unit = {},
    onShare: () -> Unit = {},
    onSaveAsFile: () -> Unit = {}
) {
    val gridState = rememberLazyGridState()
    val headerIsHidden by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
    var previewedSticker by rememberSaveable { mutableStateOf<Int?>(null) }
    // Its tile is empty, because the sticker has left it
    var enlargedSticker by remember { mutableStateOf<Int?>(null) }
    val tiles = remember { mutableMapOf<Int, LayoutCoordinates>() }
    fun isVisible(index: Int) =
        gridState.layoutInfo.visibleItemsInfo.any { it.index == index + HEADERS }

    Scaffold(
        // Screen readers only see the preview while it is open
        modifier = if (previewedSticker == null) Modifier else Modifier.clearAndSetSemantics { },
        topBar = {
            TopBar(
                name = name,
                showName = headerIsHidden,
                enabled = enabled,
                onBackClicked = onBack,
                onInfoClicked = onShowInfo,
                onShareClicked = onShare,
                onSaveClicked = onSaveAsFile,
                onDeleteClicked = onDelete
            )
        },
        bottomBar = {
            ActionBar(addedToWhatsApp, enabled, onAddToWhatsApp, onEdit)
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(96.dp),
            state = gridState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Header(name, publisher, trayIcon, stickers.size, addedToWhatsApp)
            }
            itemsIndexed(stickers, key = { _, sticker -> sticker }) { index, sticker ->
                Box(Modifier.graphicsLayer { alpha = if (index == enlargedSticker) 0f else 1f }) {
                    AsyncImage(
                        model = sticker,
                        contentDescription = stringResource(R.string.sticker_position, index + 1),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .sharedSticker(sticker.path)
                            .onPlaced { tiles[index] = it }
                            .aspectRatio(1f)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { previewedSticker = index }
                            .stickerTile()
                    )
                    if (sticker in sounds) SoundBadge(Modifier.align(Alignment.BottomEnd))
                }
            }
        }
    }

    previewedSticker?.takeIf { it < stickers.size }?.let {
        StickerPreview(
            stickers,
            initialIndex = it,
            sounds = sounds,
            onDismiss = {
                previewedSticker = null
                enlargedSticker = null
            },
            tileBounds = { index ->
                tiles[index]?.takeIf { tile -> tile.isAttached && isVisible(index) }
                    ?.let { tile -> Rect(tile.positionInRoot(), tile.size.toSize()) }
            },
            onStickerShown = { index ->
                enlargedSticker = index
                if (!isVisible(index)) gridState.scrollToItem(index + HEADERS)
            }
        )
    }
}

/** Items of the grid before the first sticker */
private const val HEADERS = 1

@Composable
private fun Header(
    name: String,
    publisher: String,
    trayIcon: Uri,
    stickerAmount: Int,
    addedToWhatsApp: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
    ) {
        AsyncImage(
            model = trayIcon,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(80.dp)
                .stickerTile()
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                name,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val amount = pluralStringResource(
                R.plurals.sticker_amount, stickerAmount, stickerAmount
            )
            Text(
                listOf(amount, publisher).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (addedToWhatsApp) AddedToWhatsAppLabel(Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun TopBar(
    name: String,
    showName: Boolean,
    enabled: Boolean,
    onBackClicked: () -> Unit,
    onInfoClicked: () -> Unit,
    onShareClicked: () -> Unit,
    onSaveClicked: () -> Unit,
    onDeleteClicked: () -> Unit
) {
    TopAppBar(
        title = {
            AnimatedVisibility(showName, enter = fadeIn(), exit = fadeOut()) {
                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        navigationIcon = {
            IconButton(onClick = onBackClicked, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back)
                )
            }
        },
        actions = {
            var expanded by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { expanded = true }, shapes = IconButtonDefaults.shapes()) {
                    Icon(
                        painterResource(R.drawable.ic_more_vert),
                        contentDescription = stringResource(R.string.more_options)
                    )
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.info)) },
                        leadingIcon = {
                            Icon(painterResource(R.drawable.ic_info), contentDescription = null)
                        },
                        onClick = {
                            expanded = false
                            onInfoClicked()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_pack)) },
                        leadingIcon = {
                            Icon(painterResource(R.drawable.ic_share), contentDescription = null)
                        },
                        enabled = enabled,
                        onClick = {
                            expanded = false
                            onShareClicked()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.save_as_file)) },
                        leadingIcon = {
                            Icon(painterResource(R.drawable.ic_save), contentDescription = null)
                        },
                        enabled = enabled,
                        onClick = {
                            expanded = false
                            onSaveClicked()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete)) },
                        colors = MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.error,
                            leadingIconColor = MaterialTheme.colorScheme.error
                        ),
                        leadingIcon = {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = null)
                        },
                        onClick = {
                            expanded = false
                            onDeleteClicked()
                        }
                    )
                }
            }
        }
    )
}

@Composable
private fun ActionBar(
    addedToWhatsApp: Boolean,
    enabled: Boolean,
    onAddToWhatsAppClicked: () -> Unit,
    onEditClicked: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        FilledTonalButton(
            onClick = onEditClicked,
            enabled = enabled,
            shapes = ButtonDefaults.shapesFor(BUTTON_HEIGHT),
            contentPadding = ButtonDefaults.contentPaddingFor(BUTTON_HEIGHT, hasStartIcon = true),
            modifier = Modifier
                .heightIn(min = BUTTON_HEIGHT)
                .then(if (addedToWhatsApp) Modifier.weight(1f) else Modifier)
        ) {
            ButtonContent(R.drawable.ic_edit, stringResource(R.string.edit))
        }
        if (!addedToWhatsApp) {
            Button(
                onClick = onAddToWhatsAppClicked,
                enabled = enabled,
                shapes = ButtonDefaults.shapesFor(BUTTON_HEIGHT),
                contentPadding = ButtonDefaults.contentPaddingFor(
                    BUTTON_HEIGHT, hasStartIcon = true
                ),
                modifier = Modifier
                    .heightIn(min = BUTTON_HEIGHT)
                    .weight(1f)
            ) {
                ButtonContent(
                    R.drawable.ic_send,
                    stringResource(R.string.add_to_whatsapp)
                )
            }
        }
    }
}

private val BUTTON_HEIGHT = ButtonDefaults.MediumContainerHeight

@Composable
private fun ButtonContent(@DrawableRes icon: Int, text: String) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        modifier = Modifier.size(ButtonDefaults.IconSize)
    )
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
    Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
}
