package de.andreasnoebel.stickerlink.ui.dashboard

import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.PackOrder
import de.andreasnoebel.stickerlink.persistence.UserPreferencesRepository
import de.andreasnoebel.stickerlink.persistence.room.StickerPackDAO
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import de.andreasnoebel.stickerlink.whatsapp.WhatsAppStatus
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val stickerPackDAO: StickerPackDAO,
    private val localStorageWrapper: LocalStorageWrapper,
    private val whatsAppStatus: WhatsAppStatus,
    private val preferences: UserPreferencesRepository
) : ViewModel() {

    data class DashboardUiState(
        /** Null until the packs have been loaded */
        val stickerPacks: List<PackOverview>? = null,
        val order: PackOrder = PackOrder.OLDEST_FIRST
    )

    /** @property addedToWhatsApp null if unknown, e.g. because WhatsApp is not installed */
    data class PackOverview(
        val identifier: String,
        val name: String,
        val stickerAmount: Int,
        val trayIcon: File? = null,
        val stickers: List<File> = emptyList(),
        val addedToWhatsApp: Boolean? = null,
        val isPinned: Boolean = false
    )

    /** From the oldest to the newest */
    private val packs = MutableStateFlow<List<PackOverview>?>(null)

    val uiState = combine(
        packs, preferences.getPackOrder, preferences.getPinnedPacks
    ) { packs, order, pinned ->
        DashboardUiState(packs?.arrange(order, pinned), order)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DashboardUiState())

    private var fetchJob: Job? = null

    fun fetchStickerPacks() {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val knownStatus = packs.value.orEmpty()
                    .associate { it.identifier to it.addedToWhatsApp }
                val loadedPacks = stickerPackDAO.getAllStickerPacks()
                    .map { it.toOverview(knownStatus[it.identifier]) }
                ensureActive()
                packs.value = loadedPacks

                // WhatsApp may have to start first, so the packs don't wait for its answer
                val checkedPacks = loadedPacks.map {
                    ensureActive()
                    it.copy(addedToWhatsApp = whatsAppStatus.isAdded(it.identifier))
                }
                ensureActive()
                packs.value = checkedPacks
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sticker packs could not be loaded", e)
            }
        }
    }

    fun deleteStickerPack(identifier: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val pack = stickerPackDAO.findStickerPack(identifier) ?: return@launch
            stickerPackDAO.delete(pack)
            localStorageWrapper.deleteStickerPack(pack)
            preferences.savePinned(identifier, false)
            fetchStickerPacks()
        }
    }

    fun setPinned(identifier: String, isPinned: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { preferences.savePinned(identifier, isPinned) }
    }

    fun setOrder(order: PackOrder) {
        viewModelScope.launch(Dispatchers.IO) { preferences.savePackOrder(order) }
    }

    /** Pinned packs come first, and are in the same order as the others. */
    private fun List<PackOverview>.arrange(order: PackOrder, pinned: Set<String>) = when (order) {
        PackOrder.OLDEST_FIRST -> this
        PackOrder.NEWEST_FIRST -> asReversed()
        PackOrder.NAME -> sortedWith(compareBy(nameCollator) { it.name })
    }.map { it.copy(isPinned = it.identifier in pinned) }.sortedByDescending { it.isPinned }

    private fun StickerPack.toOverview(addedToWhatsApp: Boolean?) = PackOverview(
        identifier = identifier,
        name = name,
        stickerAmount = stickers.size,
        trayIcon = localStorageWrapper.getTrayIconFile(this),
        stickers = localStorageWrapper.getStickerImageFiles(this).orEmpty(),
        addedToWhatsApp = addedToWhatsApp
    )

    private companion object {
        /** Follows the language, and "Pack 2" comes before "Pack 10" */
        val nameCollator: Comparator<Any> = Collator.getInstance().also {
            (it as? RuleBasedCollator)?.numericCollation = true
        }

        const val TAG = "Dashboard"
    }
}
