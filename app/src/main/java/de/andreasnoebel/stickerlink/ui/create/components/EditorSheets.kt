package de.andreasnoebel.stickerlink.ui.create.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.components.FullSheet
import de.andreasnoebel.stickerlink.ui.components.SheetAction
import de.andreasnoebel.stickerlink.ui.components.SheetActions
import de.andreasnoebel.stickerlink.ui.components.SheetTitle
import de.andreasnoebel.stickerlink.ui.components.rememberFullSheetState
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.Metadata
import java.io.File

@Composable
fun MetadataSheet(metadata: Metadata, onUpdate: (Metadata) -> Unit, onDismiss: () -> Unit) {
    FullSheet(stringResource(R.string.setting_default_metadata), onDismiss) {
        MetadataFields(metadata, onUpdate, Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
fun StickerActionsSheet(
    sticker: File,
    emojis: List<String>,
    hasSound: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onPickEmojis: () -> Unit,
    onPickSound: () -> Unit,
    onUseAsTrayIcon: () -> Unit,
    onRemove: () -> Unit
) {
    FullSheet(title = null, onDismiss) {
        AsyncImage(
            model = sticker,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 16.dp)
                .size(128.dp)
        )
        SheetActions(
            listOf(
                SheetAction(
                    stringResource(R.string.edit_sticker), R.drawable.ic_tune, onClick = onEdit
                ),
                SheetAction(
                    stringResource(R.string.emojis), R.drawable.ic_emoji_emotions,
                    value = emojis.joinToString(" "), onClick = onPickEmojis
                ),
                SheetAction(
                    stringResource(if (hasSound) R.string.sound else R.string.add_sound),
                    R.drawable.ic_volume_up, onClick = onPickSound
                ),
                SheetAction(
                    stringResource(R.string.use_as_tray_icon), R.drawable.ic_image,
                    onClick = onUseAsTrayIcon
                ),
                SheetAction(
                    stringResource(R.string.remove), R.drawable.ic_delete,
                    isDestructive = true, onClick = onRemove
                )
            ),
            onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrayIconSheet(
    stickers: List<File>,
    onDismiss: () -> Unit,
    onPicked: (File) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        SheetTitle(stringResource(R.string.title_pick_tray_icon))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(80.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
        ) {
            itemsIndexed(stickers, key = { _, sticker -> sticker.path }) { index, sticker ->
                StickerTile(
                    sticker = sticker,
                    contentDescription = stringResource(R.string.sticker_position, index + 1),
                    onClick = { onDismiss(); onPicked(sticker) }
                )
            }
        }
    }
}
