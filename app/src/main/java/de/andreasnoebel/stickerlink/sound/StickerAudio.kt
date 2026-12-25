package de.andreasnoebel.stickerlink.sound

import kotlinx.serialization.Serializable
import java.io.File

/**
 * The sound of a sticker while its pack is being edited.
 *
 * @property file with the finished sound
 * @property source null if the original is not available anymore, for example for imported packs
 */
data class StickerAudio(val file: File, val source: SoundSource? = null)

/** @property range the part of the original that is used */
data class SoundSource(val original: File, val range: SoundRange)

/** A part of a sound, in milliseconds. */
@Serializable
data class SoundRange(val start: Long, val end: Long) {

    val duration get() = end - start

    /**
     * Moves one end. The other one follows if the part would become too short or too long.
     *
     * @param bounds that both ends have to stay in
     */
    fun withEnds(newStart: Long, newEnd: Long, bounds: LongRange): SoundRange {
        val minimum = minOf(MIN_DURATION_MS, bounds.last - bounds.first)
        return if (newStart != start) {
            val start = newStart.coerceIn(bounds.first, bounds.last - minimum)
            SoundRange(
                start,
                newEnd.coerceIn(start + minimum, start + SoundConverter.MAX_DURATION_MS)
                    .coerceAtMost(bounds.last)
            )
        } else {
            val end = newEnd.coerceIn(bounds.first + minimum, bounds.last)
            SoundRange(
                newStart.coerceIn(end - SoundConverter.MAX_DURATION_MS, end - minimum)
                    .coerceAtLeast(bounds.first),
                end
            )
        }
    }

    companion object {
        const val MIN_DURATION_MS = 100L

        /** As much as possible from the start of the sound. */
        fun startOf(duration: Long) =
            SoundRange(0, duration.coerceAtMost(SoundConverter.MAX_DURATION_MS))
    }
}
