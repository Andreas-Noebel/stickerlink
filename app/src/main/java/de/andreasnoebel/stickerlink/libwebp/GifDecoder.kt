package de.andreasnoebel.stickerlink.libwebp

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Reads all frames of a GIF. Android can only play GIFs, but not return their single frames.
 *
 * @throws IOException if the data is no GIF or incomplete
 */
class GifDecoder(data: ByteBuffer) {

    private class Frame(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val interlaced: Boolean,
        val palette: IntArray,
        val transparentIndex: Int,
        val disposal: Int,
        val duration: Int,
        /** Position of the compressed pixels */
        val dataPosition: Int
    )

    private val data = data.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    private val frames = mutableListOf<Frame>()

    var width = 0
        private set
    var height = 0
        private set

    val frameAmount get() = frames.size

    /** How long each frame is shown in milliseconds, as stored in the file. This can be 0. */
    val durations get() = frames.map { it.duration }

    init {
        try {
            readStructure()
        } catch (e: BufferUnderflowException) {
            throw IOException("GIF is incomplete", e)
        } catch (e: IllegalArgumentException) {
            // A position behind the end of the data
            throw IOException("GIF is incomplete", e)
        }
        if (frames.isEmpty() || width == 0 || height == 0)
            throw IOException("GIF without image")
        if (width.toLong() * height > MAX_PIXELS)
            throw IOException("GIF is too large: $width x $height")
    }

    /**
     * Calls [onFrame] with the complete image of the first [amount] frames as ARGB pixels.
     * The array is reused for the next frame.
     */
    fun forEachFrame(amount: Int = frameAmount, onFrame: (index: Int, pixels: IntArray) -> Unit) {
        val canvas = IntArray(width * height)
        var backup: IntArray? = null
        for (index in 0 until amount) {
            val frame = frames[index]
            if (frame.disposal == RESTORE_PREVIOUS) {
                backup = backup?.also { canvas.copyInto(it) } ?: canvas.copyOf()
            }
            draw(frame, canvas)
            onFrame(index, canvas)
            when (frame.disposal) {
                RESTORE_PREVIOUS -> backup?.copyInto(canvas)
                RESTORE_BACKGROUND -> clear(frame, canvas)
            }
        }
    }

    private fun readStructure() {
        val signature = ByteArray(6).also { data.get(it) }.decodeToString()
        if (signature != "GIF87a" && signature != "GIF89a")
            throw IOException("Not a GIF")
        width = readShort()
        height = readShort()
        val flags = readByte()
        skip(2) // Background color and aspect ratio, which are ignored everywhere
        val globalPalette = if (flags and 0x80 != 0) readPalette(flags) else IntArray(0)

        var transparentIndex = -1
        var disposal = 0
        var duration = 0
        // Some files end without the terminator
        while (data.hasRemaining()) {
            when (readByte()) {
                EXTENSION -> {
                    if (readByte() == GRAPHIC_CONTROL) {
                        val size = readByte()
                        val next = data.position() + size
                        if (size >= 4) {
                            val control = readByte()
                            duration = readShort() * 10
                            val index = readByte()
                            transparentIndex = if (control and 1 != 0) index else -1
                            disposal = control shr 2 and 7
                        }
                        data.position(next)
                    }
                    skipBlocks()
                }

                IMAGE -> {
                    val x = readShort()
                    val y = readShort()
                    val frameWidth = readShort()
                    val frameHeight = readShort()
                    val frameFlags = readByte()
                    val palette =
                        if (frameFlags and 0x80 != 0) readPalette(frameFlags) else globalPalette
                    if (frames.isEmpty() && (width == 0 || height == 0)) {
                        width = x + frameWidth
                        height = y + frameHeight
                    }
                    frames += Frame(
                        x, y, frameWidth, frameHeight, frameFlags and 0x40 != 0, palette,
                        transparentIndex, disposal, duration, data.position()
                    )
                    skip(1)
                    skipBlocks()
                    transparentIndex = -1
                    disposal = 0
                    duration = 0
                }

                // Some programs write superfluous zeros between the blocks
                0 -> {}

                // The terminator, or data after the last frame that does not belong to the image
                else -> return
            }
        }
    }

    private fun readPalette(flags: Int) = IntArray(2 shl (flags and 7)) {
        OPAQUE or (readByte() shl 16) or (readByte() shl 8) or readByte()
    }

    private fun readByte() = data.get().toInt() and 0xFF

    private fun readShort() = data.getShort().toInt() and 0xFFFF

    private fun skip(amount: Int) {
        data.position(data.position() + amount)
    }

    private fun skipBlocks() {
        while (true) {
            val size = readByte()
            if (size == 0) return
            skip(size)
        }
    }

    private fun clear(frame: Frame, canvas: IntArray) {
        val left = frame.x.coerceAtMost(width)
        val right = (frame.x + frame.width).coerceAtMost(width)
        for (y in frame.y until (frame.y + frame.height).coerceAtMost(height)) {
            canvas.fill(0, y * width + left, y * width + right)
        }
    }

    private fun draw(frame: Frame, canvas: IntArray) {
        var column = 0
        var row = 0
        var pass = if (frame.interlaced) 0 else INTERLACE_STARTS.lastIndex + 1

        decodePixels(frame) { index ->
            val x = frame.x + column
            val y = frame.y + row
            if (index != frame.transparentIndex && index < frame.palette.size
                && x < width && y < height
            ) {
                canvas[y * width + x] = frame.palette[index]
            }
            if (++column == frame.width) {
                column = 0
                if (pass <= INTERLACE_STARTS.lastIndex) {
                    row += INTERLACE_STEPS[pass]
                    // Small images have no rows in some of the passes
                    while (row >= frame.height && pass < INTERLACE_STARTS.lastIndex) {
                        row = INTERLACE_STARTS[++pass]
                    }
                } else {
                    row++
                }
            }
        }
    }

    /** Decompresses the color indices of a frame (LZW). Damaged data ends the frame early. */
    private inline fun decodePixels(frame: Frame, onPixel: (Int) -> Unit) {
        data.position(frame.dataPosition)
        val minCodeSize = readByte()
        if (minCodeSize !in 1..11) throw IOException("Invalid GIF data")

        val clearCode = 1 shl minCodeSize
        val prefix = IntArray(MAX_CODES)
        val suffix = IntArray(MAX_CODES) { if (it < clearCode) it else 0 }
        val stack = IntArray(MAX_CODES + 1)

        var codeSize = minCodeSize + 1
        var nextCode = clearCode + 2
        var previous = -1
        var firstOfPrevious = 0

        var bits = 0
        var bitAmount = 0
        var blockRemaining = 0
        var pixelsRemaining = frame.width.toLong() * frame.height

        while (pixelsRemaining > 0) {
            while (bitAmount < codeSize) {
                if (blockRemaining == 0) {
                    blockRemaining = readByte()
                    if (blockRemaining == 0) return
                }
                bits = bits or (readByte() shl bitAmount)
                bitAmount += 8
                blockRemaining--
            }
            val code = bits and ((1 shl codeSize) - 1)
            bits = bits ushr codeSize
            bitAmount -= codeSize

            if (code == clearCode) {
                codeSize = minCodeSize + 1
                nextCode = clearCode + 2
                previous = -1
                continue
            }
            if (code == clearCode + 1 || code > nextCode) return
            if (previous == -1 && code >= clearCode) return
            // When the table is full, there is no code that is about to be defined
            if (code == nextCode && nextCode == MAX_CODES) return

            var stackSize = 0
            var current = code
            if (code == nextCode) {
                stack[stackSize++] = firstOfPrevious
                current = previous
            }
            while (current >= clearCode) {
                stack[stackSize++] = suffix[current]
                current = prefix[current]
            }
            stack[stackSize++] = current
            firstOfPrevious = current

            if (previous != -1 && nextCode < MAX_CODES) {
                prefix[nextCode] = previous
                suffix[nextCode] = current
                nextCode++
                if (nextCode == 1 shl codeSize && codeSize < 12) codeSize++
            }
            previous = code

            while (stackSize > 0 && pixelsRemaining > 0) {
                onPixel(stack[--stackSize])
                pixelsRemaining--
            }
        }
    }

    companion object {
        private const val MAX_CODES = 4096
        private const val OPAQUE = 0xFF shl 24

        // The pixels are held in memory, so this protects against crashes
        private const val MAX_PIXELS = 8_000_000

        private const val EXTENSION = 0x21
        private const val GRAPHIC_CONTROL = 0xF9
        private const val IMAGE = 0x2C
        private const val RESTORE_BACKGROUND = 2
        private const val RESTORE_PREVIOUS = 3

        private val INTERLACE_STARTS = intArrayOf(0, 4, 2, 1)
        private val INTERLACE_STEPS = intArrayOf(8, 8, 4, 2)

        fun isGif(file: File): Boolean {
            val start = ByteArray(4)
            return file.inputStream().use { it.read(start) } == 4 && start.decodeToString() == "GIF8"
        }

        fun open(file: File) = GifDecoder(RandomAccessFile(file, "r").use {
            it.channel.map(FileChannel.MapMode.READ_ONLY, 0, it.length())
        })
    }
}
