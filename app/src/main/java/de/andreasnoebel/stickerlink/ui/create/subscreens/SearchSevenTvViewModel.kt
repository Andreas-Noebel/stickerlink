package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import de.andreasnoebel.stickerlink.api.seventv.SevenTVClient
import de.andreasnoebel.stickerlink.api.seventv.SevenTVEmote
import de.andreasnoebel.stickerlink.api.seventv.SevenTVEmoteSearchPagingSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class SearchSevenTvViewModel @Inject constructor(
    private val sevenTVClient: SevenTVClient
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    /** In the order in which the emotes were selected */
    private val _selectedEmotes = MutableStateFlow(emptyList<SevenTVEmote>())
    val selectedEmotes = _selectedEmotes.asStateFlow()

    /** An empty query returns the most popular emotes. */
    val searchResult = _searchQuery
        .debounce { if (it.isBlank()) 0L else 300L }
        .map { it.trim() }
        .distinctUntilChanged()
        .flatMapLatest { query ->
            Pager(
                PagingConfig(
                    pageSize = SevenTVEmoteSearchPagingSource.PAGE_SIZE,
                    enablePlaceholders = false
                )
            ) { SevenTVEmoteSearchPagingSource(query, sevenTVClient) }.flow
        }
        .cachedIn(viewModelScope)

    fun searchSevenTV(query: String) {
        _searchQuery.value = query.take(SevenTVEmoteSearchPagingSource.MAX_QUERY_LENGTH)
    }

    /** Selects or deselects the emote. Nothing is selected beyond [maxSelectionSize]. */
    fun toggleEmote(emote: SevenTVEmote, maxSelectionSize: Int) {
        _selectedEmotes.update { selected ->
            when {
                selected.any { it.id == emote.id } -> selected.filter { it.id != emote.id }
                selected.size < maxSelectionSize -> selected + emote
                else -> selected
            }
        }
    }

    /** Stickers may have been added from elsewhere since the emotes were selected. */
    fun limitSelection(maxSelectionSize: Int) {
        _selectedEmotes.update { it.take(maxSelectionSize) }
    }

    fun clearSelection() {
        _selectedEmotes.value = emptyList()
    }
}
