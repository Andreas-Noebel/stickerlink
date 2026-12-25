package de.andreasnoebel.stickerlink.ui.create.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.components.SoundBadge
import de.andreasnoebel.stickerlink.ui.components.stickerTile
import java.io.File

/** @param imageModifier for gestures that are more important than the click */
@Composable
fun StickerTile(
    sticker: File,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    isProcessing: Boolean = false,
    hasSound: Boolean = false
) {
    Surface(
        onClick = onClick,
        enabled = !isProcessing,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.aspectRatio(1f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            AsyncImage(
                model = sticker,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = imageModifier
                    .fillMaxSize()
                    .stickerTile()
                    .alpha(if (isProcessing) 0.3f else 1f)
            )
            if (hasSound) SoundBadge(Modifier.align(Alignment.BottomEnd))
            if (isProcessing) CircularWavyProgressIndicator(Modifier.size(40.dp))
        }
    }
}

/** An image that is still being added. Tapping it cancels that. */
@Composable
fun PendingStickerTile(preview: Any, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onCancel,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.aspectRatio(1f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            AsyncImage(
                model = preview,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .stickerTile()
                    .alpha(0.3f)
            )
            CircularWavyProgressIndicator(Modifier.size(40.dp))
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.cancel_import),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
