package de.andreasnoebel.stickerlink

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import dagger.hilt.android.AndroidEntryPoint
import de.andreasnoebel.stickerlink.persistence.ThemeMode
import de.andreasnoebel.stickerlink.ui.StickerLinkApp
import de.andreasnoebel.stickerlink.ui.share.SharedImages
import de.andreasnoebel.stickerlink.ui.transfer.packFileFrom

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var isSharing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showBehindSystemBars()
        // Android repeats the old intent if the app is opened again from the list of recent apps
        val isRepeated = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        isSharing = savedInstanceState?.getBoolean(KEY_IS_SHARING) ?: !isRepeated
        val packFile = if (isSharing) packFileFrom(intent) else null
        val shared = if (isSharing && packFile == null) SharedImages.from(intent) else null

        setContent {
            // Waits for the settings, so that the app doesn't start in the wrong colors
            val appearance = viewModel.appearance.collectAsState().value ?: return@setContent
            val darkTheme = when (appearance.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Unlike a LaunchedEffect, this runs before the first frame is drawn
            DisposableEffect(darkTheme) {
                showBehindSystemBars(darkTheme)
                onDispose { }
            }
            StickerLinkApp(
                darkTheme, appearance.useDeviceColors, shared, packFile, onClose = ::finish
            )
        }
    }

    /** The start screen is always dark. */
    private fun showBehindSystemBars(darkTheme: Boolean = true) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme }
        enableEdgeToEdge(style, style)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_IS_SHARING, isSharing)
    }

    private companion object {
        const val KEY_IS_SHARING = "is_sharing"
    }
}
