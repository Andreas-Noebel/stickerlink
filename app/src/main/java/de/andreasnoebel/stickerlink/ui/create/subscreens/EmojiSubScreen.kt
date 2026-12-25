package de.andreasnoebel.stickerlink.ui.create.subscreens

import android.view.ContextThemeWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.components.sharedSticker
import de.andreasnoebel.stickerlink.whatsapp.Sticker
import java.io.File

/**
 * Chooses the emojis that WhatsApp uses to find a sticker.
 *
 * @param onDone is also told whether the emojis should be used for all stickers
 * @param picker calls the function with each emoji that is tapped
 */
@Composable
fun EmojiSubScreen(
    sticker: File,
    initialEmojis: List<String>,
    onDone: (emojis: List<String>, forAll: Boolean) -> Unit,
    onNavigateBack: () -> Unit,
    picker: @Composable (onPicked: (String) -> Unit, modifier: Modifier) -> Unit =
        { onPicked, modifier -> EmojiPicker(onPicked, modifier) }
) {
    var emojis by rememberSaveable(stateSaver = listSaver({ it }, { it })) {
        mutableStateOf(initialEmojis)
    }
    var forAll by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.emojis)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = { onDone(emojis, forAll) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                        shapes = ButtonDefaults.shapes()
                    ) { Text(stringResource(R.string.done)) }
                }
            )
        }
    ) { innerPadding ->
        val choice: @Composable (Modifier) -> Unit = { modifier ->
            Choice(
                sticker, emojis, onRemove = { emojis = emojis - it },
                forAll, onForAllChanged = { forAll = it }, modifier
            )
        }
        val onPicked: (String) -> Unit = {
            if (Sticker.isUsable(it) && it !in emojis && emojis.size < Sticker.MAX_EMOJIS) {
                emojis = emojis + it
            }
        }
        BoxWithConstraints(
            Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            if (maxWidth > maxHeight) {
                Row {
                    choice(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                    picker(onPicked, Modifier.weight(1f))
                }
            } else {
                Column {
                    choice(Modifier)
                    picker(onPicked, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Choice(
    sticker: File,
    emojis: List<String>,
    onRemove: (String) -> Unit,
    forAll: Boolean,
    onForAllChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.padding(horizontal = 16.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AsyncImage(
                model = sticker,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .sharedSticker(sticker.path)
                    .size(96.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // The empty places show how many emojis are possible
                    repeat(maxOf(Sticker.MAX_EMOJIS, emojis.size)) { index ->
                        EmojiSlot(emojis.getOrNull(index), onRemove)
                    }
                }
                Text(
                    stringResource(
                        when {
                            emojis.isEmpty() -> R.string.emojis_hint
                            emojis.size < Sticker.MAX_EMOJIS -> R.string.emojis_remove_hint
                            else -> R.string.emojis_full_hint
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(forAll, role = Role.Switch, onValueChange = onForAllChanged)
                .padding(vertical = 12.dp)
        ) {
            Text(
                stringResource(R.string.emojis_for_all),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp)
            )
            Switch(checked = forAll, onCheckedChange = null)
        }
    }
}

@Composable
private fun EmojiSlot(emoji: String?, onRemove: (String) -> Unit) {
    val description = emoji?.let { stringResource(R.string.remove_emoji, it) }
    Surface(
        onClick = { emoji?.let(onRemove) },
        enabled = emoji != null,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .size(48.dp)
            .semantics { description?.let { contentDescription = it } }
    ) {
        Box(contentAlignment = Alignment.Center) {
            emoji?.let { Text(it, style = MaterialTheme.typography.headlineSmall) }
        }
    }
}

@Composable
private fun EmojiPicker(onPicked: (String) -> Unit, modifier: Modifier) {
    val currentOnPicked by rememberUpdatedState(onPicked)
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    AndroidView(
        factory = { context ->
            // The theme of the activity is always light
            val theme = if (isDark) R.style.EmojiPicker_Dark else R.style.EmojiPicker_Light
            EmojiPickerView(ContextThemeWrapper(context, theme)).apply {
                setOnEmojiPickedListener { currentOnPicked(it.emoji) }
            }
        },
        modifier = modifier.fillMaxSize()
    )
}
