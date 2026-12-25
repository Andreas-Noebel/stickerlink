package de.andreasnoebel.stickerlink.libwebp

import kotlinx.serialization.Serializable
import java.io.File

/**
 * How an image is placed on a sticker. The default shows it as large as possible.
 *
 * @property zoom 1 fits the whole image into the space inside of padding and border
 * @property offsetX moves the image, as a fraction of that space. The same applies to [offsetY].
 * @property padding free space at each side in pixels of the sticker
 * @property borderWidth in pixels of the sticker, or 0 for no border
 * @property borderColor as ARGB
 * @property text drawn above everything else, or blank for no text
 * @property moreTexts drawn above [text]. Separate, because older versions only know one text.
 * @property shape which part of the image is used
 * @property drawing lines from bottom to top, above the image and below the texts
 * @property trim only matters for animations
 */
@Serializable
data class StickerEdit(
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val padding: Int = 0,
    val borderWidth: Int = 0,
    val borderColor: Int = WHITE,
    val text: StickerText = StickerText(),
    val trim: StickerTrim = StickerTrim(),
    val moreTexts: List<StickerText> = emptyList(),
    val shape: ImageShape = ImageShape(),
    val drawing: List<DrawnLine> = emptyList()
) {
    /** False for values that the editor can't produce, e.g. in damaged files. */
    val isValid
        get() = zoom in 0.1f..10f && offsetX in -10f..10f && offsetY in -10f..10f
                && padding in 0..128 && borderWidth in 0..64 && trim.isValid && shape.isValid
                && texts.size <= MAX_TEXTS && texts.all { it.isValid }
                && drawing.all { it.isValid } && drawnPoints <= DrawnLine.MAX_POINTS

    val drawnPoints get() = drawing.sumOf { it.points.size / 2 }

    /** All texts from bottom to top. There is always at least one, but it can be blank. */
    val texts get() = listOf(text) + moreTexts

    fun withTexts(texts: List<StickerText>) =
        copy(text = texts.firstOrNull() ?: StickerText(), moreTexts = texts.drop(1))

    fun withoutBlankTexts() = if (texts.none { it.content.isBlank() }) this
    else withTexts(texts.filter { it.content.isNotBlank() })

    /** The used part of the image fills the sticker again. */
    fun withPartOf(shape: ImageShape) =
        copy(shape = shape, zoom = 1f, offsetX = 0f, offsetY = 0f)

    fun turned() = copy(shape = shape.turned(), offsetX = 0f - offsetY, offsetY = offsetX)

    fun mirrored() = copy(shape = shape.mirrored(), offsetX = 0f - offsetX)

    fun withFrameOf(other: StickerEdit) = copy(
        padding = other.padding, borderWidth = other.borderWidth, borderColor = other.borderColor
    )

    companion object {
        const val WHITE = -1
        const val MAX_TEXTS = 10
    }
}

/**
 * @property size of the font in pixels of the sticker. Smaller if a word would not fit otherwise.
 * @property centerX as a fraction of the sticker. The same applies to [centerY].
 * @property color as ARGB
 * @property rotation clockwise in degrees
 * @property outlineColor as ARGB, or null for black or white, whichever stands out more
 */
@Serializable
data class StickerText(
    val content: String = "",
    val size: Int = 72,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.85f,
    val color: Int = StickerEdit.WHITE,
    val rotation: Float = 0f,
    val font: StickerFont = StickerFont.BOLD,
    val outlineColor: Int? = null
) {
    val isValid
        get() = content.length <= 200 && size in 8..400
                && centerX in 0f..1f && centerY in 0f..1f
                && rotation in -180f..180f
}

/** The imported image of a sticker and how the sticker was made from it. */
data class StickerSource(val original: File, val edit: StickerEdit = StickerEdit())
