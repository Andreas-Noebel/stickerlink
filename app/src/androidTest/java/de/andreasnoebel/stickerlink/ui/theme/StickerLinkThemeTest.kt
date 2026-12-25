package de.andreasnoebel.stickerlink.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StickerLinkThemeTest {

    @get:Rule
    val compose = createComposeRule()

    private fun primaryColor(darkTheme: Boolean, useDeviceColors: Boolean): Color {
        var color = Color.Unspecified
        compose.setContent {
            StickerLinkTheme(darkTheme, useDeviceColors) {
                color = MaterialTheme.colorScheme.primary
            }
        }
        compose.waitForIdle()
        return color
    }

    @Test
    fun usesOwnColorsByDefault() =
        assertEquals(TealLightColorScheme.primary, primaryColor(false, useDeviceColors = false))

    @Test
    fun usesOwnDarkColors() =
        assertEquals(TealDarkColorScheme.primary, primaryColor(true, useDeviceColors = false))

    @Test
    fun usesDeviceColorsOnRequest() {
        assumeTrue(deviceColorsAvailable)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val expected = if (deviceColorsAvailable) dynamicLightColorScheme(context).primary else null
        assertEquals(expected, primaryColor(false, useDeviceColors = true))
    }
}
