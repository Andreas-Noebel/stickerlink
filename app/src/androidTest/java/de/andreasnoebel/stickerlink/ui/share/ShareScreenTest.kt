package de.andreasnoebel.stickerlink.ui.share

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel.PackOverview
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShareScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private fun show(shared: SharedImages, packs: List<PackOverview>?) = compose.setContent {
        ShareScreen(shared, packs, { events += "new" }, { events += it }, { events += "close" })
    }

    private val shared = SharedImages(link = "https://example.invalid/a.gif")

    @Test
    fun packCanBePickedUnlessItIsFull() {
        show(shared, listOf(PackOverview("a", "Cats", 29), PackOverview("b", "Dogs", 30)))
        compose.onNodeWithText("29 stickers").assertIsDisplayed()
        compose.onNodeWithText("This pack is full").assertIsDisplayed()
        compose.onNodeWithText("Dogs").performClick()
        compose.onNodeWithText("Cats").performClick()
        compose.onNodeWithText("New pack").performClick()
        assertEquals(listOf("a", "new"), events)
    }

    @Test
    fun nothingCanBePickedWhileLoading() {
        show(shared, null)
        compose.onNodeWithText("https://example.invalid/a.gif").assertIsDisplayed()
        compose.onAllNodesWithText("New pack").assertCountEquals(0)
    }

    @Test
    fun missingImageIsExplained() {
        show(SharedImages(), listOf(PackOverview("a", "Cats", 3)))
        compose.onNodeWithText("No image or link was found in what you shared.").assertIsDisplayed()
        compose.onAllNodesWithText("Cats").assertCountEquals(0)
    }
}
