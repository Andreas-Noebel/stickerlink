package de.andreasnoebel.stickerlink.ui.share

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import de.andreasnoebel.stickerlink.api.ImageLinks
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.ImportSource

/** What another app has shared with StickerLink. Empty if it contains nothing that can be used. */
data class SharedImages(val files: List<Uri> = emptyList(), val link: String? = null) {

    val isEmpty get() = files.isEmpty() && link == null

    /** Image models for Coil */
    val previews: List<Any> get() = files + listOfNotNull(link?.let(ImageLinks::directLink))

    fun toImportSources(context: Context): List<ImportSource> {
        val resolver = context.applicationContext.contentResolver
        return files.map { ImportSource(it) { resolver.openInputStream(it) } } +
                listOfNotNull(link?.let { linkSource(it) })
    }

    companion object {
        fun linkSource(link: String) =
            ImportSource(ImageLinks.directLink(link)) { ImageLinks.open(link) }

        /** Returns null if the app was not opened by sharing something. */
        fun from(intent: Intent): SharedImages? {
            val files = when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                )

                Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(
                    intent, Intent.EXTRA_STREAM, Uri::class.java
                ).orEmpty()

                else -> return null
            }
            // Other addresses could point to private files of this app
            val images = files.filter { it.scheme == ContentResolver.SCHEME_CONTENT }.distinct()
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            // Images often come with a text and a link to the app that was used
            return SharedImages(images, if (images.isEmpty()) text?.let(ImageLinks::findIn) else null)
        }
    }
}
