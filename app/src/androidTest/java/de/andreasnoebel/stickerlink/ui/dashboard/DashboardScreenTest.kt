package de.andreasnoebel.stickerlink.ui.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel.DashboardUiState
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel.PackOverview
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DashboardScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private fun show(packs: List<PackOverview>?) = compose.setContent {
        DashboardScreen(
            uiState = DashboardUiState(packs),
            onOpenSettings = {},
            onOpenStickerCreation = { events += "create" },
            onOpenStickerDetailScreen = { events += it },
            onAddToWhatsApp = { identifier, name -> events += "add $identifier $name" },
            onEditPack = { events += "edit $it" },
            onSharePack = { identifier, name -> events += "share $identifier $name" },
            onDeletePack = { events += "delete $it" },
            onPinPack = { identifier, isPinned -> events += "pin $identifier $isPinned" },
            onOrderChosen = { events += "order $it" }
        )
    }

    @Test
    fun loadingIsNotReportedAsEmpty() {
        show(null)
        compose.onAllNodesWithText("No sticker packs yet").assertCountEquals(0)
    }

    @Test
    fun introductionLeadsToTheFirstPack() {
        show(emptyList())
        compose.onNodeWithText("No sticker packs yet").assertIsDisplayed()
        compose.onNodeWithText("Create sticker pack").performClick()
        assertEquals(listOf("create"), events)
    }

    @Test
    fun statusIsOnlyShownIfKnown() {
        show(
            listOf(
                PackOverview("a", "A", 12, addedToWhatsApp = true),
                PackOverview("b", "B", 1, addedToWhatsApp = false),
                PackOverview("c", "C", 5)
            )
        )
        listOf("12 stickers", "1 sticker", "5 stickers").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onAllNodesWithContentDescription("Added to WhatsApp", useUnmergedTree = true)
            .assertCountEquals(1)
        // Only offered for the pack that is not in WhatsApp, and does not open the pack
        compose.onNodeWithContentDescription("Add to WhatsApp").performClick()
        assertEquals(listOf("add b B"), events)
        events.clear()
        compose.onNodeWithText("B").performClick()
        assertEquals(listOf("b"), events)
    }

    @Test
    fun holdingAPackOffersActions() {
        show(listOf(PackOverview("a", "A", 3), PackOverview("b", "B", 3)))
        fun choose(action: String) {
            compose.onNodeWithText("B").performTouchInput { longClick() }
            compose.onNodeWithText(action).performClick()
            compose.waitForIdle()
        }
        choose("Edit")
        choose("Share")
        choose("Delete")
        // Only deletes after asking
        assertEquals(listOf("edit b", "share b B"), events)
        compose.onNodeWithText("Abort").performClick()
        choose("Delete")
        compose.onNodeWithText("Delete").performClick()
        assertEquals(listOf("edit b", "share b B", "delete b"), events)
    }

    @Test
    fun packsCanBePinned() {
        show(listOf(PackOverview("a", "A", 3, isPinned = true), PackOverview("b", "B", 3)))
        compose.onAllNodesWithContentDescription("Pinned", useUnmergedTree = true)
            .assertCountEquals(1)
        compose.onNodeWithText("A").performTouchInput { longClick() }
        compose.onNodeWithText("Unpin").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("B").performTouchInput { longClick() }
        compose.onNodeWithText("Pin to top").performClick()
        compose.waitForIdle()
        assertEquals(listOf("pin a false", "pin b true"), events)
    }

    @Test
    fun orderCanBeChosen() {
        show(listOf(PackOverview("a", "A", 3), PackOverview("b", "B", 3)))
        compose.onNodeWithContentDescription("Sort packs").performClick()
        compose.onNodeWithText("Oldest first").assertIsSelected()
        compose.onNodeWithText("By name").performClick()
        compose.waitForIdle()
        assertEquals(listOf("order NAME"), events)
    }

    @Test
    fun singlePackCannotBeSorted() {
        show(listOf(PackOverview("a", "A", 3)))
        compose.onAllNodesWithContentDescription("Sort packs").assertCountEquals(0)
    }

    @Test
    fun packMovedToTheTopIsVisible() {
        var packs by mutableStateOf(List(30) { PackOverview("$it", "Pack $it", 3) })
        compose.setContent {
            DashboardScreen(DashboardUiState(packs), {}, {}, {}, { _, _ -> })
        }
        compose.onNodeWithText("Pack 0").assertIsDisplayed()
        packs = listOf(packs[20]) + (packs - packs[20])
        compose.waitForIdle()
        compose.onNodeWithText("Pack 20").assertIsDisplayed()

        // The position is kept if the user has scrolled
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(10)
        compose.onNodeWithText("Pack 9").assertIsDisplayed()
        packs = listOf(packs[25]) + (packs - packs[25])
        compose.waitForIdle()
        compose.onNodeWithText("Pack 9").assertIsDisplayed()
    }
}
