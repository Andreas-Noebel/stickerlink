package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EmojiSubScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var result: Pair<List<String>, Boolean>? = null
    private lateinit var picker: (String) -> Unit

    private fun show(vararg emojis: String): Unit = compose.setContent {
        EmojiSubScreen(
            File("/missing"), emojis.toList(),
            onDone = { chosen, forAll -> result = chosen to forAll },
            onNavigateBack = {},
            picker = { onPicked, _ -> picker = onPicked }
        )
    }

    private fun pick(vararg emojis: String) = emojis.forEach {
        compose.runOnIdle { picker(it) }
        compose.waitForIdle()
    }

    private fun done(): Pair<List<String>, Boolean>? {
        compose.onNodeWithText("Done").performClick()
        return result
    }

    @Test
    fun atMostThreeDifferentEmojisCanBeChosen() {
        show()
        compose.onNodeWithText("Pick up to 3 emojis", substring = true).assertIsDisplayed()
        pick("😀", "#️⃣", "😀", "🐱", "🐶", "🐭")
        compose.onNodeWithText("WhatsApp allows up to 3", substring = true).assertIsDisplayed()
        assertEquals(listOf("😀", "🐱", "🐶") to false, done())
    }

    @Test
    fun emojiCanBeReplacedAndUsedForAllStickers() {
        show("⭐")
        compose.onNodeWithContentDescription("Remove ⭐").performClick()
        pick("🐱")
        compose.onNodeWithText("Use these emojis for all stickers").performClick()
        assertEquals(listOf("🐱") to true, done())
    }

    @Test
    fun allEmojisCanBeRemoved() {
        show("⭐")
        compose.onNodeWithContentDescription("Remove ⭐").performClick()
        assertEquals(emptyList<String>() to false, done())
    }
}
