package de.andreasnoebel.stickerlink.ui.detail

import android.net.Uri
import android.view.KeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class StickerPackDetailsTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private fun show(addedToWhatsApp: Boolean, amount: Int = 3) = compose.setContent {
        StickerPackDetails(
            name = "Test pack",
            publisher = "Author",
            trayIcon = Uri.EMPTY,
            stickers = List(amount) { Uri.parse("file:///missing$it.webp") },
            addedToWhatsApp = addedToWhatsApp,
            sounds = mapOf(Uri.parse("file:///missing1.webp") to File("/missing.opus")),
            onEdit = { events += "edit" },
            onAddToWhatsApp = { events += "add" }
        )
    }

    /** Of the preview if it is open, otherwise of the tile */
    private fun bounds(sticker: Int) = compose
        .onAllNodesWithContentDescription("Sticker $sticker", useUnmergedTree = true)
        .fetchSemanticsNodes().last().boundsInRoot

    @Test
    fun newPackCanBeAddedAndEdited() {
        show(addedToWhatsApp = false)
        compose.onNodeWithText("3 stickers · Author").assertIsDisplayed()
        compose.onNodeWithText("Add to WhatsApp").performClick()
        compose.onNodeWithText("Edit").performClick()
        assertEquals(listOf("add", "edit"), events)
    }

    @Test
    fun addedPackIsNotOfferedAgain() {
        show(addedToWhatsApp = true)
        compose.onNodeWithContentDescription("Added to WhatsApp").assertIsDisplayed()
        compose.onAllNodesWithText("Add to WhatsApp").assertCountEquals(0)
    }

    @Test
    fun stickersCanBeViewedOneAfterAnother() {
        show(addedToWhatsApp = false)
        compose.onNodeWithContentDescription("Sticker 2").performClick()
        compose.onNodeWithText("2 / 3").assertIsDisplayed()
        // Espresso's pressBack() fails on slow devices, because it only waits 10 seconds for the focus
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("2 / 3").fetchSemanticsNodes().isEmpty()
        }
        compose.onAllNodesWithText("2 / 3").assertCountEquals(0)
    }

    @Test
    fun tappingAStickerWithSoundDoesNotCloseThePreview() {
        show(addedToWhatsApp = false)
        compose.onAllNodesWithContentDescription("With sound").assertCountEquals(1)
        compose.onNodeWithContentDescription("Sticker 2").performClick()
        compose.onNodeWithText("Tap the sticker to play its sound").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sticker 2").performClick()
        compose.onNodeWithText("2 / 3").assertIsDisplayed()

        compose.onNodeWithText("2 / 3").performTouchInput { swipeLeft(width * 0.7f, width * 0.3f) }
        compose.onNodeWithText("3 / 3").assertIsDisplayed()
        compose.onAllNodesWithText("Tap the sticker to play its sound").assertCountEquals(0)
        compose.onNodeWithContentDescription("Sticker 3").performClick()
        compose.onAllNodesWithText("3 / 3").assertCountEquals(0)
    }

    @Test
    fun stickerGrowsOutOfItsTileAndShrinksIntoTheOneShownLast() {
        show(addedToWhatsApp = false)
        val first = bounds(1)
        val third = bounds(3)
        compose.onNodeWithContentDescription("Sticker 1").performClick()
        compose.waitForIdle()
        val large = bounds(1)
        assertTrue(large.width > first.width * 2)

        repeat(2) {
            compose.onNodeWithText("${it + 1} / 3").performTouchInput { swipeLeft(width * 0.7f, width * 0.3f) }
        }
        compose.onNodeWithText("3 / 3").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("3 / 3").performClick()
        compose.mainClock.advanceTimeBy(320)
        val almostClosed = bounds(3)
        assertEquals(third.center.x, almostClosed.center.x, 20f)
        assertEquals(third.center.y, almostClosed.center.y, 20f)
        // Without the margin around the image
        assertTrue(almostClosed.width in third.width * 0.8f..third.width)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onAllNodesWithText("3 / 3").assertCountEquals(0)
        assertEquals(third, bounds(3))
    }

    @Test
    fun packScrollsToTheStickerThatIsShown() {
        show(addedToWhatsApp = false, amount = 30)
        // One row above the last one, which can be partly covered
        val index = (1..30).last {
            compose.onNodeWithContentDescription("Sticker $it").isDisplayed()
        } - 3
        compose.onAllNodesWithContentDescription("Sticker 30").assertCountEquals(0)
        compose.onNodeWithContentDescription("Sticker $index").performClick()
        (index until 30).forEach {
            compose.onNodeWithText("$it / 30").performTouchInput { swipeLeft(width * 0.7f, width * 0.3f) }
        }
        compose.onNodeWithText("30 / 30").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Sticker 30").assertIsDisplayed()
    }
}
