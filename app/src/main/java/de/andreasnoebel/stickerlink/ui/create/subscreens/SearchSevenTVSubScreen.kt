package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.api.seventv.SevenTVEmote
import java.io.IOException

@Composable
fun SearchSevenTVSubScreen(
    searchResults: LazyPagingItems<SevenTVEmote>,
    searchQuery: String,
    selectedEmotes: List<SevenTVEmote>,
    maxSelectionSize: Int,
    onUpdateSearchQuery: (String) -> Unit,
    onToggleEmote: (SevenTVEmote) -> Unit,
    onClearSelection: () -> Unit,
    onAddEmotes: () -> Unit,
    onNavigateBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Icon(
                        painterResource(R.drawable.seventv_icon),
                        contentDescription = stringResource(R.string.import_seven_tv)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        },
        bottomBar = {
            // Also explains why nothing can be selected
            AnimatedVisibility(
                visible = selectedEmotes.isNotEmpty() || maxSelectionSize == 0,
                enter = expandVertically(expandFrom = Alignment.Top),
                exit = shrinkVertically(shrinkTowards = Alignment.Top)
            ) {
                SelectionBar(
                    selectedEmotes.size, maxSelectionSize, onClearSelection, onAddEmotes
                )
            }
        }
    ) { innerPadding ->
        Column(
            Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .fillMaxSize()
        ) {
            SearchField(
                searchQuery,
                onUpdateSearchQuery,
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            val refresh = searchResults.loadState.refresh
            // Reserves its space, so that the results don't jump
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(16.dp), contentAlignment = Alignment.Center
            ) {
                if (refresh is LoadState.Loading && searchResults.itemCount > 0)
                    LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            }
            when {
                refresh is LoadState.Error -> Message(
                    icon = R.drawable.ic_cloud_off,
                    title = stringResource(R.string.title_seven_tv_error),
                    description = errorDescription(refresh.error),
                    onRetry = searchResults::retry
                )

                searchResults.itemCount > 0 -> SearchResults(
                    searchResults, searchQuery, selectedEmotes, maxSelectionSize, onToggleEmote
                )

                refresh is LoadState.Loading -> LoadingIndicator(Modifier.fillMaxSize())

                else -> Message(
                    icon = R.drawable.ic_search_off,
                    title = stringResource(R.string.title_no_emotes),
                    description = stringResource(R.string.no_emotes_description)
                )
            }
        }
    }
}

@Composable
private fun errorDescription(error: Throwable) = stringResource(
    if (error is IOException) R.string.seven_tv_unreachable else R.string.seven_tv_problem
)

@Composable
private fun SearchResults(
    searchResults: LazyPagingItems<SevenTVEmote>,
    searchQuery: String,
    selectedEmotes: List<SevenTVEmote>,
    maxSelectionSize: Int,
    onToggleEmote: (SevenTVEmote) -> Unit
) {
    val state = rememberLazyGridState()
    val selectedIds = remember(selectedEmotes) { selectedEmotes.mapTo(HashSet()) { it.id } }
    val query = searchQuery.trim()

    // New results start at the top, but the position is kept after a rotation
    var scrolledQuery by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query != scrolledQuery) {
            scrolledQuery = query
            state.scrollToItem(0)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(96.dp),
        state = state,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        fullWidthItem {
            Text(
                text = stringResource(
                    if (query.isEmpty()) R.string.popular_emotes else R.string.results
                ),
                style = MaterialTheme.typography.titleMedium
            )
        }
        // No keys: 7TV may return the same emote on two pages and duplicate keys crash the grid
        items(searchResults.itemCount) { index ->
            searchResults[index]?.let { emote ->
                val selected = emote.id in selectedIds
                EmoteTile(
                    emote = emote,
                    selected = selected,
                    enabled = selected || selectedEmotes.size < maxSelectionSize,
                    onClick = { onToggleEmote(emote) }
                )
            }
        }
        when (val append = searchResults.loadState.append) {
            is LoadState.Loading -> fullWidthItem {
                LoadingIndicator(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                )
            }

            is LoadState.Error -> fullWidthItem {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(errorDescription(append.error), textAlign = TextAlign.Center)
                    Button(onClick = searchResults::retry, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.try_again))
                    }
                }
            }

            is LoadState.NotLoading -> {}
        }
    }
}

private fun LazyGridScope.fullWidthItem(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun EmoteTile(
    emote: SevenTVEmote,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        checked = selected,
        onCheckedChange = { onClick() },
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        border = if (selected) BorderStroke(3.dp, colors.primary) else null,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.4f)
            .semantics { role = Role.Checkbox }
    ) {
        Box {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(8.dp)
            ) {
                AsyncImage(
                    model = emote.linkPreview,
                    contentDescription = null,
                    placeholder = painterResource(id = R.drawable.placeholder),
                    error = painterResource(id = R.drawable.placeholder),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Text(
                    text = emote.name,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = colors.primaryContainer,
                    contentColor = colors.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_check_circle),
                        contentDescription = null,
                        Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionBar(
    selected: Int,
    maxSelectionSize: Int,
    onClearSelection: () -> Unit,
    onAddEmotes: () -> Unit
) {
    BottomAppBar {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                if (maxSelectionSize > 0) {
                    Text(stringResource(R.string.selection_count, selected, maxSelectionSize))
                }
                if (selected >= maxSelectionSize) {
                    Text(
                        stringResource(R.string.selection_full),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (selected > 0) {
                IconButton(onClick = onClearSelection, shapes = IconButtonDefaults.shapes()) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        stringResource(R.string.clear_selection)
                    )
                }
            }
            Button(
                onClick = onAddEmotes, enabled = selected > 0,
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(R.string.add))
            }
        }
    }
}

@Composable
private fun LoadingIndicator(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.loading)
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        CircularWavyProgressIndicator(Modifier.semantics { contentDescription = description })
    }
}

@Composable
private fun Message(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    onRetry: (() -> Unit)? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp)
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp)
        )
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Button(onClick = onRetry, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.try_again))
            }
        }
    }
}

@Composable
private fun SearchField(
    searchQuery: String,
    onUpdateSearchQuery: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = searchQuery,
        onValueChange = onUpdateSearchQuery,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        leadingIcon = {
            Icon(
                painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        trailingIcon = if (searchQuery.isEmpty()) null else ({
            IconButton(
                onClick = { onUpdateSearchQuery("") },
                shapes = IconButtonDefaults.shapes()
            ) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search))
            }
        }),
        singleLine = true,
        placeholder = { Text(text = stringResource(id = R.string.search_emotes)) },
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    )
}

@Preview
@Composable
private fun PreviewSearchField() {
    SearchField("Pepe", {})
}

@Preview
@Composable
private fun PreviewSelectionBar() {
    SelectionBar(selected = 27, maxSelectionSize = 27, onClearSelection = {}, onAddEmotes = {})
}
