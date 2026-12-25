package de.andreasnoebel.stickerlink.libwebp

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Frame of a WebP file, read independently of libwebp to check what is really in the file. */
data class WebPFrame(val x: Int, val y: Int, val width: Int, val height: Int, val duration: Int) {
    companion object {
        fun read(file: ByteArray): List<WebPFrame> {
            val data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
            fun int24(position: Int) = data.getInt(position) and 0xFFFFFF
            val frames = mutableListOf<WebPFrame>()
            var position = 12
            while (position + 8 <= file.size) {
                val start = position + 8
                if (file.decodeToString(position, position + 4) == "ANMF") {
                    frames += WebPFrame(
                        x = int24(start) * 2,
                        y = int24(start + 3) * 2,
                        width = int24(start + 6) + 1,
                        height = int24(start + 9) + 1,
                        duration = int24(start + 12)
                    )
                }
                val size = data.getInt(position + 4)
                position = start + size + size % 2
            }
            return frames
        }
    }
}
