package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.sound.SoundRange
import de.andreasnoebel.stickerlink.ui.components.sharedSticker
import de.andreasnoebel.stickerlink.ui.create.components.SoundControls
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundViewModel.SoundUiState
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundViewModel.Status
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

/**
 * Chooses the sound that WhatsApp plays when a sticker is tapped.
 *
 * @param canRemove whether the sticker already has a sound
 */
@Composable
fun SoundSubScreen(
    sticker: File,
    uiState: SoundUiState,
    canRemove: Boolean,
    onRangeChanged: (start: Long, end: Long) -> Unit = { _, _ -> },
    onWindowMoved: (start: Long) -> Unit = {},
    onPlay: () -> Unit = {},
    onStop: () -> Unit = {},
    onChooseFile: () -> Unit = {},
    onRemove: () -> Unit = {},
    onDone: () -> Unit = {},
    onNavigateBack: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sound)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = onDone,
                        enabled = uiState.status == Status.READY && !uiState.isConverting,
                        modifier = Modifier.padding(horizontal = 8.dp),
                        shapes = ButtonDefaults.shapes()
                    ) { Text(stringResource(R.string.done)) }
                }
            )
        }
    ) { innerPadding ->
        val image: @Composable (Modifier) -> Unit = { modifier ->
            Box(contentAlignment = Alignment.Center, modifier = modifier.padding(16.dp)) {
                AsyncImage(
                    model = sticker,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .sharedSticker(sticker.path)
                        .size(160.dp)
                )
            }
        }
        val controls: @Composable (Modifier) -> Unit = { modifier ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                modifier = modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                when (uiState.status) {
                    Status.LOADING -> CircularWavyProgressIndicator()
                    Status.EMPTY -> Hint(stringResource(R.string.sound_hint))
                    Status.FAILED -> Hint(stringResource(R.string.sound_failed))
                    Status.READY -> {
                        SoundControls(uiState, onRangeChanged, onWindowMoved)
                        PlayButton(uiState, onPlay, onStop)
                    }
                }
                if (uiState.status != Status.LOADING) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TextButton(onClick = onChooseFile, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(R.string.choose_sound_file))
                        }
                        if (canRemove) TextButton(
                            onClick = onRemove,
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) { Text(stringResource(R.string.remove_sound)) }
                    }
                }
            }
        }
        BoxWithConstraints(
            Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            if (maxWidth > maxHeight) {
                Row {
                    image(Modifier.weight(1f).fillMaxHeight())
                    controls(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column {
                    image(Modifier.weight(1f).fillMaxWidth())
                    controls(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center
)

@Composable
private fun PlayButton(uiState: SoundUiState, onPlay: () -> Unit, onStop: () -> Unit) {
    val isPlaying = uiState.position != null
    FilledTonalButton(
        onClick = if (isPlaying) onStop else onPlay,
        enabled = !uiState.isConverting,
        shapes = ButtonDefaults.shapes()
    ) {
        if (uiState.isConverting) CircularWavyProgressIndicator(Modifier.size(24.dp))
        else Icon(
            painterResource(if (isPlaying) R.drawable.ic_stop else R.drawable.ic_play_arrow),
            contentDescription = null,
            modifier = Modifier.size(24.dp)
        )
        Text(
            stringResource(if (isPlaying) R.string.stop else R.string.play),
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@Preview
@Composable
private fun Preview() {
    SoundSubScreen(
        File(""),
        SoundUiState(
            Status.READY, duration = 60_000, window = 5_000L..25_000L,
            peaks = List(SoundViewModel.BARS) { abs(sin(it / 5f)) },
            range = SoundRange(8_000, 15_000), position = 10_000
        ),
        canRemove = true
    )
}
