package de.andreasnoebel.stickerlink.libwebp

import android.graphics.Bitmap
import java.io.File
import java.io.IOException

/**
 * Reads all frames of a WebP animation. Has to be closed and is not thread-safe.
 *
 * @throws IOException if the data is incomplete or damaged
 */
class WebPDecoder(data: ByteArray) : AutoCloseable {

    private var handle = nativeCreate(data)

    val width = nativeGetWidth(handle)
    val height = nativeGetHeight(handle)

    /** How long each frame is shown in milliseconds, as stored in the file. This can be 0. */
    val durations = nativeGetDurations(handle).toList()

    /**
     * Calls [onFrame] with the complete image of the first [amount] frames.
     * The bitmap is reused for the next frame.
     */
    fun forEachFrame(amount: Int = durations.size, onFrame: (index: Int, image: Bitmap) -> Unit) {
        check(handle != 0L) { "Decoder is closed" }
        nativeReset(handle)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (index in 0 until amount.coerceAtMost(durations.size)) {
            nativeDecodeNext(handle, bitmap)
            onFrame(index, bitmap)
        }
        bitmap.recycle()
    }

    override fun close() {
        if (handle != 0L) nativeDelete(handle)
        handle = 0
    }

    private external fun nativeCreate(data: ByteArray): Long
    private external fun nativeGetWidth(handle: Long): Int
    private external fun nativeGetHeight(handle: Long): Int
    private external fun nativeGetDurations(handle: Long): IntArray
    private external fun nativeReset(handle: Long)
    private external fun nativeDecodeNext(handle: Long, bitmap: Bitmap)
    private external fun nativeDelete(handle: Long)

    companion object {
        init {
            System.loadLibrary("native_webp")
        }

        /** Checks the header: RIFF, WEBP, VP8X and the flag for animations. */
        fun isAnimation(file: File): Boolean {
            val header = ByteArray(21)
            if (file.inputStream().use { it.read(header) } < header.size) return false
            fun text(position: Int) = header.decodeToString(position, position + 4)
            return text(0) == "RIFF" && text(8) == "WEBP" && text(12) == "VP8X"
                    && header[20].toInt() and 0x02 != 0
        }
    }
}
