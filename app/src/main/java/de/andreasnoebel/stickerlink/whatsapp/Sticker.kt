package de.andreasnoebel.stickerlink.whatsapp

/**
 * @property emoji chosen by the user, or empty
 * @property soundFileName played when the sticker is tapped in WhatsApp
 */
data class Sticker(
    val imageFileName: String,
    val emoji: List<String>,
    val size: Long,
    val soundFileName: String? = null
) {
    /** WhatsApp expects at least one emoji. */
    val emojiForWhatsApp get() = emoji.ifEmpty { listOf(DEFAULT_EMOJI) }

    companion object {
        /** Limit given by WhatsApp */
        const val MAX_EMOJIS = 3
        private const val DEFAULT_EMOJI = "⭐"

        private const val SEPARATOR = "#"
        private const val SOUND_PREFIX = "sound:"

        /**
         * The keycap emoji for # would be mistaken for the separator. The other characters separate
         * stickers and the emojis for WhatsApp, or mark a sound.
         */
        fun isUsable(emoji: String) =
            emoji.isNotBlank() && emoji.length <= 32 && emoji.none { it in "$SEPARATOR$,:" }

        fun toDataString(sticker: Sticker): String {
            var out = sticker.imageFileName + SEPARATOR + sticker.size.toString()
            for (emoji in sticker.emoji) {
                out += SEPARATOR + emoji
            }
            sticker.soundFileName?.let { out += SEPARATOR + SOUND_PREFIX + it }
            return out
        }

        fun fromDataString(data: String): Sticker {
            val args = data.split(SEPARATOR)
            val img = args[0]
            val size = args[1].toLongOrNull() ?: 0
            val (sounds, emoji) = args.drop(2).partition { it.startsWith(SOUND_PREFIX) }
            val sound = sounds.firstOrNull()?.removePrefix(SOUND_PREFIX)
                ?.takeIf(StickerSound::isValidName)
            return Sticker(img, emoji, size, sound)
        }
    }

}