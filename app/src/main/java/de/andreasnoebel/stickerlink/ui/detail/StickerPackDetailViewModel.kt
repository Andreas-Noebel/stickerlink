package de.andreasnoebel.stickerlink.ui.detail

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.room.StickerPackDAO
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import de.andreasnoebel.stickerlink.whatsapp.WhatsAppStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class StickerPackDetailViewModel @Inject constructor(
    private val stickerPackDAO: StickerPackDAO,
    private val localStorageWrapper: LocalStorageWrapper,
    private val whatsAppStatus: WhatsAppStatus
) : ViewModel() {

    private val _stickerPack = MutableStateFlow<StickerPack?>(null)
    private val _stickerPackName = MutableStateFlow("")
    private val _trayIconUri = MutableStateFlow<Uri>(Uri.EMPTY)
    private val _stickerUris = MutableStateFlow<List<Uri>>(listOf())
    private val _addedToWhatsApp = MutableStateFlow<Boolean?>(null)
    private val _isLoading = MutableStateFlow(false)

    val stickerPackName = _stickerPackName.asStateFlow()
    val trayIconUri = _trayIconUri.asStateFlow()
    val stickerUris = _stickerUris.asStateFlow()
    val stickerPack = _stickerPack.asStateFlow()

    private val _sounds = MutableStateFlow<Map<Uri, File>>(emptyMap())

    /** The sounds of the stickers that have one */
    val sounds = _sounds.asStateFlow()

    /** Null if unknown, e.g. because WhatsApp is not installed */
    val addedToWhatsApp = _addedToWhatsApp.asStateFlow()

    fun checkWhatsAppStatus(stickerPackIdentifier: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _addedToWhatsApp.value = whatsAppStatus.isAdded(stickerPackIdentifier)
        }
    }

    fun fetchPackFiles(stickerPackIdentifier: String?) {

        if (stickerPackIdentifier == null)
            return

        _isLoading.value = true
        viewModelScope.launch(context = Dispatchers.IO) {
            // The pack can be deleted in a second window that was opened by sharing
            val pack = stickerPackDAO.findStickerPack(stickerPackIdentifier)
            _stickerPack.value = pack
            if (pack == null) {
                _isLoading.value = false
                return@launch
            }
            _stickerPackName.value = _stickerPack.value?.name.toString()
            _trayIconUri.value = localStorageWrapper.getTrayIconFile(pack)?.toUri() ?: Uri.EMPTY
            val stickers = localStorageWrapper.getStickerImageFiles(pack).orEmpty().map { it.toUri() }
            _sounds.value = stickers.zip(pack.stickers).mapNotNull { (uri, sticker) ->
                sticker.soundFileName
                    ?.let { localStorageWrapper.getStickerFile(pack.identifier, it) }
                    ?.takeIf { it.exists() }?.let { uri to it }
            }.toMap()
            _stickerUris.value = stickers

            _isLoading.value = false
        }

    }

    fun deleteStickerPack(onSuccess: () -> Unit, onError: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val stickPack = _stickerPack.value ?: throw IllegalStateException("Pack not set!")
            stickerPackDAO.delete(stickPack)
            localStorageWrapper.deleteStickerPack(stickPack)
            viewModelScope.launch { onSuccess() }
        }
    }



}