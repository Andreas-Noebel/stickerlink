package de.andreasnoebel.stickerlink.ui.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.Companion.MAX_STICKERS
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel.PackOverview

/**
 * Asks to which pack the shared images should be added.
 *
 * @param packs null while loading
 */
@Composable
fun ShareScreen(
    shared: SharedImages,
    packs: List<PackOverview>?,
    onNewPack: () -> Unit,
    onPackPicked: (identifier: String) -> Unit,
    onClose: () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.add_to_pack)) },
                navigationIcon = {
                    IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close))
                    }
                }
            )
        }
    ) { innerPadding ->
        if (shared.isEmpty) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
            ) {
                Text(
                    stringResource(R.string.nothing_shared),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(32.dp)
                )
            }
            return@Scaffold
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            item { Previews(shared) }
            // Shown together with the packs, so that nothing moves under the finger
            if (packs != null) {
                val count = packs.size + 1
                item {
                    PackItem(0, count, stringResource(R.string.new_pack), null, onNewPack) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(ICON_SIZE)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                            }
                        }
                    }
                }
                itemsIndexed(packs, key = { _, pack -> pack.identifier }) { index, pack ->
                    val isFull = pack.stickerAmount >= MAX_STICKERS
                    PackItem(
                        index + 1, count, pack.name,
                        if (isFull) stringResource(R.string.pack_full) else pluralStringResource(
                            R.plurals.sticker_amount, pack.stickerAmount, pack.stickerAmount
                        ),
                        onClick = { onPackPicked(pack.identifier) },
                        enabled = !isFull
                    ) {
                        AsyncImage(
                            model = pack.trayIcon,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(ICON_SIZE)
                                .clip(MaterialTheme.shapes.small)
                                .alpha(if (isFull) 0.5f else 1f)
                        )
                    }
                }
            }
        }
    }
}

private val ICON_SIZE = 48.dp

@Composable
private fun Previews(shared: SharedImages) = Column {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.padding(vertical = 8.dp)
    ) {
        items(shared.previews) {
            AsyncImage(
                model = it,
                contentDescription = stringResource(R.string.shared_image),
                placeholder = painterResource(R.drawable.placeholder),
                error = painterResource(R.drawable.placeholder),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(96.dp)
                    .clip(MaterialTheme.shapes.medium)
            )
        }
    }
    shared.link?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun PackItem(
    index: Int,
    count: Int,
    name: String,
    description: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: @Composable () -> Unit
) {
    val containerColor = MaterialTheme.colorScheme.surfaceContainer
    SegmentedListItem(
        onClick = onClick,
        enabled = enabled,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = containerColor, disabledContainerColor = containerColor
        ),
        supportingContent = description?.let { { Text(it) } },
        leadingContent = icon,
        modifier = Modifier.padding(horizontal = 16.dp)
    ) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Preview
@Composable
private fun PreviewShare() {
    val packs = List(3) { PackOverview("$it", "Pack $it", 10 * (it + 1)) }
    ShareScreen(SharedImages(link = "https://7tv.app/emotes/1"), packs, {}, {}, {})
}
