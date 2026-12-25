package de.andreasnoebel.stickerlink.libwebp

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The rectangle around a text. All lengths are fractions of the sticker.
 *
 * @property rotation clockwise in degrees, around the center
 */
data class TextArea(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotation: Float
) {
    /** @param margin also accepts points next to the text, because small texts are hard to hit */
    fun contains(x: Float, y: Float, margin: Float = 0f): Boolean {
        val (sin, cos) = sinAndCos()
        val dx = x - centerX
        val dy = y - centerY
        return abs(dx * cos + dy * sin) <= width / 2 + margin
                && abs(dy * cos - dx * sin) <= height / 2 + margin
    }

    /** From the top left corner, clockwise. */
    fun corners(): List<Pair<Float, Float>> {
        val (sin, cos) = sinAndCos()
        return listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).map { (right, bottom) ->
            val dx = right * width / 2
            val dy = bottom * height / 2
            centerX + dx * cos - dy * sin to centerY + dx * sin + dy * cos
        }
    }

    private fun sinAndCos(): Pair<Float, Float> {
        val angle = Math.toRadians(rotation.toDouble())
        return sin(angle).toFloat() to cos(angle).toFloat()
    }
}
