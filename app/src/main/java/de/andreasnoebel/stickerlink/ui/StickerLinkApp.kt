package de.andreasnoebel.stickerlink.ui

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.andreasnoebel.stickerlink.ui.share.SharedImages
import de.andreasnoebel.stickerlink.ui.theme.StickerLinkTheme

@Composable
fun StickerLinkApp(
    darkTheme: Boolean,
    useDeviceColors: Boolean,
    shared: SharedImages? = null,
    packFile: Uri? = null,
    onClose: () -> Unit = {}
) {

    StickerLinkTheme(darkTheme, useDeviceColors) {
        Surface {
            Column(Modifier.fillMaxSize()) {
                AppNavHost(shared, packFile, onClose)
            }
        }
    }
}
