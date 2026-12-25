package de.andreasnoebel.stickerlink.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** @property isDestructive shown in red */
class SheetAction(
    val text: String,
    @param:DrawableRes val icon: Int,
    val value: String = "",
    val isDestructive: Boolean = false,
    val onClick: () -> Unit
)

/** A sheet that opens completely and can be scrolled. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullSheet(
    title: String?,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
        ) {
            title?.let { SheetTitle(it) }
            content()
        }
    }
}

@Composable
fun SheetTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
    )
}

/** Shows the actions as connected blocks. Each of them also closes the sheet. */
@Composable
fun SheetActions(actions: List<SheetAction>, onDismiss: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        actions.forEachIndexed { index, action ->
            val colors = MaterialTheme.colorScheme
            SegmentedListItem(
                onClick = { onDismiss(); action.onClick() },
                shapes = ListItemDefaults.segmentedShapes(index, actions.size),
                leadingContent = {
                    Icon(
                        painterResource(action.icon),
                        contentDescription = null,
                        Modifier.size(24.dp)
                    )
                },
                trailingContent = {
                    Text(action.value, style = MaterialTheme.typography.titleLarge)
                },
                colors = if (action.isDestructive) ListItemDefaults.segmentedColors(
                    containerColor = colors.surfaceContainerHigh,
                    contentColor = colors.error,
                    leadingContentColor = colors.error
                ) else ListItemDefaults.segmentedColors(containerColor = colors.surfaceContainerHigh)
            ) { Text(action.text) }
        }
    }
}
