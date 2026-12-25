package de.andreasnoebel.stickerlink.ui.dashboard

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.persistence.PackOrder
import de.andreasnoebel.stickerlink.ui.components.AddedToWhatsAppLabel
import de.andreasnoebel.stickerlink.ui.components.DeleteConfirmationDialog
import de.andreasnoebel.stickerlink.ui.components.FullSheet
import de.andreasnoebel.stickerlink.ui.components.SharedContainer
import de.andreasnoebel.stickerlink.ui.components.SheetAction
import de.andreasnoebel.stickerlink.ui.components.SheetActions
import de.andreasnoebel.stickerlink.ui.components.sharedButton
import de.andreasnoebel.stickerlink.ui.components.sharedSticker
import de.andreasnoebel.stickerlink.ui.components.stickerTile
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel.DashboardUiState
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel.PackOverview
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onOpenSettings: () -> Unit,
    onOpenStickerCreation: () -> Unit,
    onOpenStickerDetailScreen: (String) -> Unit,
    onAddToWhatsApp: (identifier: String, name: String) -> Unit,
    onImportPacks: () -> Unit = {},
    onEditPack: (identifier: String) -> Unit = {},
    onSharePack: (identifier: String, name: String) -> Unit = { _, _ -> },
    onDeletePack: (identifier: String) -> Unit = {},
    onPinPack: (identifier: String, isPinned: Boolean) -> Unit = { _, _ -> },
    onOrderChosen: (PackOrder) -> Unit = {}
) {
    val packs = uiState.stickerPacks
    var heldPack by rememberSaveable { mutableStateOf<String?>(null) }
    var packToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val gridState = rememberLazyGridState()
    val isAtTop by remember { derivedStateOf { !gridState.canScrollBackward } }
    val scope = rememberCoroutineScope()

    // The list would follow the pack that was at the top, and hide the one that is there now
    DisposableEffect(packs?.map { it.identifier }) {
        if (gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0) {
            gridState.requestScrollToItem(0)
        }
        onDispose { }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.your_sticker_packs)) },
                scrollBehavior = scrollBehavior,
                actions = {
                    if (packs.orEmpty().size > 1) OrderMenu(uiState.order) {
                        scope.launch {
                            gridState.scrollToItem(0)
                            onOrderChosen(it)
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings, shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.sharedButton(SharedContainer.SETTINGS)
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_settings),
                            stringResource(R.string.settings)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            // Without packs the button is part of the introduction
            if (!packs.isNullOrEmpty()) {
                val label = stringResource(R.string.new_pack)
                MediumExtendedFloatingActionButton(
                    onClick = onOpenStickerCreation,
                    modifier = Modifier.sharedButton(SharedContainer.NEW_PACK),
                    expanded = isAtTop,
                    icon = {
                        Icon(
                            painterResource(R.drawable.ic_add),
                            // Screen readers ignore the text of this button
                            contentDescription = label,
                            modifier = Modifier.size(FloatingActionButtonDefaults.MediumIconSize)
                        )
                    },
                    text = { Text(label) }
                )
            }
        }
    ) { innerPadding ->
        val modifier = Modifier
            .padding(innerPadding)
            .fillMaxSize()
        when {
            packs == null -> {}
            packs.isEmpty() -> Introduction(onOpenStickerCreation, onImportPacks, modifier)
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(320.dp),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                // Leaves room to scroll the last pack above the floating button
                contentPadding = PaddingValues(
                    start = 16.dp, top = 8.dp, end = 16.dp, bottom = 112.dp
                ),
                modifier = modifier
            ) {
                items(packs, key = { it.identifier }) { pack ->
                    PackCard(
                        pack = pack,
                        onClick = { onOpenStickerDetailScreen(pack.identifier) },
                        onHold = { heldPack = pack.identifier },
                        onAddToWhatsApp = { onAddToWhatsApp(pack.identifier, pack.name) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }

    packs?.find { it.identifier == heldPack }?.let { pack ->
        PackActionsSheet(
            pack,
            onDismiss = { heldPack = null },
            onEdit = { onEditPack(pack.identifier) },
            onShare = { onSharePack(pack.identifier, pack.name) },
            onPin = { onPinPack(pack.identifier, !pack.isPinned) },
            onDelete = { packToDelete = pack.identifier }
        )
    }
    packToDelete?.let { identifier ->
        DeleteConfirmationDialog(
            onConfirmation = {
                packToDelete = null
                onDeletePack(identifier)
            },
            onDismiss = { packToDelete = null }
        )
    }
}

@Composable
private fun OrderMenu(selected: PackOrder, onSelected: (PackOrder) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }, shapes = IconButtonDefaults.shapes()) {
            Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.sort_packs))
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            PackOrder.entries.forEach { order ->
                DropdownMenuItem(
                    text = { Text(stringResource(order.label)) },
                    trailingIcon = {
                        if (order == selected) Icon(
                            painterResource(R.drawable.ic_check), contentDescription = null
                        )
                    },
                    onClick = {
                        isOpen = false
                        onSelected(order)
                    },
                    modifier = Modifier.semantics { this.selected = order == selected }
                )
            }
        }
    }
}

private val PackOrder.label
    get() = when (this) {
        PackOrder.OLDEST_FIRST -> R.string.oldest_first
        PackOrder.NEWEST_FIRST -> R.string.newest_first
        PackOrder.NAME -> R.string.by_name
    }

@Composable
private fun PackActionsSheet(
    pack: PackOverview,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit
) {
    FullSheet(pack.name, onDismiss) {
        SheetActions(
            listOf(
                SheetAction(stringResource(R.string.edit), R.drawable.ic_edit, onClick = onEdit),
                SheetAction(
                    stringResource(R.string.share_pack), R.drawable.ic_share, onClick = onShare
                ),
                SheetAction(
                    stringResource(if (pack.isPinned) R.string.unpin_pack else R.string.pin_pack),
                    if (pack.isPinned) R.drawable.ic_push_pin_outlined else R.drawable.ic_push_pin,
                    onClick = onPin
                ),
                SheetAction(
                    stringResource(R.string.delete), R.drawable.ic_delete,
                    isDestructive = true, onClick = onDelete
                )
            ),
            onDismiss
        )
    }
}

@Composable
private fun Introduction(
    onCreateClicked: () -> Unit,
    onImportClicked: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(32.dp)
    ) {
        Icon(
            painterResource(R.drawable.ic_emoji_emotions),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp)
        )
        Text(
            stringResource(R.string.title_no_packs),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(R.string.no_packs_description),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Button(
            onClick = onCreateClicked,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier
                .padding(top = 8.dp)
                .sharedButton(SharedContainer.NEW_PACK)
        ) {
            Icon(
                painterResource(R.drawable.ic_add),
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.create_sticker_pack))
        }
        TextButton(onClick = onImportClicked, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.import_packs))
        }
    }
}

@Composable
private fun PackCard(
    pack: PackOverview,
    onClick: () -> Unit,
    onHold: () -> Unit,
    onAddToWhatsApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onHold,
                onLongClickLabel = stringResource(R.string.more_options)
            )
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            if (pack.stickers.isNotEmpty()) StickerRow(pack.stickers)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                // The rows are equally high, no matter whether they contain a button
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            pack.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (pack.isPinned) Icon(
                            painterResource(R.drawable.ic_push_pin),
                            stringResource(R.string.pinned),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        pluralStringResource(
                            R.plurals.sticker_amount, pack.stickerAmount, pack.stickerAmount
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // Nothing is claimed if the status is unknown
                when (pack.addedToWhatsApp) {
                    true -> AddedToWhatsAppLabel()
                    false -> {
                        val description = stringResource(R.string.add_to_whatsapp)
                        Button(
                            onClick = onAddToWhatsApp,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.semantics { contentDescription = description }
                        ) { Text(stringResource(R.string.add)) }
                    }

                    null -> {}
                }
            }
        }
    }
}

/** The first stickers of the pack, as many as fit into one row, and how many more there are. */
@Composable
private fun StickerRow(stickers: List<File>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val slots = ((maxWidth + 8.dp) / (72.dp + 8.dp)).toInt().coerceAtLeast(1)
        val hidden = stickers.size - slots
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            stickers.take(slots).forEachIndexed { index, sticker ->
                val showsAmount = hidden > 0 && index == slots - 1
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .sharedSticker(sticker.path)
                ) {
                    AsyncImage(
                        model = sticker,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .stickerTile(MaterialTheme.colorScheme.surface)
                            .alpha(if (showsAmount) 0.2f else 1f)
                    )
                    // Screen readers already get the amount of all stickers
                    if (showsAmount) Text(
                        "+$hidden",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.clearAndSetSemantics { }
                    )
                }
            }
            // Keeps the stickers of small packs as large as those of the others
            repeat(slots - stickers.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Preview
@Composable
private fun PreviewPacks() {
    val packs = listOf(true, false, null).mapIndexed { index, added ->
        PackOverview("$index", "Pack $index", 9, null, List(9) { File("$it") }, added, index == 0)
    }
    DashboardScreen(DashboardUiState(packs), {}, {}, {}, { _, _ -> })
}

@Preview
@Composable
private fun PreviewEmpty() {
    DashboardScreen(DashboardUiState(emptyList()), {}, {}, {}, { _, _ -> })
}
