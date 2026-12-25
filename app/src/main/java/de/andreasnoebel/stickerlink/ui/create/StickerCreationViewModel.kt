package de.andreasnoebel.stickerlink.ui.create

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.andreasnoebel.stickerlink.libwebp.ConverterUtils
import de.andreasnoebel.stickerlink.libwebp.ImageFrame
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.StickerSource
import de.andreasnoebel.stickerlink.libwebp.WebPConverter
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.StickerPackManager
import de.andreasnoebel.stickerlink.persistence.UserPreferencesRepository
import de.andreasnoebel.stickerlink.sound.StickerAudio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

@HiltViewModel
class StickerCreationViewModel @Inject constructor(
    private val localStorageWrapper: LocalStorageWrapper,
    private val preferencesRepository: UserPreferencesRepository,
    private val webPConverter: WebPConverter,
    private val stickerPackManager: StickerPackManager
) : ViewModel() {

    data class CreationUiState(
        val stickerPackName: String = "",
        /** Used if the user does not enter a name. Edited packs have none. */
        val suggestedName: String = "",
        val stickers: List<File> = emptyList(),
        /** Can also contain removed stickers, because they can be restored */
        val emojis: Map<File, List<String>> = emptyMap(),
        /** The same as [emojis] */
        val sounds: Map<File, StickerAudio> = emptyMap(),
        val stickerTrayIcon: File? = null,
        /** False while the tray icon simply follows the first sticker */
        val trayIconChosen: Boolean = false,
        val creatingSticker: Boolean = false,
        val inEditMode: Boolean = false,
        val idStickerPackEdit: String? = null,
        val editModeDirtyFlag: Boolean = false,
        val metadata: Metadata = Metadata(),

        /** Images that are still being added, in the order of their import */
        val pendingImports: List<PendingImport> = emptyList(),
        val importResult: ImportResult? = null,
        /** Stickers whose changes are being applied */
        val processedStickers: Set<File> = emptySet(),
        /** Number of stickers that would not have been accepted by WhatsApp with the changes */
        val failedEdits: Int = 0
    ) {
        val missingStickers get() = (MIN_STICKERS - stickers.size).coerceAtLeast(0)
        val surplusStickers get() = (stickers.size - MAX_STICKERS).coerceAtLeast(0)
        val freeSlots
            get() = (MAX_STICKERS - stickers.size - pendingImports.size).coerceAtLeast(0)
        val effectiveName get() = stickerPackName.ifBlank { suggestedName }
        val hasUnsavedChanges get() = editModeDirtyFlag || pendingImports.isNotEmpty()
                    || processedStickers.isNotEmpty()
        val canSave
            get() = missingStickers == 0 && surplusStickers == 0 && stickerTrayIcon != null
                    && effectiveName.isNotBlank() && !creatingSticker
                    && pendingImports.isEmpty() && processedStickers.isEmpty()
                    && (!inEditMode || editModeDirtyFlag)
    }

    /** @property preview is any image model Coil can show */
    data class PendingImport(val id: Long, val preview: Any)

    data class Metadata(
        val publisher: String = "",
        val publisherEmail: String = "",
        val publisherWebsite: String = "",
        val privacyPolicy: String = "",
        val license: String = "",
        val iosLink: String = "",
        val androidLink: String = ""
    )

    enum class ImportError { TOO_LARGE, TOO_MANY, FAILED }

    /** An image to import. [preview] is any image model Coil can show. */
    class ImportSource(val preview: Any, val open: () -> InputStream?)

    data class RejectedImport(val preview: Any, val error: ImportError)

    /** @property shortened previews of the added animations that were longer than WhatsApp allows */
    data class ImportResult(
        val added: Int,
        val rejected: List<RejectedImport>,
        val shortened: List<Any> = emptyList()
    ) {
        /** Whether something happened that the user does not expect */
        val isNoteworthy get() = rejected.isNotEmpty() || shortened.isNotEmpty()

        operator fun plus(other: ImportResult) = ImportResult(
            added + other.added, rejected + other.rejected, shortened + other.shortened
        )
    }

    private sealed interface Outcome {
        data class Added(val sticker: File, val shortened: Boolean) : Outcome
        data class Rejected(val error: ImportError) : Outcome
    }

    private var editedStickerPackId: String? = null
    private var sharedImported = false
    private var loadedStickers = emptySet<File>()

    // Removed stickers can be restored, so their files are only deleted with the view model
    private val temporaryFiles = ConcurrentLinkedQueue<File>()
    private val sources = ConcurrentHashMap<File, StickerSource>()
    private val trayIconMutex = Mutex()
    private val converterMutex = Mutex()
    private val nextImportId = AtomicLong()
    private var defaultTrayIconSource: File? = null

    private val _uiState = MutableStateFlow(CreationUiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val initialMetaData = Metadata(
                publisher = preferencesRepository.getPublisher.first(),
                publisherEmail = preferencesRepository.getPublisherEmail.first(),
                publisherWebsite = preferencesRepository.getPublisherWebsite.first(),
                privacyPolicy = preferencesRepository.getPrivacyPolicy.first(),
                license = preferencesRepository.getLicence.first(),
                iosLink = preferencesRepository.getStoreLinkIos.first(),
                androidLink = preferencesRepository.getStoreLinkAndroid.first()
            )
            // The defaults must not replace the metadata of a pack that is being edited
            val suggestedName = stickerPackManager.suggestName()
            _uiState.update {
                if (it.inEditMode) it
                else it.copy(metadata = initialMetaData, suggestedName = suggestedName)
            }
        }
    }

    /**
     * Imports the images one after another in the background. They are listed as
     * [CreationUiState.pendingImports] until then, and an [ImportResult] is published at the end.
     */
    fun importSticker(sources: List<ImportSource>) {
        val imports = sources.map { PendingImport(nextImportId.getAndIncrement(), it.preview) }
        _uiState.update {
            it.copy(
                pendingImports = it.pendingImports + imports,
                importResult = it.importResult?.takeIf(ImportResult::isNoteworthy)
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            converterMutex.withLock {
                val look = preferencesRepository.getDefaultLook.first()
                val outcomes = sources.zip(imports).mapNotNull { (source, import) ->
                    ensureActive()
                    val outcome = importSticker(source, import, look)
                    updateDefaultTrayIcon()
                    outcome?.let { source to it }
                }
                val result = ImportResult(
                    added = outcomes.count { (_, outcome) -> outcome is Outcome.Added },
                    rejected = outcomes.mapNotNull { (source, outcome) ->
                        (outcome as? Outcome.Rejected)?.let { RejectedImport(source.preview, it.error) }
                    },
                    shortened = outcomes
                        .filter { (_, outcome) -> outcome is Outcome.Added && outcome.shortened }
                        .map { (source, _) -> source.preview }
                )
                // The user may still be reading the result of the previous import
                _uiState.update {
                    val unread = it.importResult?.takeIf(ImportResult::isNoteworthy)
                    it.copy(importResult = unread?.plus(result) ?: result)
                }
            }
        }
    }

    /**
     * Imports what another app has shared. Later calls are ignored, because the screen calls this
     * again after a configuration change.
     */
    fun importShared(sources: List<ImportSource>) {
        if (sharedImported) return
        sharedImported = true
        viewModelScope.launch {
            // Loading the pack replaces the list of stickers
            if (editedStickerPackId != null) _uiState.first { it.inEditMode }
            importSticker(sources)
        }
    }

    /** Skips an image that has not been imported yet. */
    fun cancelImport(import: PendingImport) {
        _uiState.update { it.copy(pendingImports = it.pendingImports - import) }
    }

    /** Returns null if the import was cancelled. */
    private fun CoroutineScope.importSticker(
        source: ImportSource, import: PendingImport, look: StickerEdit
    ): Outcome? {
        val outcome = if (import in _uiState.value.pendingImports) convert(source, look) else null
        val sticker = (outcome as? Outcome.Added)?.sticker
        // The view model has already deleted its files if it was closed in the meantime
        if (sticker != null && !isActive) {
            sticker.delete()
            sources[sticker]?.original?.delete()
        }

        var cancelled = false
        _uiState.update {
            cancelled = import !in it.pendingImports
            when {
                cancelled -> it
                sticker == null -> it.copy(pendingImports = it.pendingImports - import)
                else -> it.copy(
                    pendingImports = it.pendingImports - import,
                    stickers = it.stickers + sticker,
                    editModeDirtyFlag = true
                )
            }
        }
        return outcome.takeUnless { cancelled }
    }

    /** @param look padding and border, left out if the sticker would be too large with them */
    private fun convert(source: ImportSource, look: StickerEdit): Outcome {
        if (_uiState.value.stickers.size >= MAX_STICKERS)
            return Outcome.Rejected(ImportError.TOO_MANY)
        return try {
            val input = source.open() ?: return Outcome.Rejected(ImportError.FAILED)
            val tempFile = localStorageWrapper.saveToTempFile(input)
            temporaryFiles += tempFile
            ConverterUtils.convertToWebPInplace(tempFile)
            val sticker = createTemporaryFile()
            var result: Outcome = Outcome.Rejected(ImportError.TOO_LARGE)
            for (edit in listOf(look, StickerEdit()).distinct()) {
                webPConverter.convert(
                    tempFile, sticker, edit,
                    onSuccess = { shortened ->
                        sources[sticker] = StickerSource(tempFile, edit)
                        result = Outcome.Added(sticker, shortened)
                    },
                    onError = {}
                )
                if (result is Outcome.Added) break
            }
            result
        } catch (e: Exception) {
            Log.w(TAG, "Sticker import failed", e)
            Outcome.Rejected(ImportError.FAILED)
        }
    }

    fun onImportResultShown() {
        _uiState.update { it.copy(importResult = null) }
    }

    fun removeSticker(file: File) {
        _uiState.update {
            it.copy(
                stickers = it.stickers.filter { f -> f != file },
                editModeDirtyFlag = true
            )
        }
        viewModelScope.launch(Dispatchers.IO) { updateDefaultTrayIcon() }
    }

    /** Puts a removed sticker back to its former position. */
    fun restoreSticker(file: File, index: Int) {
        _uiState.update {
            if (file in it.stickers || it.stickers.size >= MAX_STICKERS) return@update it
            val stickers = it.stickers.toMutableList()
            stickers.add(index.coerceIn(0, stickers.size), file)
            it.copy(stickers = stickers, editModeDirtyFlag = true)
        }
        viewModelScope.launch(Dispatchers.IO) { updateDefaultTrayIcon() }
    }

    /** How the sticker was made from its original. */
    fun getEdit(sticker: File): StickerEdit = sources[sticker]?.edit ?: StickerEdit()

    /** Loads the original of a sticker, or the sticker itself if there is none. */
    suspend fun loadOriginal(sticker: File): List<ImageFrame> = withContext(Dispatchers.IO) {
        try {
            webPConverter.loadFrames(sourceOf(sticker).original)
        } catch (e: Exception) {
            Log.w(TAG, "Original could not be loaded", e)
            emptyList()
        }
    }

    private fun sourceOf(sticker: File) = sources[sticker] ?: StickerSource(sticker)

    /**
     * Creates the sticker again from its original. This happens in the background.
     *
     * @param frameForAll also uses padding and border for all other stickers
     */
    fun editSticker(sticker: File, edit: StickerEdit, frameForAll: Boolean = false) {
        val changes = _uiState.value.run { stickers - processedStickers }.mapNotNull {
            val oldEdit = getEdit(it)
            val newEdit = when {
                it == sticker -> edit
                frameForAll -> oldEdit.withFrameOf(edit)
                else -> oldEdit
            }
            if (newEdit == oldEdit) null else it to newEdit
        }
        if (changes.isEmpty()) return
        _uiState.update {
            it.copy(processedStickers = it.processedStickers + changes.map { (file, _) -> file })
        }
        viewModelScope.launch(Dispatchers.IO) {
            converterMutex.withLock {
                for ((oldSticker, newEdit) in changes) {
                    ensureActive()
                    val newSticker = createEditedSticker(oldSticker, newEdit)
                    if (!isActive) newSticker?.delete()
                    _uiState.update {
                        it.copy(
                            stickers = it.stickers.map { file ->
                                if (file == oldSticker && newSticker != null) newSticker else file
                            },
                            emojis = it.emojis[oldSticker]?.let { emojis ->
                                newSticker?.let { file -> it.emojis + (file to emojis) }
                            } ?: it.emojis,
                            sounds = it.sounds[oldSticker]?.let { sound ->
                                newSticker?.let { file -> it.sounds + (file to sound) }
                            } ?: it.sounds,
                            processedStickers = it.processedStickers - oldSticker,
                            failedEdits = it.failedEdits + if (newSticker == null) 1 else 0,
                            editModeDirtyFlag = it.editModeDirtyFlag || newSticker != null
                        )
                    }
                    updateDefaultTrayIcon()
                }
            }
        }
    }

    /** Returns null if it did not work, e.g. because the sticker would be too large. */
    private fun createEditedSticker(sticker: File, edit: StickerEdit): File? = try {
        val original = sourceOf(sticker).original
        val output = createTemporaryFile()
        var result: File? = null
        webPConverter.convert(
            original, output, edit,
            onSuccess = {
                sources[output] = StickerSource(original, edit)
                result = output
            },
            onError = { Log.w(TAG, "Sticker could not be edited: $it") }
        )
        result
    } catch (e: Exception) {
        Log.w(TAG, "Sticker could not be edited", e)
        null
    }

    /** @param forAll replaces the emojis of all other stickers as well */
    fun setEmojis(sticker: File, emojis: List<String>, forAll: Boolean = false) {
        _uiState.update {
            val changed = if (forAll) it.stickers else listOf(sticker)
            it.copy(emojis = it.emojis + changed.associateWith { emojis }, editModeDirtyFlag = true)
        }
    }

    /** @param sound null removes the current one */
    fun setSound(sticker: File, sound: StickerAudio?) {
        _uiState.update {
            if (it.sounds[sticker] == sound) return@update it
            it.copy(
                sounds = if (sound == null) it.sounds - sticker else it.sounds + (sticker to sound),
                editModeDirtyFlag = true
            )
        }
    }

    fun onFailedEditsShown() {
        _uiState.update { it.copy(failedEdits = 0) }
    }

    /** Moves a sticker to the position of another one. */
    fun moveSticker(sticker: File, target: File) {
        _uiState.update {
            val index = it.stickers.indexOf(target)
            if (index == -1 || sticker == target || sticker !in it.stickers) return@update it
            val stickers = (it.stickers - sticker).toMutableList()
            stickers.add(index, sticker)
            it.copy(stickers = stickers, editModeDirtyFlag = true)
        }
        viewModelScope.launch(Dispatchers.IO) { updateDefaultTrayIcon() }
    }

    fun setTrayIcon(sticker: File) {
        viewModelScope.launch(Dispatchers.IO) {
            trayIconMutex.withLock {
                val trayIcon = createTrayIcon(sticker) ?: return@withLock
                _uiState.update {
                    it.copy(
                        stickerTrayIcon = trayIcon,
                        trayIconChosen = true,
                        editModeDirtyFlag = true
                    )
                }
            }
        }
    }

    /** Uses the first sticker as tray icon until the user picks one. */
    private suspend fun updateDefaultTrayIcon() = trayIconMutex.withLock {
        val state = _uiState.value
        val source = state.stickers.firstOrNull()
        if (state.trayIconChosen || source == defaultTrayIconSource)
            return@withLock
        val trayIcon = source?.let { createTrayIcon(it) }
        defaultTrayIconSource = source
        _uiState.update { it.copy(stickerTrayIcon = trayIcon) }
    }

    private fun createTemporaryFile() =
        localStorageWrapper.createEmptyTempFile().also { temporaryFiles += it }

    private fun createTrayIcon(sticker: File): File? = try {
        createTemporaryFile().also {
            ConverterUtils.scaleToTrayIcon(sticker, it)
        }
    } catch (e: Exception) {
        Log.w(TAG, "Tray icon could not be created", e)
        null
    }

    fun onStickerPackNameChanged(value: String) {
        _uiState.update { it.copy(stickerPackName = value, editModeDirtyFlag = true) }
    }

    fun onCreateStickerPack(onSuccess: (stickerPackId: String) -> Unit) {
        val state = _uiState.value
        if (!state.canSave || state.stickerTrayIcon == null || state.inEditMode)
            return

        _uiState.update { it.copy(creatingSticker = true) }
        viewModelScope.launch(Dispatchers.IO) {
            stickerPackManager.createStickerPack(
                stickerPackName = state.effectiveName,
                trayIconFile = state.stickerTrayIcon,
                stickers = state.stickers,
                sources = sources,
                emojis = state.emojis,
                sounds = state.sounds,
                metadata = state.metadata,
                onSuccess = { viewModelScope.launch { onSuccess(it.identifier) } }
            )
            _uiState.update { it.copy(creatingSticker = false) }
        }
    }

    fun onUpdateStickerPack(onSuccess: (stickerPackId: String) -> Unit) {
        val state = _uiState.value
        if (!state.canSave || !state.inEditMode || state.stickerTrayIcon == null || state.idStickerPackEdit == null)
            return
        _uiState.update { it.copy(creatingSticker = true) }
        viewModelScope.launch(Dispatchers.IO) {
            stickerPackManager.updateStickerPack(
                stickerPackId = state.idStickerPackEdit,
                updatedName = state.stickerPackName,
                trayIconFile = state.stickerTrayIcon,
                stickerFiles = state.stickers,
                loadedStickers = loadedStickers,
                sources = sources,
                emojis = state.emojis,
                sounds = state.sounds,
                metadata = state.metadata,
                onSuccess = { viewModelScope.launch { onSuccess(state.idStickerPackEdit) } }
            )
            _uiState.update { it.copy(creatingSticker = false) }
        }
    }

    /**
     * Loads the pack once. Later calls for the same pack are ignored, because the screen calls this
     * again after a configuration change and reloading would discard unsaved changes.
     */
    fun startEditMode(stickerPackId: String) {
        if (stickerPackId == editedStickerPackId)
            return
        editedStickerPackId = stickerPackId
        viewModelScope.launch {
            val stickerPack = stickerPackManager.getStickerPackByID(stickerPackId)
            // Files can be missing, e.g. if the device was turned off while the pack was saved
            val stickers = stickerPackManager.getStickerFiles(stickerPack).filter { it.exists() }
            loadedStickers = stickers.toSet()
            sources += withContext(Dispatchers.IO) {
                stickerPackManager.getStickerSources(stickerPack)
            }
            val sounds = withContext(Dispatchers.IO) {
                stickerPackManager.getStickerSounds(stickerPack)
            }
            val trayIcon = stickerPackManager.getStickerTrayFile(stickerPack).takeIf { it.exists() }
            _uiState.update {
                it.copy(
                    stickerPackName = stickerPack.name,
                    suggestedName = "",
                    stickers = stickers,
                    emojis = stickerPackManager.getStickerEmojis(stickerPack),
                    sounds = sounds,
                    stickerTrayIcon = trayIcon,
                    trayIconChosen = trayIcon != null,
                    inEditMode = true,
                    editModeDirtyFlag = false,
                    idStickerPackEdit = stickerPackId,
                    metadata = Metadata(
                        publisher = stickerPack.publisher,
                        publisherEmail = stickerPack.publisherEmail,
                        publisherWebsite = stickerPack.publisherWebsite,
                        privacyPolicy = stickerPack.privacyPolicyWebsite,
                        license = stickerPack.licenseAgreementWebsite,
                        iosLink = stickerPack.iosAppStoreLink,
                        androidLink = stickerPack.androidPlayStoreLink
                    )
                )
            }
            withContext(Dispatchers.IO) { updateDefaultTrayIcon() }
        }
    }

    fun onMetaDataChanged(metadata: Metadata) {
        _uiState.update { it.copy(metadata = metadata, editModeDirtyFlag = true) }
    }

    override fun onCleared() {
        // Files of saved stickers have been moved to their pack and are not affected
        temporaryFiles.forEach { it.delete() }
    }

    companion object {
        // Limits given by WhatsApp
        const val MIN_STICKERS = 3
        const val MAX_STICKERS = 30
        private const val TAG = "StickerCreation"
    }
}
