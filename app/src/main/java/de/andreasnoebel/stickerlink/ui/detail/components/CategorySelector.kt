package de.andreasnoebel.stickerlink.ui.detail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

data class CategorySelectorItem(
    val name: String
)

@Composable
fun <T> CategorySelector(
    categoriesToCallback: List<T>,
    selected: T,
    displayCategory: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    onCategoryClick: (T) -> Unit = {},
) {
    Row(
        modifier = modifier
            .padding(4.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.primaryContainer)
    ) {
        categoriesToCallback.forEach {
            CategoryItem(displayCategory(it), it == selected) {
                onCategoryClick(it)
            }
        }
    }
}

@Composable
private fun RowScope.CategoryItem(text: String, selected: Boolean, onCategoryClick: () -> Unit) {

    val backgroundColor =
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    val textColor =
        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer

    Text(
        text,
        textAlign = TextAlign.Center,
        color = textColor,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .clip(MaterialTheme.shapes.large)
            .background(backgroundColor)
            .clickable(onClick = onCategoryClick)
            .padding(8.dp)
            .weight(1f)
    )
}

@Preview(showBackground = true)
@Composable
fun CategorySelectorPreview() {

    CategorySelector(
        categoriesToCallback = listOf(
            CategorySelectorItem("Sticker"),
            CategorySelectorItem("Info"),
            CategorySelectorItem("Sync")
        ),
        selected = CategorySelectorItem("Sticker"),
        displayCategory = { it.name }

    )
}