package de.andreasnoebel.stickerlink.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Same background for every sticker, so that cut out images and photos look even in a grid. */
@Composable
fun Modifier.stickerTile(color: Color = MaterialTheme.colorScheme.surfaceContainerHigh) =
    clip(MaterialTheme.shapes.medium)
        .background(color)
        .padding(8.dp)
        .clip(RoundedCornerShape(8.dp))
