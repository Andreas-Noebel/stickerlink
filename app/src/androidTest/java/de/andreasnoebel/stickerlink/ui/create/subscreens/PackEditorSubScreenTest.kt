package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.andreasnoebel.stickerlink.sound.StickerAudio
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.CreationUiState
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.PendingImport
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PackEditorSubScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()
    private var state by mutableStateOf(CreationUiState(suggestedName = "My stickers"))
    private val names get() = state.stickers.joinToString("") { it.name }

    private fun show(stickers: String = "") {
        state = state.copy(
            stickers = stickers.map { File("/missing", "$it") }, stickerTrayIcon = File("/missing/icon")
        )
        compose.setContent {
            PackEditorSubScreen(
                uiState = state,
                isEditing = false,
                onNameChanged = { state = state.copy(stickerPackName = it) },
                onMoveSticker = { sticker, target ->
                    val index = state.stickers.indexOf(target)
                    state = state.copy(
                        stickers = (state.stickers - sticker).toMutableList()
                            .apply { add(index, sticker) }
                    )
                },
                onPickSound = { events += "sound ${it.name}" },
                onCancelImport = { events += "cancel ${it.id}" },
                onAddFromLocalDevice = { events += "photos" },
                onAddFromSevenTv = { events += "7tv" },
                onAddFromURL = { events += it },
                onSaveClicked = { events += "save" },
                onClose = { events += "close" }
            )
        }
    }

    private fun sticker(position: Int) =
        compose.onNodeWithContentDescription("Sticker $position", useUnmergedTree = true)

    private fun SemanticsNodeInteraction.center() =
        fetchSemanticsNode().boundsInRoot.center

    @Test
    fun sourcesAreDirectlyAvailable() {
        show()
        compose.onNodeWithText("Create").assertIsNotEnabled()
        compose.onNodeWithText("Add 3 more stickers").assertIsDisplayed()
        compose.onNodeWithText("Photos").performClick()
        compose.onNodeWithText("7TV").performClick()
        compose.onNodeWithText("Link").performClick()
        compose.onNodeWithText("Add").assertIsNotEnabled()
        compose.onNodeWithText("Address of the image").performTextInput(" https://example.com/a.png ")
        compose.onNodeWithText("Add").performClick()
        assertEquals(listOf("photos", "7tv", "https://example.com/a.png"), events)
    }

    @Test
    fun soundsCanBeAddedAndAreMarked() {
        state = state.copy(sounds = mapOf(File("/missing", "b") to StickerAudio(File("/sound"))))
        show("abc")
        compose.onAllNodesWithContentDescription("With sound", useUnmergedTree = true)
            .assertCountEquals(1)
        sticker(1).performClick()
        compose.onNodeWithText("Add sound").performClick()
        sticker(2).performClick()
        compose.onNodeWithText("Sound").performClick()
        compose.waitForIdle()
        assertEquals(listOf("sound a", "sound b"), events)
    }

    @Test
    fun suggestedNameCanBeReplaced() {
        show("abc")
        compose.onNodeWithText("Create").assertIsEnabled()
        compose.onNodeWithContentDescription("Name of sticker pack").performTextInput("Cats")
        compose.onAllNodesWithText("My stickers", substring = true).assertCountEquals(0)
        assertEquals("Cats", state.stickerPackName)
    }

    @Test
    fun nameFollowsChangesFromOutside() {
        show("abc")
        val field = compose.onNodeWithContentDescription("Name of sticker pack")
        state = state.copy(stickerPackName = "Loaded")
        field.assertTextEquals("Loaded")
        for ((text, expected) in listOf(
            "Cats" to "Cats", "a".repeat(200) to "a".repeat(120), "" to ""
        )) {
            field.performTextReplacement(text)
            // The new text is reported with the next frame
            compose.waitForIdle()
            assertEquals(expected, state.stickerPackName)
        }
        compose.onNodeWithText("My stickers", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun correctionWhenLeavingTheNameIsKept() {
        show("abc")
        val field = compose.onNodeWithContentDescription("Name of sticker pack")
        field.performTextInput("Cat")
        compose.waitForIdle()
        // Keyboards may correct the text and finish typing without a frame in between
        compose.mainClock.autoAdvance = false
        field.performTextReplacement("Cats")
        field.performImeAction()
        compose.mainClock.autoAdvance = true
        field.assertTextEquals("Cats").assertIsNotFocused()
        assertEquals("Cats", state.stickerPackName)
    }

    @Test
    fun stickerCanBeDraggedToAnotherPosition() {
        show("abc")
        val distance = sticker(3).center() - sticker(1).center()
        sticker(1).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(distance / 10f) }
            up()
        }
        compose.waitForIdle()
        assertEquals("bca", names)
        // Dropping a sticker is not a click
        compose.onAllNodesWithText("Remove").assertCountEquals(0)
    }

    @Test
    fun holdingAStickerWithoutMovingChangesNothing() {
        show("abc")
        sticker(2).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(1f, 1f))
            up()
        }
        compose.waitForIdle()
        assertEquals("abc", names)
        compose.onAllNodesWithText("Remove").assertCountEquals(0)
        sticker(2).performClick()
        compose.onNodeWithText("Remove").assertIsDisplayed()
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun screenReadersCanMoveStickers() {
        show("abc")
        compose.onNodeWithContentDescription("Sticker 2")
            .performCustomAccessibilityActionWithLabel("Move forward")
        assertEquals("bac", names)
    }

    @Test
    fun pendingImportsAreShownAndBlockSaving() {
        state = state.copy(pendingImports = List(2) { PendingImport(it.toLong(), "") })
        show("abc")
        compose.onNodeWithText("Adding 2 stickers…").assertIsDisplayed()
        compose.onNodeWithText("Create").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Keep editing").performClick()
        state = state.copy(pendingImports = state.pendingImports.take(1))
        compose.onNodeWithContentDescription("Cancel import").performClick()
        assertEquals(listOf("cancel 0"), events)
    }
}
