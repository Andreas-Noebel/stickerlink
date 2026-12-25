package de.andreasnoebel.stickerlink.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R

/** Marks a sticker that has a sound. */
@Composable
fun SoundBadge(modifier: Modifier = Modifier) {
    // No Surface, because that would block taps on the sticker below
    Icon(
        painterResource(R.drawable.ic_volume_up),
        contentDescription = stringResource(R.string.has_sound),
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .padding(4.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
            .padding(4.dp)
            .size(14.dp)
    )
}
