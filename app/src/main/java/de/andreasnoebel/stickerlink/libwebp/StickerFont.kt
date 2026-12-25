package de.andreasnoebel.stickerlink.libwebp

import android.content.Context
import android.content.res.Resources
import android.graphics.Typeface
import androidx.annotation.FontRes
import de.andreasnoebel.stickerlink.R

/**
 * Fonts for texts on stickers. They are part of the app, so that a text looks the same everywhere.
 * The names are saved with the stickers. The licenses are in the folder "assets/licenses".
 *
 * @property resource null for the bold font of the device
 */
enum class StickerFont(@param:FontRes val resource: Int?) {
    BOLD(null),
    COMIC(R.font.bangers),
    HANDWRITING(R.font.patrick_hand),
    TYPEWRITER(R.font.courier_prime_bold);

    internal val typeface: Typeface by lazy {
        resource?.let { resources.getFont(it) } ?: Typeface.DEFAULT_BOLD
    }

    companion object {
        private lateinit var resources: Resources

        /** Has to be called before a text is drawn. */
        fun init(context: Context) {
            resources = context.applicationContext.resources
        }
    }
}
