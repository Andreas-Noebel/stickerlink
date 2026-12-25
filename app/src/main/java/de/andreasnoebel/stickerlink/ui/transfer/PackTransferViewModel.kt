package de.andreasnoebel.stickerlink.ui.transfer

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.andreasnoebel.stickerlink.BuildConfig
import de.andreasnoebel.stickerlink.persistence.PackArchive
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Exports sticker packs to files and imports them. */
@HiltViewModel
class PackTransferViewModel @Inject constructor(
    private val app: Application,
    private val packArchive: PackArchive
) : ViewModel() {

    enum class Error { EXPORT_FAILED, IMPORT_FAILED, NOT_A_PACK, NEWER_VERSION, NO_FILE_MANAGER, NO_PACKS }

    sealed interface State {
        data object Idle : State
        data object Working : State
        data object Saved : State
        data class ReadyToShare(val file: Uri) : State
        data class Imported(val result: PackArchive.ImportResult) : State
        data class Failed(val error: Error) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state = _state.asStateFlow()

    fun onStateShown() {
        _state.value = State.Idle
    }

    fun onNoFileManager() {
        _state.value = State.Failed(Error.NO_FILE_MANAGER)
    }

    /** @param identifiers of the packs, or null for all packs */
    fun save(identifiers: List<String>?, destination: Uri) = work(Error.EXPORT_FAILED) {
        // An existing file is only replaced once the export is complete
        val file = File.createTempFile("export", null, app.cacheDir)
        try {
            file.outputStream().use { packArchive.export(identifiers, it) }
            val output = app.contentResolver.openOutputStream(destination, "wt")
                ?: throw IOException("File could not be opened")
            output.use { target -> file.inputStream().use { it.copyTo(target) } }
        } catch (e: Exception) {
            deleteIfEmpty(destination)
            throw e
        } finally {
            file.delete()
        }
        State.Saved
    }

    fun prepareSharing(identifier: String, name: String) = work(Error.EXPORT_FAILED) {
        // Only the last file is kept, as the other app has read the ones before
        val directory = File(app.cacheDir, SHARED_DIRECTORY)
        directory.deleteRecursively()
        directory.mkdirs()
        val file = File(directory, fileName(name))
        file.outputStream().use { packArchive.export(listOf(identifier), it) }
        State.ReadyToShare(FileProvider.getUriForFile(app, "${BuildConfig.APPLICATION_ID}.files", file))
    }

    fun import(source: Uri) = work(Error.IMPORT_FAILED) {
        val input = app.contentResolver.openInputStream(source)
            ?: throw IOException("File could not be opened")
        State.Imported(input.use { packArchive.import(it) })
    }

    /** Android creates the file before anything is written. */
    private fun deleteIfEmpty(document: Uri) {
        try {
            val size = app.contentResolver.openFileDescriptor(document, "r")?.use { it.statSize }
            if (size == 0L) DocumentsContract.deleteDocument(app.contentResolver, document)
        } catch (e: Exception) {
            Log.w(TAG, "Empty file could not be deleted", e)
        }
    }

    private fun work(error: Error, block: suspend () -> State) {
        if (_state.value == State.Working) return
        _state.value = State.Working
        viewModelScope.launch(Dispatchers.IO) {
            _state.value = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Transfer failed", e)
                State.Failed(
                    when (e) {
                        is PackArchive.InvalidArchiveException -> Error.NOT_A_PACK
                        is PackArchive.NewerArchiveException -> Error.NEWER_VERSION
                        is PackArchive.NoPacksException -> Error.NO_PACKS
                        else -> error
                    }
                )
            }
        }
    }

    companion object {
        private const val TAG = "PackTransfer"

        /** Also named in res/xml/shared_files.xml */
        private const val SHARED_DIRECTORY = "shared_packs"

        fun fileName(packName: String): String {
            val name = packName.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim(' ', '.')
            return name.take(60).ifEmpty { "StickerLink" } + ".zip"
        }
    }
}
