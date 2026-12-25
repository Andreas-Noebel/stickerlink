package de.andreasnoebel.stickerlink.ui.detail.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun StickerPackMetadata(stickerPack: StickerPack?, modifier: Modifier=Modifier){
    if(stickerPack == null){
        return
    }

    Column(modifier.verticalScroll(rememberScrollState())) {
        DataItem(R.string.pack_metadata_name, stickerPack.name)
        DataItem(R.string.pack_metadata_identifier, stickerPack.identifier)
        DataItem(R.string.pack_metadata_last_update, stickerPack.imageDataVersion.toLocalDateTimeString())
        DataItem(R.string.pack_metadata_amount, stickerPack.totalSize.toString())

        DataItem(R.string.pack_metadata_publisher, stickerPack.publisher)
        DataItem(R.string.pack_metadata_publisher_email, stickerPack.publisherEmail)
        DataItem(R.string.pack_metadata_website, stickerPack.publisherWebsite)
        DataItem(R.string.pack_metadata_policy, stickerPack.privacyPolicyWebsite)
        DataItem(R.string.pack_metadata_play_store, stickerPack.androidPlayStoreLink)
        DataItem(R.string.pack_metadata_ios_store, stickerPack.iosAppStoreLink)
        DataItem(R.string.pack_metadata_licence, stickerPack.licenseAgreementWebsite)
    }
}


/** Shows a Unix timestamp the way it is usual in the language of the app. */
private fun String.toLocalDateTimeString(): String {
    val timestamp = toLongOrNull() ?: return ""
    return Instant.ofEpochSecond(timestamp).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
}

@Composable
private fun DataItem(@StringRes key: Int, value: String){
    if (value.isBlank()) {
        return
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            stringResource(key),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}