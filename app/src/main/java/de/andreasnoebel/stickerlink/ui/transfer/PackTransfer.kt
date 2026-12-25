package de.andreasnoebel.stickerlink.ui.transfer

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import de.andreasnoebel.stickerlink.MainActivity
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.persistence.PackArchive.ImportResult
import de.andreasnoebel.stickerlink.ui.create.components.LoadingDialog
import de.andreasnoebel.stickerlink.ui.transfer.PackTransferViewModel.Error
import de.andreasnoebel.stickerlink.ui.transfer.PackTransferViewModel.State
import java.time.LocalDate

const val PACK_FILE_TYPE = "application/zip"

class PackTransferActions(
    val share: (identifier: String, name: String) -> Unit,
    val save: (identifier: String, name: String) -> Unit,
    val saveAll: () -> Unit,
    val import: () -> Unit
)

/**
 * Asks for the files, and shows progress and result.
 *
 * @param onImported called with the identifiers of the new packs after the result has been read
 */
@Composable
fun rememberPackTransfer(
    viewModel: PackTransferViewModel = hiltViewModel(),
    onImported: (List<String>) -> Unit = {}
): PackTransferActions {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    // Null stands for all packs
    var savedPack by rememberSaveable { mutableStateOf<String?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(PACK_FILE_TYPE)
    ) { uri -> uri?.let { viewModel.save(savedPack?.let(::listOf), it) } }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::import) }

    when (val current = state) {
        State.Idle -> {}
        State.Working -> LoadingDialog()
        State.Saved -> MessageDialog(stringResource(R.string.pack_file_saved), viewModel::onStateShown)
        is State.Failed -> MessageDialog(
            stringResource(current.error.message), viewModel::onStateShown
        )

        is State.Imported -> MessageDialog(message(current.result)) {
            viewModel.onStateShown()
            onImported(current.result.imported)
        }

        is State.ReadyToShare -> LaunchedEffect(current) {
            viewModel.onStateShown()
            val intent = Intent(Intent.ACTION_SEND)
                .setType(PACK_FILE_TYPE)
                .putExtra(Intent.EXTRA_STREAM, current.file)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.clipData = ClipData.newRawUri(null, current.file)
            // The pack already exists in this app
            val self = arrayOf(ComponentName(context, MainActivity::class.java))
            context.startActivity(
                Intent.createChooser(intent, null)
                    .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, self)
            )
        }
    }

    fun startSaving(identifier: String?, fileName: String) {
        savedPack = identifier
        try {
            saveLauncher.launch(fileName)
        } catch (_: ActivityNotFoundException) {
            viewModel.onNoFileManager()
        }
    }
    return PackTransferActions(
        share = viewModel::prepareSharing,
        save = { identifier, name ->
            startSaving(identifier, PackTransferViewModel.fileName(name))
        },
        saveAll = { startSaving(null, "StickerLink ${LocalDate.now()}.zip") },
        import = {
            try {
                // Some apps don't know the type of the file
                importLauncher.launch(
                    arrayOf(PACK_FILE_TYPE, "application/x-zip-compressed", "application/octet-stream")
                )
            } catch (_: ActivityNotFoundException) {
                viewModel.onNoFileManager()
            }
        }
    )
}

private val Error.message
    get() = when (this) {
        Error.EXPORT_FAILED -> R.string.export_failed
        Error.IMPORT_FAILED -> R.string.import_failed
        Error.NOT_A_PACK -> R.string.import_not_a_pack
        Error.NEWER_VERSION -> R.string.import_newer_version
        Error.NO_FILE_MANAGER -> R.string.no_file_manager
        Error.NO_PACKS -> R.string.no_packs_to_save
    }

@Composable
private fun message(result: ImportResult): String = listOf(
    R.plurals.packs_imported to result.imported.size,
    R.plurals.packs_existing to result.existing,
    R.plurals.packs_failed to result.failed
).filter { (_, amount) -> amount > 0 }
    .map { (text, amount) -> pluralStringResource(text, amount, amount) }
    .joinToString("\n").ifEmpty { stringResource(R.string.import_not_a_pack) }

@Composable
private fun MessageDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.ok))
            }
        }
    )
}
