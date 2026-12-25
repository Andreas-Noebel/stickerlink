package de.andreasnoebel.stickerlink.libwebp

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * The part of an animation that is used for a sticker. All times are milliseconds of the original
 * animation. WhatsApp allows at most 10 seconds, so everything after that is left out.
 *
 * @property end null for as much as possible
 * @property speed 2 plays the animation twice as fast
 */
@Serializable
data class StickerTrim(
    val start: Int = 0,
    val end: Int? = null,
    val speed: Float = 1f
) {
    val isValid
        get() = start in 0..MAX_TIME && (end == null || end in start + 1..MAX_TIME)
                && speed in 0.1f..10f

    private val maxLength get() = (MAX_DURATION * speed).roundToInt()

    /** @param total duration of the original */
    fun endIn(total: Int) = minOf(end ?: total, total, start + maxLength)

    /** How long the sticker is. */
    fun durationIn(total: Int) = ((endIn(total) - start) / speed).roundToInt().coerceAtLeast(0)

    /** Moving one end also moves the other one, if the part would be too long otherwise. */
    fun withRange(newStart: Int, newEnd: Int, total: Int): StickerTrim {
        val minLength = minOf(MIN_LENGTH, total)
        val start: Int
        val end: Int
        if (newStart != this.start) {
            val currentEnd = newEnd.coerceIn(minLength, total)
            start = newStart.coerceIn(0, currentEnd - minLength)
            end = currentEnd.coerceAtMost(start + maxLength)
        } else {
            val currentStart = newStart.coerceIn(0, total - minLength)
            end = newEnd.coerceIn(currentStart + minLength, total)
            start = currentStart.coerceAtLeast(end - maxLength)
        }
        // An end that was chosen stays the same when the speed changes
        val isAutomatic = this.end == null && newStart != this.start && end == start + maxLength
        return copy(start = start, end = end.takeIf { it < total && !isAutomatic })
    }

    /** @property index of the image in the original */
    data class Frame(val index: Int, val duration: Int)

    /** @param durations of all images of the original */
    fun select(durations: List<Int>): List<Frame> {
        val end = endIn(durations.total())
        val frames = mutableListOf<Frame>()
        var time = 0L
        var used = 0
        for ((index, duration) in durations.withIndex()) {
            if (time >= end) break
            time += duration
            if (time <= start) continue
            val usedUntil = ((minOf(time, end.toLong()) - start) / speed).roundToInt()
            // WhatsApp refuses shorter images, so their time is added to the next one
            if (usedUntil - used < MIN_FRAME_DURATION) continue
            frames += Frame(index, usedUntil - used)
            used = usedUntil
        }
        val remaining = durationIn(durations.total()) - used
        if (remaining > 0 && frames.isNotEmpty()) {
            frames += frames.removeAt(frames.lastIndex).let {
                it.copy(duration = it.duration + remaining)
            }
        }
        return frames
    }

    companion object {
        const val MAX_DURATION = 10_000
        const val MIN_FRAME_DURATION = 8
        private const val MIN_LENGTH = 200
        private const val MAX_TIME = 1_000_000_000

        /** Damaged files can contain any duration. */
        fun List<Int>.total() = sumOf { it.toLong() }.coerceAtMost(MAX_TIME.toLong()).toInt()
    }
}
