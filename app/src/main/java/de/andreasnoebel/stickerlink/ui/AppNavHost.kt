package de.andreasnoebel.stickerlink.ui

import android.net.Uri
import androidx.annotation.Keep
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import de.andreasnoebel.stickerlink.ui.components.ContainerScreen
import de.andreasnoebel.stickerlink.ui.components.SharedContainer
import de.andreasnoebel.stickerlink.ui.components.rememberAddToWhatsApp
import de.andreasnoebel.stickerlink.ui.create.StickerCreationScreen
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel
import de.andreasnoebel.stickerlink.ui.create.subscreens.SearchSevenTvViewModel
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundViewModel
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardScreen
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel.PackOverview
import de.andreasnoebel.stickerlink.ui.detail.StickerPackDetailScreen
import de.andreasnoebel.stickerlink.ui.detail.StickerPackDetailViewModel
import de.andreasnoebel.stickerlink.ui.settings.LicensesScreen
import de.andreasnoebel.stickerlink.ui.settings.SettingsScreen
import de.andreasnoebel.stickerlink.ui.settings.SettingsViewModel
import de.andreasnoebel.stickerlink.ui.share.ShareScreen
import de.andreasnoebel.stickerlink.ui.share.SharedImages
import de.andreasnoebel.stickerlink.ui.transfer.ImportPacksScreen
import de.andreasnoebel.stickerlink.ui.transfer.PackTransferViewModel
import de.andreasnoebel.stickerlink.ui.transfer.rememberPackTransfer
import kotlinx.serialization.Serializable

@Keep
@Serializable
object DashboardScreen : NavKey

@Keep
@Serializable
data class CreateStickerScreen(val importShared: Boolean = false) : NavKey

@Keep
@Serializable
data class StickerDetailScreen(val packIdentifier: String) : NavKey

@Keep
@Serializable
data class StickerEditScreen(
    val packIdentifier: String,
    val importShared: Boolean = false
) : NavKey

@Keep
@Serializable
object SettingsScreen : NavKey

@Keep
@Serializable
object LicensesScreen : NavKey

@Keep
@Serializable
object ShareScreen : NavKey

@Keep
@Serializable
object ImportPacksScreen : NavKey

/**
 * @param shared images from another app, or null if the app was started normally
 * @param onClose called when the user leaves the first screen
 */
@Composable
fun AppNavHost(
    shared: SharedImages? = null,
    packFile: Uri? = null,
    onClose: () -> Unit = {}
) {
    val backStack = rememberNavBackStack(
        when {
            packFile != null -> ImportPacksScreen
            shared != null -> ShareScreen
            else -> DashboardScreen
        }
    )

    // Already known, so that its stickers can move to the next screen without a delay
    var openedPack by remember { mutableStateOf<PackOverview?>(null) }

    ScreenDisplay(backStack) {
        entry<DashboardScreen> { screen ->
            val viewModel: DashboardViewModel = hiltViewModel<DashboardViewModel>()
            val uiState by viewModel.uiState.collectAsState()
            // Also runs when the user returns from WhatsApp, where packs can be removed
            LifecycleStartEffect(Unit) {
                viewModel.fetchStickerPacks()
                onStopOrDispose { }
            }
            val addToWhatsApp = rememberAddToWhatsApp(onFinished = viewModel::fetchStickerPacks)
            val transfer = rememberPackTransfer(onImported = { viewModel.fetchStickerPacks() })
            DashboardScreen(
                uiState = uiState,
                onOpenStickerCreation = { backStack.open(screen, CreateStickerScreen()) },
                onOpenSettings = { backStack.open(screen, SettingsScreen) },
                onOpenStickerDetailScreen = { identifier ->
                    openedPack = uiState.stickerPacks?.find { it.identifier == identifier }
                    backStack.open(screen, StickerDetailScreen(identifier))
                },
                onAddToWhatsApp = { identifier, name ->
                    uiState.stickerPacks?.find { it.identifier == identifier }
                        ?.let { addToWhatsApp(identifier, name, it.stickerAmount) }
                },
                onImportPacks = transfer.import,
                onEditPack = { backStack.open(screen, StickerEditScreen(it)) },
                onSharePack = transfer.share,
                onDeletePack = viewModel::deleteStickerPack,
                onPinPack = viewModel::setPinned,
                onOrderChosen = viewModel::setOrder
            )
        }
        entry<ShareScreen> { screen ->
            val viewModel = hiltViewModel<DashboardViewModel>()
            val packs = viewModel.uiState.collectAsState().value.stickerPacks
            LifecycleStartEffect(Unit) {
                viewModel.fetchStickerPacks()
                onStopOrDispose { }
            }
            // Without packs there is nothing to choose from
            if (packs?.isEmpty() == true && shared?.isEmpty == false) {
                LaunchedEffect(Unit) {
                    backStack.replace(screen, CreateStickerScreen(importShared = true))
                }
                return@entry
            }
            ShareScreen(
                shared = shared ?: SharedImages(),
                packs = packs,
                onNewPack = { backStack.open(screen, CreateStickerScreen(importShared = true)) },
                onPackPicked = {
                    backStack.open(screen, StickerEditScreen(it, importShared = true))
                },
                onClose = { backStack.close(screen, onClose) }
            )
        }
        entry<ImportPacksScreen> { screen ->
            val viewModel = hiltViewModel<PackTransferViewModel>()
            rememberPackTransfer(viewModel) { imported ->
                backStack.restartWith(
                    screen, imported.singleOrNull()?.let(::StickerDetailScreen) ?: DashboardScreen
                )
            }
            ImportPacksScreen(
                onImport = { packFile?.let(viewModel::import) },
                onClose = { backStack.close(screen, onClose) }
            )
        }
        // Without the button, for example after sharing an image, it slides in like other screens
        entry<CreateStickerScreen>(
            metadata = { if (it.importShared) emptyMap() else growingScreen }
        ) { screen ->
            val viewModel = hiltViewModel<StickerCreationViewModel>()
            val searchViewModel = hiltViewModel<SearchSevenTvViewModel>()
            val soundViewModel = hiltViewModel<SoundViewModel>()
            if (screen.importShared) ImportShared(viewModel, shared)
            ContainerScreen(SharedContainer.NEW_PACK) {
                StickerCreationScreen(
                    viewModel,
                    searchViewModel,
                    soundViewModel,
                    onSaved = {
                        val pack = StickerDetailScreen(it)
                        // Nothing before it is needed anymore, because the images have been added
                        if (screen.importShared) backStack.restartWith(screen, pack)
                        else backStack.replace(screen, pack)
                    },
                    onCloseScreen = { backStack.close(screen, onClose) }
                )
            }
        }
        entry<StickerDetailScreen>(metadata = fadingScreen) { screen ->
            val stickerPackIdentifier = screen.packIdentifier
            val vm = hiltViewModel<StickerPackDetailViewModel>()
            // Also runs when the user returns from WhatsApp, where packs can be removed, or from
            // sharing an image, which can change the pack in a second window
            LifecycleStartEffect(Unit) {
                vm.fetchPackFiles(stickerPackIdentifier)
                vm.checkWhatsAppStatus(stickerPackIdentifier)
                onStopOrDispose { }
            }
            val transfer = rememberPackTransfer()
            StickerPackDetailScreen(
                viewModel = vm,
                stickerPackIdentifier = stickerPackIdentifier,
                onNavigateBack = { backStack.close(screen, onClose) },
                onEditStickerPack = {
                    backStack.open(screen, StickerEditScreen(stickerPackIdentifier))
                },
                onShare = { name -> transfer.share(stickerPackIdentifier, name) },
                onSaveAsFile = { name -> transfer.save(stickerPackIdentifier, name) },
                preview = openedPack?.takeIf { it.identifier == stickerPackIdentifier }
            )
        }

        entry<StickerEditScreen> { screen ->
            val viewModel = hiltViewModel<StickerCreationViewModel>()
            val searchViewModel = hiltViewModel<SearchSevenTvViewModel>()
            val soundViewModel = hiltViewModel<SoundViewModel>()
            LaunchedEffect(screen.packIdentifier) { viewModel.startEditMode(screen.packIdentifier) }
            if (screen.importShared) ImportShared(viewModel, shared)
            StickerCreationScreen(
                viewModel,
                searchViewModel,
                soundViewModel,
                isEditing = true,
                onSaved = {
                    if (screen.importShared) backStack.restartWith(screen, StickerDetailScreen(it))
                    else backStack.close(screen, onClose)
                },
                onCloseScreen = { backStack.close(screen, onClose) }
            )
        }
        entry<SettingsScreen>(metadata = growingScreen) { screen ->
            val settingsViewModel = hiltViewModel<SettingsViewModel>()
            val transfer = rememberPackTransfer()
            ContainerScreen(SharedContainer.SETTINGS) {
                SettingsScreen(
                    settingsViewModel,
                    onNavigateBack = { backStack.close(screen, onClose) },
                    onSaveAllPacks = transfer.saveAll,
                    onImportPacks = transfer.import,
                    onOpenLicenses = { backStack.open(screen, LicensesScreen) }
                )
            }
        }
        entry<LicensesScreen> { screen ->
            LicensesScreen(onNavigateBack = { backStack.close(screen, onClose) })
        }
    }
}

@Composable
private fun ImportShared(viewModel: StickerCreationViewModel, shared: SharedImages?) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        shared?.let { viewModel.importShared(it.toImportSources(context)) }
    }
}
