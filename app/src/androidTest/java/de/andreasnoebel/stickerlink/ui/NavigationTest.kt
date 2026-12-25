package de.andreasnoebel.stickerlink.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.BackEventCompat
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.MainActivity
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.PackArchive
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses the real app with one additional sticker pack. */
@RunWith(AndroidJUnit4::class)
class NavigationTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val storage = LocalStorageWrapper(context)
    private val database =
        Room.databaseBuilder(context, AppDatabase::class.java, "database-name").build()
    private lateinit var activity: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        deletePack()
        runBlocking {
            PackArchive(storage, database.stickerPackDao()).import(packFile().inputStream())
        }
        activity = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        activity.close()
        deletePack()
        database.close()
    }

    private fun deletePack() = runBlocking {
        database.stickerPackDao().findStickerPack(ID)?.let { database.stickerPackDao().delete(it) }
        storage.deleteStickerPack(ID)
    }

    private fun packFile(): ByteArray {
        val image = ByteArrayOutputStream().also {
            @Suppress("DEPRECATION")
            Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
                .compress(Bitmap.CompressFormat.WEBP, 90, it)
        }.toByteArray()
        val stickers = List(3) { """{"image": "image", "emojis": ["⭐"]}""" }
        val manifest = """{"version": 1, "packs": [{"identifier": "$ID", "imageDataVersion": "1",
            "name": "$NAME", "stickers": $stickers}]}"""
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use {
            it.putNextEntry(ZipEntry("image"))
            it.write(image)
            it.putNextEntry(ZipEntry("stickerlink.json"))
            it.write(manifest.encodeToByteArray())
        }
        return output.toByteArray()
    }

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        runCatching { compose.onNodeWithText(text).assertIsDisplayed() }.isSuccess
    }

    /** Waits until the packs are loaded, because the button is only shown then. */
    private fun openHome() {
        waitFor("Your packs")
        compose.waitUntil(5_000) {
            runCatching {
                compose.onNodeWithContentDescription("New pack").assertIsDisplayed()
            }.isSuccess
        }
    }

    private fun openPack() {
        waitFor("Your packs")
        compose.waitUntil(5_000) {
            runCatching {
                compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(NAME))
            }.isSuccess
        }
        compose.onNodeWithText(NAME).performClick()
        waitFor("Edit")
    }

    private fun openEditor() {
        compose.onNodeWithText("Edit").performClick()
        waitFor("Photos")
    }

    private val nameField get() = compose.onNodeWithContentDescription("Name of sticker pack")

    private fun pressBack() {
        activity.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun everyScreenLeadsBackToTheOneBefore() {
        openPack()
        openEditor()
        compose.onNodeWithContentDescription("Sticker 1", useUnmergedTree = true).performClick()
        waitFor("Emojis")
        compose.onNodeWithText("Emojis").performClick()
        waitFor("Use these emojis for all stickers")
        pressBack()
        waitFor("Photos")
        pressBack()
        waitFor("Edit")
        pressBack()
        waitFor("Your packs")
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("Appearance")
        compose.onNodeWithText("Licenses").performScrollTo().performClick()
        waitFor("Bangers")
        pressBack()
        waitFor("Licenses")
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Your packs")
    }

    @Test
    fun screensAndChangesSurviveRecreation() {
        openPack()
        openEditor()
        nameField.performTextReplacement("Changed")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Sticker 2", useUnmergedTree = true).performClick()
        waitFor("Emojis")
        compose.onNodeWithText("Emojis").performClick()
        waitFor("Use these emojis for all stickers")

        activity.recreate()
        waitFor("Use these emojis for all stickers")
        pressBack()
        waitFor("Photos")
        nameField.assertTextEquals("Changed")
        // The changes are only lost after asking
        pressBack()
        waitFor("Discard")
        compose.onNodeWithText("Discard").performClick()
        waitFor(NAME)
        // Opening it again starts from the beginning
        openEditor()
        compose.waitUntil(5_000) {
            runCatching { nameField.assertTextEquals(NAME) }.isSuccess
        }
    }

    @Test
    fun savingLeadsBackToThePack() {
        openPack()
        openEditor()
        nameField.performTextReplacement("Renamed")
        compose.waitForIdle()
        compose.onNodeWithText("Save").performClick()
        waitFor("Renamed")
        waitFor("Edit")
        pressBack()
        waitFor("Your packs")
    }

    @Test
    fun tappingBackTwiceOnlyLeavesOneScreen() {
        openPack()
        compose.mainClock.autoAdvance = false
        repeat(2) {
            compose.onNodeWithContentDescription("Back").performClick()
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.autoAdvance = true
        waitFor("Your packs")
        assertEquals(Lifecycle.State.RESUMED, activity.state)
    }

    @Test
    fun newPackCanBeClosedWhileItStillGrows() {
        openHome()
        repeat(2) {
            compose.mainClock.autoAdvance = false
            compose.onNodeWithContentDescription("New pack").performClick()
            compose.mainClock.advanceTimeBy(100)
            pressBackWithoutWaiting()
            compose.mainClock.autoAdvance = true
            openHome()
        }
        compose.onNodeWithContentDescription("New pack").performClick()
        waitFor("Photos")
        compose.onNodeWithContentDescription("Close").performClick()
        waitFor("Your packs")
        compose.onNodeWithText("Photos").assertDoesNotExist()
    }

    @Test
    fun screenIsCompleteAgainAfterCancellingTheBackGesture() {
        waitFor("Your packs")
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("Appearance")
        compose.waitForIdle()
        fun bounds() = compose.onNodeWithText("Appearance").fetchSemanticsNode().boundsInRoot
        val before = bounds()

        activity.onActivity {
            it.onBackPressedDispatcher.dispatchOnBackStarted(backEvent(0f))
            it.onBackPressedDispatcher.dispatchOnBackProgressed(backEvent(0.5f))
        }
        compose.waitForIdle()
        assertNotEquals(before, bounds())
        activity.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        assertEquals(before, bounds())
        compose.onNodeWithText("Your packs").assertDoesNotExist()
    }

    @Test
    fun stickerCanBeEditedAndClosed() {
        openPack()
        openEditor()
        compose.onNodeWithContentDescription("Sticker 1", useUnmergedTree = true).performClick()
        waitFor("Emojis")
        compose.onNodeWithText("Edit").performClick()
        waitFor("Edit sticker")
        compose.onNodeWithContentDescription("Preview").assertIsDisplayed()
        pressBack()
        waitFor("Photos")
        compose.onNodeWithContentDescription("Sticker 1", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    private fun backEvent(progress: Float) =
        BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)

    private fun pressBackWithoutWaiting() {
        activity.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    private companion object {
        const val ID = "navigation_test"
        const val NAME = "Navigation test"
    }
}
