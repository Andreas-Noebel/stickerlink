package de.andreasnoebel.stickerlink.libwebp

import android.graphics.Bitmap
import android.graphics.Rect
import java.io.IOException

/**
 * Creates WebP animations. All functions can be used by several threads at the same time and throw
 * an [IOException] if they fail.
 *
 * libwebp also has an encoder for whole animations. It is not used here because it is slower and,
 * at the low quality that stickers need, ignores slow changes, which leaves traces behind.
 */
object WebPEncoder {

    /**
     * Image of an animation that replaces an area of the one before.
     *
     * @property data the content of a WebP file
     * @property left has to be even, like [top]
     * @property duration in milliseconds
     */
    class Frame(val data: ByteArray, val left: Int, val top: Int, val duration: Int)

    /** Compresses an area of the image. The [quality] goes from 0 to 100. */
    fun encode(image: Bitmap, area: Rect, quality: Int): ByteArray =
        nativeEncode(image, area.left, area.top, area.width(), area.height(), quality)

    /** Returns the content of a WebP file with all frames. */
    fun assemble(width: Int, height: Int, frames: List<Frame>): ByteArray = nativeAssemble(
        width, height,
        Array(frames.size) { frames[it].data },
        IntArray(frames.size) { frames[it].left },
        IntArray(frames.size) { frames[it].top },
        IntArray(frames.size) { frames[it].duration }
    )

    private external fun nativeEncode(
        image: Bitmap, left: Int, top: Int, width: Int, height: Int, quality: Int
    ): ByteArray

    private external fun nativeAssemble(
        width: Int, height: Int,
        images: Array<ByteArray>, lefts: IntArray, tops: IntArray, durations: IntArray
    ): ByteArray

    init {
        System.loadLibrary("native_webp")
    }
}
