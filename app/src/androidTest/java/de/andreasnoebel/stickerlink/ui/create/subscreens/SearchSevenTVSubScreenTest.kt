package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.andreasnoebel.stickerlink.api.seventv.SevenTVEmote
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class SearchSevenTVSubScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val done = LoadState.NotLoading(endOfPaginationReached = true)
    private val emotes = listOf("Pepe", "Kappa").map { SevenTVEmote(it, it, "", "") }
    private val toggled = mutableListOf<String>()

    private fun show(
        emotes: List<SevenTVEmote> = emptyList(),
        refresh: LoadState = done,
        append: LoadState = done,
        selected: List<SevenTVEmote> = emptyList(),
        maxSelectionSize: Int = 5
    ) {
        val pages = MutableStateFlow(PagingData.from(emotes, LoadStates(refresh, done, append)))
        compose.setContent {
            SearchSevenTVSubScreen(
                searchResults = pages.collectAsLazyPagingItems(),
                searchQuery = "query",
                selectedEmotes = selected,
                maxSelectionSize = maxSelectionSize,
                onUpdateSearchQuery = {},
                onToggleEmote = { toggled += it.id },
                onClearSelection = {},
                onAddEmotes = {},
                onNavigateBack = {}
            )
        }
    }

    @Test
    fun showsNamesAndSelection() {
        show(emotes, selected = emotes.take(1))
        compose.onNodeWithText("Pepe").assertIsOn()
        compose.onNodeWithText("1 of 5 selected").assertIsDisplayed()
        compose.onNodeWithText("Add").assertIsEnabled()
        compose.onNodeWithText("Kappa").performClick()
        assertEquals(listOf("Kappa"), toggled)
    }

    @Test
    fun fullSelectionCanOnlyBeReduced() {
        show(emotes, selected = emotes.take(1), maxSelectionSize = 1)
        compose.onNodeWithText("The pack is full").assertIsDisplayed()
        compose.onNodeWithText("Kappa").assertIsNotEnabled()
        compose.onNodeWithText("Pepe").assertIsEnabled()
    }

    @Test
    fun fullPackAcceptsNoEmotes() {
        show(emotes, maxSelectionSize = 0)
        compose.onNodeWithText("The pack is full").assertIsDisplayed()
        compose.onNodeWithText("Pepe").assertIsNotEnabled()
        compose.onNodeWithText("Add").assertIsNotEnabled()
    }

    @Test
    fun emptyResultIsExplained() {
        show()
        compose.onNodeWithText("No emotes found").assertIsDisplayed()
        compose.onAllNodesWithText("Try again").assertCountEquals(0)
    }

    @Test
    fun loadingIsNotReportedAsEmpty() {
        show(refresh = LoadState.Loading)
        compose.onAllNodesWithText("No emotes found").assertCountEquals(0)
    }

    @Test
    fun missingConnectionIsExplained() {
        show(refresh = LoadState.Error(IOException()))
        compose.onNodeWithText("7TV could not be reached. Check your internet connection.")
            .assertIsDisplayed()
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun failedNextPageKeepsTheResults() {
        show(emotes, append = LoadState.Error(IllegalStateException()))
        compose.onNodeWithText("Pepe").assertIsDisplayed()
        compose.onNodeWithText("7TV did not send any results. Please try again later.")
            .assertIsDisplayed()
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }
}
