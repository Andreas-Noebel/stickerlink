package de.andreasnoebel.stickerlink.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import de.andreasnoebel.stickerlink.BuildConfig
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel
import de.andreasnoebel.stickerlink.whatsapp.WhitelistCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "AddToWhatsApp"

typealias AddToWhatsApp = (identifier: String, name: String, stickerAmount: Int) -> Unit

/**
 * Returns a function that asks WhatsApp to add a pack and reports problems to the user.
 *
 * @param onFinished called when the user returns, whether the pack was added or not
 */
@Composable
fun rememberAddToWhatsApp(onFinished: () -> Unit): AddToWhatsApp {
    val context = LocalContext.current
    val resources = LocalResources.current
    val chooserTitle = stringResource(R.string.add_to_whatsapp)
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        result.data?.getStringExtra("validation_error")?.let {
            Log.w(TAG, "WhatsApp rejected the sticker pack: $it")
            Toast.makeText(context, R.string.whatsapp_rejected_pack, Toast.LENGTH_LONG).show()
        }
        onFinished()
    }
    return { identifier, name, stickerAmount ->
        val missing = StickerCreationViewModel.MIN_STICKERS - stickerAmount
        // Only possible for imported packs
        if (missing > 0) {
            val hint = resources.getQuantityString(
                R.plurals.whatsapp_needs_more_stickers, missing, missing
            )
            Toast.makeText(context, hint, Toast.LENGTH_LONG).show()
        } else scope.launch {
            val apps = withContext(Dispatchers.IO) {
                WhitelistCheck.getAppsWithout(context, identifier)
            }
            try {
                launcher.launch(
                    addStickerPackIntent(identifier, name).forApps(apps, chooserTitle)
                )
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "No app can import sticker packs", e)
                Toast.makeText(context, R.string.whatsapp_not_installed, Toast.LENGTH_LONG).show()
            }
        }
    }
}

/**
 * Lets the user choose between WhatsApp and WhatsApp Business if both do not have the pack yet.
 * Otherwise Android could always open the same one.
 */
internal fun Intent.forApps(packages: List<String>, title: String): Intent =
    when (packages.size) {
        0 -> this
        1 -> setPackage(packages.single())
        else -> Intent.createChooser(this, title)
    }

private fun addStickerPackIntent(identifier: String, name: String) =
    Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
        .putExtra("sticker_pack_id", identifier)
        .putExtra(
            "sticker_pack_authority",
            "${BuildConfig.APPLICATION_ID}.${BuildConfig.CONTENT_PROVIDER}"
        )
        .putExtra("sticker_pack_name", name)
