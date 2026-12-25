package de.andreasnoebel.stickerlink.whatsapp

/**
 * Rules for the texts of a pack. WhatsApp can reject the whole pack because of a single one, so
 * they are the same as in its [example](https://github.com/WhatsApp/stickers).
 */
enum class MetadataKind {
    PUBLISHER, EMAIL, LINK, PLAY_STORE, APP_STORE;

    /** The value as WhatsApp accepts it. Empty if it has to be left out. */
    fun clean(value: String): String {
        val text = value.trim()
        return when (this) {
            PUBLISHER -> text.take(MAX_LENGTH).ifBlank { DEFAULT_PUBLISHER }
            EMAIL -> text.takeIf(EMAIL_ADDRESS::matches).orEmpty()
            LINK -> linkOf(text)?.value.orEmpty()
            PLAY_STORE -> linkOf(text)?.takeIf { it.host == "play.google.com" }?.value.orEmpty()
            // WhatsApp only knows the old address, which leads to the new one
            APP_STORE -> when (linkOf(text)?.host) {
                "itunes.apple.com" -> linkOf(text)?.value
                "apps.apple.com" -> linkOf(text)?.value
                    ?.replaceFirst("apps.apple.com", "itunes.apple.com", ignoreCase = true)
                else -> null
            }.orEmpty()
        }
    }

    /** Whether something was entered that WhatsApp will not get. */
    fun isInvalid(value: String) = value.isNotBlank() && clean(value).isEmpty()

    private class Link(val value: String, val host: String)

    private fun linkOf(text: String): Link? {
        val value = if ("://" in text) text else "https://$text"
        val host = WEB_ADDRESS.matchEntire(value)?.groupValues?.get(1) ?: return null
        return Link(value, host.lowercase())
    }

    companion object {
        const val DEFAULT_PUBLISHER = "StickerLink"
        const val MAX_LENGTH = 128

        private val WEB_ADDRESS =
            Regex(
                """https?://([^\s/?#:@.]+(?:\.[^\s/?#:@.]+)+)(?::\d{1,5})?(?:[/?#]\S*)?""",
                RegexOption.IGNORE_CASE
            )

        // The same as android.util.Patterns.EMAIL_ADDRESS, which unit tests can't use
        private val EMAIL_ADDRESS = Regex(
            """[a-zA-Z0-9+._%\-]{1,256}@[a-zA-Z0-9][a-zA-Z0-9\-]{0,64}(\.[a-zA-Z0-9][a-zA-Z0-9\-]{0,25})+"""
        )
    }
}
