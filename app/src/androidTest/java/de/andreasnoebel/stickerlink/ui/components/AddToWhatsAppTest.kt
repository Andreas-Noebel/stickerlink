package de.andreasnoebel.stickerlink.ui.components

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.IntentCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.andreasnoebel.stickerlink.ui.create.components.MetadataField
import de.andreasnoebel.stickerlink.whatsapp.MetadataKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AddToWhatsAppTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun packGoesToTheAppThatDoesNotHaveIt() {
        val intent = Intent("add").forApps(listOf("com.whatsapp.w4b"), "Add")
        assertEquals("add", intent.action)
        assertEquals("com.whatsapp.w4b", intent.`package`)
    }

    @Test
    fun userChoosesBetweenTwoApps() {
        val intent = Intent("add").forApps(listOf("com.whatsapp", "com.whatsapp.w4b"), "Add")
        assertEquals(Intent.ACTION_CHOOSER, intent.action)
        val target = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals("add", target?.action)
        assertNull(target?.`package`)
    }

    @Test
    fun invalidLinkIsOnlyReportedAfterEnteringIt() {
        compose.setContent {
            Column {
                var link by remember { mutableStateOf("wrong") }
                MetadataField("Website", link, MetadataKind.LINK, { link = it })
                MetadataField("Author", "", MetadataKind.PUBLISHER, {})
            }
        }
        val hint = "This is not a web address, so it is left out."
        compose.onNodeWithText(hint).assertIsDisplayed()
        compose.onNodeWithText("“StickerLink”", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Website").performClick()
        compose.onAllNodesWithText(hint).assertCountEquals(0)
        compose.onNodeWithText("Author").performClick()
        compose.onNodeWithText(hint).assertIsDisplayed()
    }
}
