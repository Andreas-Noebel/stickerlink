package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.andreasnoebel.stickerlink.sound.SoundRange
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundViewModel.SoundUiState
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundViewModel.Status
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SoundSubScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()
    private var state by mutableStateOf(
        SoundUiState(
            Status.READY, duration = 5_000, window = 0L..5_000L, peaks = List(80) { 0.5f },
            range = SoundRange(1_000, 3_500)
        )
    )

    private fun show(canRemove: Boolean = true) = compose.setContent {
        SoundSubScreen(
            File("/missing"), state, canRemove,
            onPlay = { events += "play" },
            onStop = { events += "stop" },
            onChooseFile = { events += "file" },
            onRemove = { events += "remove" },
            onDone = { events += "done" }
        )
    }

    @Test
    fun allActionsAreAvailable() {
        show()
        compose.onNodeWithText("1.0 s to 3.5 s").assertIsDisplayed()
        compose.onNodeWithText("2.5 of 9.9 s").assertIsDisplayed()
        compose.onNodeWithText("Play").performClick()
        state = state.copy(position = 1_200)
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Choose another file").performScrollTo().performClick()
        compose.onNodeWithText("Remove sound").performScrollTo().performClick()
        compose.onNodeWithText("Done").performClick()
        assertEquals(listOf("play", "stop", "file", "remove", "done"), events)
    }

    @Test
    fun positionIsOnlyShownForLongSounds() {
        show()
        compose.onAllNodesWithText("Position in the file").assertCountEquals(0)
        state = state.copy(duration = 60_000, window = 0L..20_000L)
        compose.onNodeWithText("Position in the file").assertIsDisplayed()
    }

    @Test
    fun onlyReadableSoundsCanBeUsed() {
        show(canRemove = false)
        compose.onNodeWithText("Done").assertIsEnabled()
        compose.onAllNodesWithText("Remove sound").assertCountEquals(0)
        state = SoundUiState(Status.LOADING)
        compose.onNodeWithText("Done").assertIsNotEnabled()
        state = SoundUiState(Status.FAILED)
        compose.onNodeWithText("Done").assertIsNotEnabled()
        compose.onNodeWithText("No sound could be read from this file.").assertIsDisplayed()
        compose.onNodeWithText("Choose another file").assertIsDisplayed()
    }
}
