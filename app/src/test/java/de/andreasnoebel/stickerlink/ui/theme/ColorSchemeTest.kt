package de.andreasnoebel.stickerlink.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorSchemeTest {

    @Test
    fun lightTextIsReadable() = assertReadable(TealLightColorScheme)

    @Test
    fun darkTextIsReadable() = assertReadable(TealDarkColorScheme)

    /** 4.5 is the contrast that WCAG AA requires for normal text. */
    private fun assertReadable(colors: ColorScheme) = with(colors) {
        val surfaces = listOf(
            surface, surfaceContainerLowest, surfaceContainerLow, surfaceContainer,
            surfaceContainerHigh, surfaceContainerHighest
        )
        val pairs = surfaces.flatMap {
            listOf(onSurface to it, onSurfaceVariant to it, primary to it, secondary to it, error to it)
        } + listOf(
            onPrimary to primary,
            onPrimaryContainer to primaryContainer,
            onSecondary to secondary,
            onSecondaryContainer to secondaryContainer,
            onTertiary to tertiary,
            onTertiaryContainer to tertiaryContainer,
            onError to error,
            onErrorContainer to errorContainer,
            onBackground to background,
            inverseOnSurface to inverseSurface,
            inversePrimary to inverseSurface
        )
        pairs.forEach { (text, background) ->
            val contrast = contrast(text, background)
            assertTrue("$text on $background: $contrast", contrast >= 4.5f)
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }
}
