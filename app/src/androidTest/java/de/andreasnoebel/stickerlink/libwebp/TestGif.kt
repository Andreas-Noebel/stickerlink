package de.andreasnoebel.stickerlink.libwebp

import java.io.ByteArrayOutputStream

/** Writes small GIFs without compression. Colors are indices of [PALETTE]. */
class TestGif(private val width: Int, private val height: Int) {

    private val out = ByteArrayOutputStream()

    init {
        out.write("GIF89a".toByteArray())
        short(width)
        short(height)
        bytes(0x81, 0, 0) // Global palette with 4 colors
        PALETTE.forEach { bytes(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) }
    }

    /** @param duration in milliseconds */
    fun frame(
        color: Int,
        duration: Int = 100,
        x: Int = 0,
        y: Int = 0,
        width: Int = this.width,
        height: Int = this.height,
        disposal: Int = 0,
        transparentColor: Int? = null,
        interlaced: Boolean = false,
        pixels: List<Int> = List(width * height) { color }
    ) = apply {
        bytes(0x21, 0xF9, 4, (disposal shl 2) or if (transparentColor != null) 1 else 0)
        short(duration / 10)
        bytes(transparentColor ?: 0, 0)
        bytes(0x2C)
        listOf(x, y, width, height).forEach(::short)
        bytes(if (interlaced) 0x40 else 0)

        // With 7 bits per color every code has 8 bits, as long as the table is cleared in time
        bytes(7)
        pixels.chunked(100).forEach { chunk ->
            bytes(chunk.size + 1, CLEAR)
            chunk.forEach { bytes(it) }
        }
        bytes(1, CLEAR + 1, 0)
    }

    fun toByteArray(): ByteArray {
        bytes(0x3B)
        return out.toByteArray()
    }

    private fun bytes(vararg values: Int) = values.forEach(out::write)

    private fun short(value: Int) = bytes(value and 0xFF, value shr 8)

    companion object {
        const val RED = 0
        const val GREEN = 1
        const val BLUE = 2
        const val WHITE = 3
        val PALETTE = listOf(0xFF0000, 0x00FF00, 0x0000FF, 0xFFFFFF)
        private const val CLEAR = 128
    }
}
