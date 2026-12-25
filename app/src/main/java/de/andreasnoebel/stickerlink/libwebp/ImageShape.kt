package de.andreasnoebel.stickerlink.libwebp

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * The part of the original image that is used, and how it is turned. All positions are fractions of
 * the original image, no matter how it is turned.
 *
 * @property quarterTurns clockwise, after mirroring
 * @property left first column that is used. The same applies to the other sides.
 * @property outline x and y of the points around a part that was cut out by hand, or empty
 */
@Serializable
data class ImageShape(
    val quarterTurns: Int = 0,
    val isMirrored: Boolean = false,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
    val outline: List<Float> = emptyList()
) {
    val isValid
        get() = quarterTurns in 0..3
                && left in 0f..1f && right in 0f..1f && right - left >= MIN_SIZE / 2
                && top in 0f..1f && bottom in 0f..1f && bottom - top >= MIN_SIZE / 2
                && (outline.isEmpty() || outline.size in 6..2 * MAX_POINTS)
                && outline.size % 2 == 0 && outline.all { it in 0f..1f }

    val isWholeImage
        get() = left == 0f && top == 0f && right == 1f && bottom == 1f && outline.isEmpty()

    fun wholeImage() = ImageShape(quarterTurns, isMirrored)

    fun turned() = copy(quarterTurns = (quarterTurns + 1) % 4)

    /** Swaps left and right as they are seen, also if the image is turned. */
    fun mirrored() = copy(quarterTurns = (4 - quarterTurns) % 4, isMirrored = !isMirrored)

    /** Size in pixels of the used part after turning it. */
    fun sizeOf(width: Int, height: Int): Pair<Int, Int> {
        val usedWidth = ((right - left) * width).roundToInt().coerceAtLeast(1)
        val usedHeight = ((bottom - top) * height).roundToInt().coerceAtLeast(1)
        return if (quarterTurns % 2 == 0) usedWidth to usedHeight else usedHeight to usedWidth
    }

    /** Where a point of the original image is after mirroring and turning it. */
    fun toView(x: Float, y: Float): Pair<Float, Float> {
        var point = (if (isMirrored) 1 - x else x) to y
        repeat(quarterTurns) { point = 1 - point.second to point.first }
        return point
    }

    /** The opposite of [toView]. */
    fun toOriginal(x: Float, y: Float): Pair<Float, Float> {
        var point = x to y
        repeat(quarterTurns) { point = point.second to 1 - point.first }
        return (if (isMirrored) 1 - point.first else point.first) to point.second
    }

    companion object {
        /** Smaller parts would only show a few pixels. */
        const val MIN_SIZE = 0.05f
        const val MAX_POINTS = 1_000
    }
}
