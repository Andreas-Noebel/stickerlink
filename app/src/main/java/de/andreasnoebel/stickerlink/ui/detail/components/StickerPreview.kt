package de.andreasnoebel.stickerlink.ui.detail.components

import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.LifecycleStartEffect
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.sound.SoundPlayer
import de.andreasnoebel.stickerlink.ui.Transitions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Shows one sticker as large as possible above the pack. The others can be reached by swiping.
 *
 * It grows out of its tile, and shrinks into the tile of the sticker that is shown at the end.
 *
 * @param sounds of the stickers that have one. Tapping such a sticker plays it instead of closing.
 * @param tileBounds place of a sticker on the screen, or null if it is not visible
 * @param onStickerShown called with the sticker whose tile is empty in the meantime
 */
@Composable
fun StickerPreview(
    stickers: List<Uri>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sounds: Map<Uri, File> = emptyMap(),
    tileBounds: (index: Int) -> Rect? = { null },
    onStickerShown: suspend (index: Int) -> Unit = {}
) {
    val pagerState = rememberPagerState(initialIndex) { stickers.size }
    val scope = rememberCoroutineScope()
    // 0 is as large as the tile, 1 is the whole preview
    val progress = remember { Animatable(0f) }
    var isLoaded by remember { mutableStateOf(false) }
    var isOpen by remember { mutableStateOf(false) }
    var pagerBounds by remember { mutableStateOf(Rect.Zero) }

    LaunchedEffect(Unit) {
        // Otherwise an empty tile would grow at first
        withTimeoutOrNull(MAX_LOADING_TIME) { snapshotFlow { isLoaded }.first { it } }
        isOpen = true
        launch { progress.animateTo(1f, Transitions.glide()) }
        snapshotFlow { pagerState.settledPage }.collect { onStickerShown(it) }
    }

    val player = remember { SoundPlayer() }
    LaunchedEffect(pagerState.currentPage) { player.stop() }
    LifecycleStartEffect(Unit) { onStopOrDispose { player.stop() } }

    val close: () -> Unit = {
        scope.launch {
            progress.animateTo(0f, Transitions.glide())
            onDismiss()
        }
    }
    PredictiveBackHandler { events ->
        try {
            // The rest follows when the finger is lifted
            events.collect { progress.snapTo(1 - it.progress / 2) }
            close()
        } catch (e: CancellationException) {
            scope.launch { progress.animateTo(1f, Transitions.glide()) }
            throw e
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        modifier = modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = DIMMED * progress.value) }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.close),
                onClick = close
            )
            .safeDrawingPadding()
    ) {
        HorizontalPager(
            pagerState,
            contentPadding = PaddingValues(horizontal = 32.dp),
            pageSpacing = 16.dp,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f, fill = false)
                .onPlaced { pagerBounds = it.boundsInRoot() }
                .graphicsLayer {
                    val tile = tileBounds(pagerState.currentPage)
                    // The sticker is in the center and as high as the pager
                    if (tile != null && !pagerBounds.isEmpty) {
                        val scale = lerp(tile.height / pagerBounds.height, 1f, progress.value)
                        scaleX = scale
                        scaleY = scale
                        val distance = tile.center - pagerBounds.center
                        translationX = distance.x * (1 - progress.value)
                        translationY = distance.y * (1 - progress.value)
                    } else {
                        alpha = progress.value
                    }
                    if (!isOpen) alpha = 0f
                }
        ) { index ->
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                val tileColor = MaterialTheme.colorScheme.surfaceContainerHigh
                val color = MaterialTheme.colorScheme.surface
                val playLabel = stringResource(R.string.play)
                AsyncImage(
                    model = stickers[index],
                    contentDescription = stringResource(R.string.sticker_position, index + 1),
                    contentScale = ContentScale.Fit,
                    onSuccess = { if (index == initialIndex) isLoaded = true },
                    onError = { if (index == initialIndex) isLoaded = true },
                    modifier = Modifier
                        .widthIn(max = 480.dp)
                        .aspectRatio(1f)
                        // The neighbors do not come out of the tile
                        .graphicsLayer {
                            alpha = if (index == pagerState.currentPage) 1f else progress.value
                        }
                        .clip(MaterialTheme.shapes.extraLarge)
                        .drawBehind { drawRect(lerp(tileColor, color, progress.value)) }
                        .then(
                            sounds[stickers[index]]?.let { sound ->
                                Modifier.clickable(onClickLabel = playLabel) { player.play(sound) }
                            } ?: Modifier
                        )
                        .fillMaxSize()
                        .padding(24.dp)
                )
            }
        }
        Text(
            "${pagerState.currentPage + 1} / ${stickers.size}",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.graphicsLayer { alpha = progress.value }
        )
        // Always takes up the same space, so that the sticker does not move while swiping
        if (sounds.isNotEmpty()) Text(
            if (stickers[pagerState.currentPage] in sounds) stringResource(R.string.tap_to_play)
            else "",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.graphicsLayer { alpha = progress.value }
        )
    }
}

/** In milliseconds */
private const val MAX_LOADING_TIME = 200L

private const val DIMMED = 0.6f
