package de.andreasnoebel.stickerlink.ui.create.components


import androidx.annotation.PluralsRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.ImportError
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.ImportResult
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.RejectedImport

@Composable
fun LoadingDialog() {
    Dialog(onDismissRequest = {}) {
        Card {
            Row(
                Modifier
                    .padding(16.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularWavyProgressIndicator(
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Spacer(Modifier.padding(8.dp))
                Text(
                    text = stringResource(R.string.loading),
                    textAlign = TextAlign.Center,
                )
            }

        }
    }
}

@Composable
fun SaveReminderDialog(abort: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        title = { Text(stringResource(R.string.unsaved_changes_label)) },
        text = {
            Text(stringResource(R.string.unsaved_changes_description))
        },
        onDismissRequest = abort,
        confirmButton = {
            Button(onClick = abort, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.keep_editing))
            }
        },
        dismissButton = {
            FilledTonalButton(onClick = confirm, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.discard))
            }
        },
        icon = { Icon(painterResource(R.drawable.ic_save), contentDescription = null) }
    )
}

/** Shows how many images were added, which ones were not and why, and which ones were shortened. */
@Composable
fun ImportSummaryDialog(result: ImportResult, onDismissRequested: () -> Unit) {
    val total = result.added + result.rejected.size
    AlertDialog(
        title = {
            Text(
                if (result.added == 0) stringResource(R.string.title_import_error)
                else stringResource(R.string.title_import_partial, result.added, total)
            )
        },
        icon = {
            Icon(
                painterResource(
                    if (result.rejected.isEmpty()) R.drawable.ic_info else R.drawable.ic_error
                ),
                contentDescription = null
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                result.rejected.groupBy({ it.error }, { it.preview }).forEach { (error, previews) ->
                    ImageNote(
                        when (error) {
                            ImportError.TOO_LARGE -> R.plurals.import_too_large
                            ImportError.TOO_MANY -> R.plurals.import_too_many
                            ImportError.FAILED -> R.plurals.import_failed
                        },
                        previews
                    )
                }
                if (result.shortened.isNotEmpty()) {
                    ImageNote(R.plurals.import_shortened, result.shortened)
                }
            }
        },
        onDismissRequest = onDismissRequested,
        confirmButton = {
            Button(onClick = onDismissRequested, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.ok))
            }
        }
    )
}

@Composable
private fun ImageNote(@PluralsRes text: Int, previews: List<Any>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(pluralStringResource(text, previews.size, previews.size))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(previews) {
                val placeholder = painterResource(R.drawable.placeholder)
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    placeholder = placeholder,
                    error = placeholder,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                )
            }
        }
    }
}

@Composable
fun ImportFromUrlDialog(
    onDismissRequested: () -> Unit = {},
    onDownloadRequested: (String) -> Unit = {}

) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        title = { Text(stringResource(R.string.title_import_url)) },
        icon = { Icon(painterResource(R.drawable.ic_download), null) },
        text = {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                isError = false,
                label = {
                    Text(stringResource(R.string.link_address))
                },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_public), "")
                },

                )
        },
        onDismissRequest = {
            onDismissRequested()
        },
        confirmButton = {
            Button(
                onClick = { onDownloadRequested(url.trim()) }, enabled = url.isNotBlank(),
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(R.string.add))
            }
        },
        dismissButton = {
            FilledTonalButton(
                onClick = { onDismissRequested() },
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(R.string.cancel))
            }
        },

        )
}

@Preview
@Composable
private fun PreviewLoading() {
    LoadingDialog()
}

@Preview
@Composable
private fun PreviewSavingReminder() {
    SaveReminderDialog({}, {})
}

@Preview
@Composable
private fun PreviewImportError() {
    ImportSummaryDialog(
        ImportResult(3, ImportError.entries.map { RejectedImport("", it) }, listOf("")),
        onDismissRequested = {}
    )
}

@Preview
@Composable
private fun ImportFromUrlDialogPreview() {
    ImportFromUrlDialog()
}
