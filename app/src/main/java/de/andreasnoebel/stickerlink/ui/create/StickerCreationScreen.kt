package de.andreasnoebel.stickerlink.ui.create

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.Keep
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.paging.compose.collectAsLazyPagingItems
import de.andreasnoebel.stickerlink.api.ImageLinks
import de.andreasnoebel.stickerlink.api.seventv.SevenTVEmote
import de.andreasnoebel.stickerlink.libwebp.ImageFrame
import de.andreasnoebel.stickerlink.ui.ScreenDisplay
import de.andreasnoebel.stickerlink.ui.close
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.ImportSource
import de.andreasnoebel.stickerlink.ui.create.components.ImportSummaryDialog
import de.andreasnoebel.stickerlink.ui.create.components.LoadingDialog
import de.andreasnoebel.stickerlink.ui.create.subscreens.EditStickerSubScreen
import de.andreasnoebel.stickerlink.ui.create.subscreens.EmojiSubScreen
import de.andreasnoebel.stickerlink.ui.create.subscreens.PackEditorSubScreen
import de.andreasnoebel.stickerlink.ui.create.subscreens.SearchSevenTVSubScreen
import de.andreasnoebel.stickerlink.ui.create.subscreens.SearchSevenTvViewModel
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundSubScreen
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundViewModel
import de.andreasnoebel.stickerlink.ui.fadingScreen
import de.andreasnoebel.stickerlink.ui.open
import de.andreasnoebel.stickerlink.ui.share.SharedImages
import java.io.File
import kotlinx.serialization.Serializable

@Keep
@Serializable
object PackEditorSubScreen : NavKey

@Keep
@Serializable
object SearchSevenTVSubScreen : NavKey

@Keep
@Serializable
data class EditStickerSubScreen(val path: String) : NavKey

@Keep
@Serializable
data class EmojiSubScreen(val path: String) : NavKey

@Keep
@Serializable
data class SoundSubScreen(val path: String) : NavKey

@Composable
fun StickerCreationScreen(
    viewModel: StickerCreationViewModel,
    searchViewModel: SearchSevenTvViewModel,
    soundViewModel: SoundViewModel,
    isEditing: Boolean = false,
    onSaved: (stickerPackId: String) -> Unit = {},
    onCloseScreen: () -> Unit
) {

    val backStack = rememberNavBackStack(PackEditorSubScreen)
    val context = LocalContext.current

    val uiState by viewModel.uiState.collectAsState()

    val addFromLocalStorage: (List<Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importSticker(uris.map { uri ->
                ImportSource(uri) { context.contentResolver.openInputStream(uri) }
            })
        }
    }

    val addFromURL: (String) -> Unit = {
        viewModel.importSticker(listOf(SharedImages.linkSource(it)))
    }

    val addFromSevenTV: (List<SevenTVEmote>) -> Unit = { emotes ->
        viewModel.importSticker(emotes.map { ImportSource(it.linkPreview) { ImageLinks.open(it.link) } })
        searchViewModel.clearSelection()
        backStack.close(SearchSevenTVSubScreen)
    }

    val localStorageStickerPickerResult = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
        onResult = addFromLocalStorage
    )

    val openLocalStoragePicker: () -> Unit = {
        localStorageStickerPickerResult.launch("image/*")
    }

    // Other apps can be opened for so long that Android closes this one
    var stickerForSound by rememberSaveable { mutableStateOf<String?>(null) }
    val soundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val path = stickerForSound
        if (uri != null && path != null) {
            soundViewModel.open { context.contentResolver.openInputStream(uri) }
            val screen = SoundSubScreen(path)
            if (backStack.lastOrNull() != screen) backStack.open(PackEditorSubScreen, screen)
        }
        stickerForSound = null
    }
    val pickSoundFile: (File) -> Unit = {
        soundViewModel.stop()
        stickerForSound = it.path
        soundPicker.launch(arrayOf("audio/*", "video/*", "application/ogg"))
    }

    val openSevenTVPicker: () -> Unit = {
        backStack.open(PackEditorSubScreen, SearchSevenTVSubScreen)
    }

    val safeChanges: () -> Unit = {
        if (uiState.inEditMode) {
            viewModel.onUpdateStickerPack(onSaved)
        } else {
            viewModel.onCreateStickerPack(onSaved)
        }
    }

    ScreenDisplay(backStack) {
        entry<PackEditorSubScreen> { screen ->
            PackEditorSubScreen(
                uiState = uiState,
                isEditing = isEditing,
                onNameChanged = viewModel::onStickerPackNameChanged,
                onMetadataChanged = viewModel::onMetaDataChanged,
                onTrayIconPicked = viewModel::setTrayIcon,
                onRemoveSticker = viewModel::removeSticker,
                onRestoreSticker = viewModel::restoreSticker,
                onMoveSticker = viewModel::moveSticker,
                onCancelImport = viewModel::cancelImport,
                onEditSticker = { backStack.open(screen, EditStickerSubScreen(it.path)) },
                onPickEmojis = { backStack.open(screen, EmojiSubScreen(it.path)) },
                onPickSound = { sticker ->
                    val sound = uiState.sounds[sticker]
                    if (sound == null) pickSoundFile(sticker)
                    else {
                        soundViewModel.open(sound)
                        backStack.open(screen, SoundSubScreen(sticker.path))
                    }
                },
                onFailedEditsShown = viewModel::onFailedEditsShown,
                onAddFromLocalDevice = openLocalStoragePicker,
                onAddFromSevenTv = openSevenTVPicker,
                onAddFromURL = addFromURL,
                onSaveClicked = safeChanges,
                onClose = onCloseScreen
            )
        }
        entry<EditStickerSubScreen>(metadata = fadingScreen) { screen ->
            val sticker = File(screen.path)
            val frames by produceState<List<ImageFrame>?>(null) {
                value = viewModel.loadOriginal(sticker)
            }
            val initialEdit = remember { viewModel.getEdit(sticker) }
            EditStickerSubScreen(
                initialEdit = initialEdit,
                frames = frames,
                sticker = sticker,
                onDone = { edit, frameForAll ->
                    viewModel.editSticker(sticker, edit, frameForAll)
                    backStack.close(screen)
                },
                onNavigateBack = { backStack.close(screen) }
            )
        }
        entry<EmojiSubScreen>(metadata = fadingScreen) { screen ->
            val sticker = File(screen.path)
            EmojiSubScreen(
                sticker = sticker,
                initialEmojis = uiState.emojis[sticker].orEmpty(),
                onDone = { emojis, forAll ->
                    viewModel.setEmojis(sticker, emojis, forAll)
                    backStack.close(screen)
                },
                onNavigateBack = { backStack.close(screen) }
            )
        }
        entry<SoundSubScreen>(metadata = fadingScreen) { screen ->
            val sticker = File(screen.path)
            val soundState by soundViewModel.uiState.collectAsState()
            LifecycleStartEffect(Unit) { onStopOrDispose { soundViewModel.stop() } }
            SoundSubScreen(
                sticker = sticker,
                uiState = soundState,
                canRemove = sticker in uiState.sounds,
                onRangeChanged = soundViewModel::setRange,
                onWindowMoved = soundViewModel::moveWindow,
                onPlay = soundViewModel::play,
                onStop = soundViewModel::stop,
                onChooseFile = { pickSoundFile(sticker) },
                onRemove = {
                    viewModel.setSound(sticker, null)
                    backStack.close(screen)
                },
                onDone = {
                    soundViewModel.onDone {
                        viewModel.setSound(sticker, it)
                        backStack.close(screen)
                    }
                },
                onNavigateBack = { backStack.close(screen) }
            )
        }
        entry<SearchSevenTVSubScreen> { screen ->
            // Collected here, so that nothing is requested from 7TV before the search is opened
            val searchQuery by searchViewModel.searchQuery.collectAsState()
            val selectedEmotes by searchViewModel.selectedEmotes.collectAsState()
            val maxSelectionSize = uiState.freeSlots
            LaunchedEffect(maxSelectionSize) { searchViewModel.limitSelection(maxSelectionSize) }

            SearchSevenTVSubScreen(
                searchResults = searchViewModel.searchResult.collectAsLazyPagingItems(),
                searchQuery = searchQuery,
                selectedEmotes = selectedEmotes,
                maxSelectionSize = maxSelectionSize,
                onUpdateSearchQuery = searchViewModel::searchSevenTV,
                onToggleEmote = { searchViewModel.toggleEmote(it, maxSelectionSize) },
                onClearSelection = searchViewModel::clearSelection,
                onAddEmotes = { addFromSevenTV(selectedEmotes) },
                onNavigateBack = { backStack.close(screen) }
            )
        }
    }


    if (uiState.creatingSticker) {
        LoadingDialog()
    }
    uiState.importResult?.takeIf { it.isNoteworthy }?.let {
        ImportSummaryDialog(result = it, onDismissRequested = viewModel::onImportResultShown)
    }
}

@Preview
@Composable
private fun Preview() {
    StickerCreationScreen(hiltViewModel(), hiltViewModel(), hiltViewModel()) {}
}