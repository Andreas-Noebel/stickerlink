package de.andreasnoebel.stickerlink.whatsapp

/**
 * Checks the sound of a sticker. WhatsApp rejects the whole pack because of a single wrong one, so
 * the rules are the same as in its [example](https://github.com/WhatsApp/stickers). It also accepts
 * AAC in MP4 files, which StickerLink does not use.
 */
object StickerSound {
    // Limits given by WhatsApp
    const val MAX_SIZE = 256 * 1024L
    const val MAX_DURATION_MS = 10_000L

    const val EXTENSION = ".opus"
    private val FILE_NAME = Regex("""[A-Za-z0-9_]{1,100}\.opus""")

    private const val SAMPLES_PER_MS = 48
    private const val PAGE_HEADER_SIZE = 27
    private const val OPUS_HEADER_START = 28
    private const val OPUS_HEADER_SIZE = 19

    fun isValidName(name: String) = FILE_NAME.matches(name)

    fun isValid(file: ByteArray): Boolean {
        if (file.size > MAX_SIZE) return false
        val duration = durationMs(file) ?: return false
        return duration in 1..MAX_DURATION_MS
    }

    /** The duration of an Opus sound in an Ogg file, or null if it is something else. */
    fun durationMs(file: ByteArray): Long? {
        if (file.size < OPUS_HEADER_START + OPUS_HEADER_SIZE) return null
        if (!file.hasText("OggS", 0) || !file.hasText("OpusHead", OPUS_HEADER_START)) return null
        // Samples at the start that are not played
        val skipped = file.littleEndian(OPUS_HEADER_START + 10, 2)
        val lastPage = (file.size - PAGE_HEADER_SIZE downTo 0).first { file.hasText("OggS", it) }
        // The position at the end of the page, counted from the start of the file
        val samples = file.littleEndian(lastPage + 6, 8)
        return if (samples > skipped) (samples - skipped) / SAMPLES_PER_MS else null
    }

    private fun ByteArray.hasText(text: String, offset: Int) =
        offset + text.length <= size && text.indices.all { this[offset + it] == text[it].code.toByte() }

    private fun ByteArray.littleEndian(offset: Int, bytes: Int): Long =
        (bytes - 1 downTo 0).fold(0L) { value, index ->
            (value shl 8) or (this[offset + index].toLong() and 0xFF)
        }
}
