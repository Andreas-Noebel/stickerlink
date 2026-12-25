package de.andreasnoebel.stickerlink.libwebp

import kotlinx.serialization.Serializable

/**
 * A line that was drawn on a sticker with a finger.
 *
 * @property points x and y of all points, as fractions of the sticker. They can be a bit outside.
 * @property width in pixels of the sticker
 * @property color as ARGB
 * @property isEraser removes the lines below instead, but not the image
 */
@Serializable
data class DrawnLine(
    val points: List<Float>,
    val width: Int,
    val color: Int = StickerEdit.WHITE,
    val isEraser: Boolean = false
) {
    val isValid
        get() = points.size >= 2 && points.size % 2 == 0 && points.all { it in -0.5f..1.5f }
                && width in 1..200

    companion object {
        /** Of all lines together, because the drawing has to be kept while the app is closed. */
        const val MAX_POINTS = 15_000
    }
}
