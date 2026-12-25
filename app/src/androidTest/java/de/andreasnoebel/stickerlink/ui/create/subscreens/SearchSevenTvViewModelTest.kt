package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.andreasnoebel.stickerlink.api.seventv.SevenTVClient
import de.andreasnoebel.stickerlink.api.seventv.SevenTVEmote
import de.andreasnoebel.stickerlink.api.seventv.SevenTVSearchEmoteResult
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchSevenTvViewModelTest {

    private val viewModel = SearchSevenTvViewModel(object : SevenTVClient {
        override suspend fun searchEmotes(
            searchTerm: String, offset: Int, limit: Int, retry: Int
        ) = SevenTVSearchEmoteResult(emptyList(), 0)
    })

    private fun emote(id: String) = SevenTVEmote("name", id, "link", "preview")
    private val selectedIds get() = viewModel.selectedEmotes.value.map { it.id }

    @Test
    fun selectionKeepsOrderAndLimit() {
        listOf("c", "a", "b").forEach { viewModel.toggleEmote(emote(it), 2) }
        assertEquals(listOf("c", "a"), selectedIds)

        // A full selection can still be reduced
        viewModel.toggleEmote(emote("c"), 2)
        assertEquals(listOf("a"), selectedIds)
    }

    @Test
    fun selectionSurvivesNewSearch() {
        viewModel.toggleEmote(emote("a"), 5)
        viewModel.searchSevenTV("pepe")
        assertEquals(listOf("a"), selectedIds)
    }

    @Test
    fun selectionShrinksWithTheFreeSlots() {
        listOf("a", "b", "c").forEach { viewModel.toggleEmote(emote(it), 5) }
        viewModel.limitSelection(2)
        assertEquals(listOf("a", "b"), selectedIds)
        viewModel.clearSelection()
        assertEquals(emptyList<String>(), selectedIds)
    }

    @Test
    fun queryIsLimitedToWhatTheApiAccepts() {
        viewModel.searchSevenTV("p".repeat(150))
        assertEquals(100, viewModel.searchQuery.value.length)
    }
}
