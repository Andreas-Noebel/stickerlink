package de.andreasnoebel.stickerlink.ui.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.StickerRenderer
import de.andreasnoebel.stickerlink.ui.components.FullSheet
import de.andreasnoebel.stickerlink.ui.components.stickerTile
import de.andreasnoebel.stickerlink.ui.create.components.FrameControls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/** Chooses padding and border of new stickers. Every change is saved immediately. */
@Composable
fun DefaultLookSheet(
    look: StickerEdit,
    onLookChanged: (StickerEdit) -> Unit,
    onDismiss: () -> Unit
) {
    FullSheet(stringResource(R.string.default_look), onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                ExampleSticker(
                    look,
                    Modifier
                        .size(160.dp)
                        .stickerTile(MaterialTheme.colorScheme.surfaceContainerHighest)
                )
            }
            FrameControls(look, onLookChanged)
            Text(
                stringResource(R.string.default_look_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun ExampleSticker(look: StickerEdit, modifier: Modifier = Modifier) {
    val currentLook by rememberUpdatedState(look)
    var sticker by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(Unit) {
        val example = withContext(Dispatchers.Default) { exampleImage() }
        // Skips values if the slider is moved faster than they can be shown
        snapshotFlow { currentLook }.conflate().collect {
            sticker = withContext(Dispatchers.Default) { StickerRenderer.render(example, it) }
        }
    }
    Box(modifier) {
        sticker?.let {
            Image(it.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize())
        }
    }
}

private fun exampleImage(): Bitmap {
    val emoji = "😺"
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 400f
        textAlign = Paint.Align.CENTER
    }
    val size = 512
    return createBitmap(size, size).also {
        val baseline = size / 2f - (paint.ascent() + paint.descent()) / 2
        Canvas(it).drawText(emoji, size / 2f, baseline, paint)
    }
}
