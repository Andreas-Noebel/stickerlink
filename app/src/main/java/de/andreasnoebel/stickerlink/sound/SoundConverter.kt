package de.andreasnoebel.stickerlink.sound

import de.andreasnoebel.stickerlink.whatsapp.StickerSound
import java.io.File
import java.io.IOException

/** Turns audio and video files into sounds for stickers. */
object SoundConverter {
    /**
     * WhatsApp allows 10 seconds. A bit less is used, because programs measure the duration
     * differently, and WhatsApp rejects the whole pack if one sound is too long.
     */
    const val MAX_DURATION_MS = 9_900L

    /**
     * Returns the content of an `.opus` file. Everything after [MAX_DURATION_MS] is left out.
     *
     * @throws IOException if the file has no sound in this part, or it can't be read
     */
    fun convert(file: File, startMs: Long = 0, endMs: Long = Long.MAX_VALUE): ByteArray {
        val end = endMs.coerceAtMost(startMs + MAX_DURATION_MS)
        val sound = SoundDecoder.decode(file, startMs, end)
        val samples = SoundProcessing.resample(
            sound.samples, sound.sampleRate, OpusEncoder.SAMPLE_RATE
        )
        val result =
            OpusEncoder.encode(SoundProcessing.fadeEdges(SoundProcessing.normalize(samples)))
        if (!StickerSound.isValid(result)) throw IOException("Sound does not fit into a sticker")
        return result
    }
}
