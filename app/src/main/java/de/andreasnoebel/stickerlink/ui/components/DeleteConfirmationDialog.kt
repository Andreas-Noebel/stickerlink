package de.andreasnoebel.stickerlink.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import de.andreasnoebel.stickerlink.R

@Composable
fun DeleteConfirmationDialog(
    onConfirmation: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        icon = { Icon(painterResource(R.drawable.ic_warning), contentDescription = null) },
        title = { Text(text = stringResource(id = R.string.confirm_delete)) },
        text = { Text(text = stringResource(id = R.string.confirm_delete_description)) },
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = onConfirmation,
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(id = R.string.delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(id = R.string.abort))
            }
        }
    )
}
