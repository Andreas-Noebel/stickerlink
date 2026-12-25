package de.andreasnoebel.stickerlink.ui.theme

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** Android derives colors from the wallpaper since version 12. */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
val deviceColorsAvailable get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** @param useDeviceColors ignored if the device does not provide colors */
@Composable
fun StickerLinkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useDeviceColors: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = when {
        useDeviceColors && deviceColorsAvailable -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> TealDarkColorScheme
        else -> TealLightColorScheme
    }

    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        typography = Typography,
        shapes = Shapes,
        content = content
    )
}
