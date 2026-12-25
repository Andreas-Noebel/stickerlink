package de.andreasnoebel.stickerlink.libwebp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import de.andreasnoebel.stickerlink.libwebp.StickerTrim.Companion.MAX_DURATION
import de.andreasnoebel.stickerlink.libwebp.StickerTrim.Companion.MIN_FRAME_DURATION
import de.andreasnoebel.stickerlink.libwebp.StickerTrim.Companion.total
import java.io.File
import java.io.IOException
import java.util.stream.Collectors
import kotlin.math.max
import kotlin.math.sqrt

interface WebPConverter {
    /** [onSuccess] is told whether the end of an animation was cut off because it was too long. */
    fun convert(
        input: File,
        output: File,
        edit: StickerEdit = StickerEdit(),
        onSuccess: (shortened: Boolean) -> Unit,
        onError: (String) -> Unit
    )

    /**
     * Loads the whole image for a preview, no matter how it is trimmed. Large animations are reduced
     * to fewer and smaller frames.
     */
    fun loadFrames(input: File): List<ImageFrame>
}

/** @property duration in milliseconds */
class ImageFrame(val image: Bitmap, val duration: Int)

/**
 * Creates stickers for WhatsApp: animated WebP files with 512 x 512 pixels, at most
 * 500 KB and at most 10 seconds.
 * Images keep their proportions, the remaining space is transparent.
 */
class NativeWebPConverter : WebPConverter {

    /** @property frameStep keeps only every n-th frame, which is then shown longer */
    private data class Compression(val quality: Int, val frameStep: Int = 1) {
        /** Rough estimate from real animations: a low quality saves little, fewer frames a lot. */
        val relativeSize get() = (0.9 + quality / 100.0) / frameStep
    }

    /**
     * @property durations of all frames that are used
     * @property forEachFrame calls the function with the complete image of each frame in its
     * original size. The bitmap is reused for the next frame.
     */
    private class SourceAnimation(
        val durations: List<Int>,
        val shortened: Boolean,
        val forEachFrame: (onFrame: (index: Int, image: Bitmap) -> Unit) -> Unit
    )

    override fun convert(
        input: File,
        output: File,
        edit: StickerEdit,
        onSuccess: (shortened: Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        var shortened = false
        val result = useAnimation(input, edit.trim) { animation ->
            shortened = animation.shortened
            compress(animation, edit)
        } ?: encodeStillImage(input, edit)

        if (result.size > MAX_FILE_SIZE) {
            onError("Image too large (${result.size / 1024} KByte) Max allowed (500 KByte)")
        } else {
            output.writeBytes(result)
            onSuccess(shortened)
        }
    }

    override fun loadFrames(input: File): List<ImageFrame> = useAnimation(input) { animation ->
        // More for long animations, because only a part of them is played
        val amount = (animation.durations.total() / PREVIEW_FRAME_DURATION)
            .coerceIn(MIN_PREVIEW_FRAMES, MAX_PREVIEW_FRAMES)
        val step = (animation.durations.size + amount - 1) / amount
        val frames = (animation.durations.size + step - 1) / step
        val size = sqrt(MAX_PREVIEW_PIXELS / frames.toFloat()).toInt().coerceAtMost(MAX_PREVIEW_SIZE)
        val durations = animation.durations.chunked(step) { it.sum() }
        buildList {
            animation.forEachFrame { index, image ->
                if (index % step == 0) {
                    add(ImageFrame(image.copyWithin(size), durations[index / step]))
                }
            }
        }
    } ?: listOf(ImageFrame(decodeStillImage(input), MAX_DURATION))

    private fun Bitmap.copyWithin(maxSize: Int): Bitmap {
        val scale = maxSize / max(width, height).toFloat()
        if (scale >= 1) return copy(Bitmap.Config.ARGB_8888, false)
        return Bitmap.createScaledBitmap(
            this, max((width * scale).toInt(), 1), max((height * scale).toInt(), 1), true
        )
    }

    /**
     * Returns the result of [block], or null if the file is not an animation.
     *
     * @param trim null for the whole animation
     */
    private fun <T> useAnimation(
        input: File,
        trim: StickerTrim? = null,
        block: (SourceAnimation) -> T
    ): T? = when {
        GifDecoder.isGif(input) -> {
            val gif = GifDecoder.open(input)
            block(animation(gif.durations, trim) { amount, onFrame ->
                val bitmap = Bitmap.createBitmap(gif.width, gif.height, Bitmap.Config.ARGB_8888)
                gif.forEachFrame(amount) { index, pixels ->
                    bitmap.setPixels(pixels, 0, gif.width, 0, 0, gif.width, gif.height)
                    onFrame(index, bitmap)
                }
                bitmap.recycle()
            })
        }

        WebPDecoder.isAnimation(input) -> WebPDecoder(input.readBytes()).use {
            block(animation(it.durations, trim, it::forEachFrame))
        }

        else -> null
    }

    private fun animation(
        sourceDurations: List<Int>,
        trim: StickerTrim?,
        forEachFrame: (amount: Int, onFrame: (Int, Bitmap) -> Unit) -> Unit
    ): SourceAnimation {
        val durations = sourceDurations.map(::shownDuration)
        val total = durations.total()
        val frames = trim?.select(durations)
            ?: durations.mapIndexed { index, duration -> StickerTrim.Frame(index, duration) }
        if (frames.isEmpty()) throw IOException("Animation without frames")
        val positions = frames.withIndex().associate { (position, frame) -> frame.index to position }
        return SourceAnimation(
            durations = frames.map { it.duration },
            shortened = trim != null && trim.endIn(total) < minOf(trim.end ?: total, total)
        ) { onFrame ->
            // The images before are needed as well, because each one only contains the changes
            forEachFrame(frames.last().index + 1) { index, image ->
                positions[index]?.let { onFrame(it, image) }
            }
        }
    }

    /** Browsers show very short frames for 100 ms, and many animations rely on that. */
    private fun shownDuration(duration: Int) = if (duration <= 10) 100 else duration

    /** Returns the first result that is small enough, or the last one if there is none. */
    private fun compress(source: SourceAnimation, edit: StickerEdit): ByteArray {
        val compressions = compressionsFor(source)
        var used = compressions.first()
        var result = encode(source, used, edit)
        for (compression in compressions.drop(1)) {
            if (result.size <= MAX_FILE_SIZE) break
            // Skips attempts that are hopeless even if they save more than usual
            val expectedSize = result.size * compression.relativeSize / used.relativeSize
            if (0.85 * expectedSize > MAX_FILE_SIZE && compression != compressions.last()) continue
            used = compression
            result = encode(source, compression, edit)
        }
        return result
    }

    /**
     * Prefers a lower image quality to fewer images. At least 2.5 images per second remain,
     * because a jerky animation is still better than a refused sticker.
     */
    private fun compressionsFor(source: SourceAnimation): List<Compression> {
        val frameDuration = source.durations.average()
        return COMPRESSIONS.filter {
            it.frameStep == 1 ||
                    (it.frameStep < source.durations.size
                            && it.frameStep * frameDuration <= MAX_REDUCED_FRAME_DURATION)
        }
    }

    /** Every image is reduced to the area that differs from the one before. */
    private fun encode(
        source: SourceAnimation,
        compression: Compression,
        edit: StickerEdit
    ): ByteArray {
        val encoder = AnimationEncoder(compression.quality)
        var previous: IntArray? = null

        source.forEachFrame { index, image ->
            if (index % compression.frameStep != 0) return@forEachFrame
            val end = minOf(index + compression.frameStep, source.durations.size)
            val duration = source.durations.subList(index, end).sum()

            val sticker = StickerRenderer.render(image, edit)
            val pixels = IntArray(STICKER_SIZE * STICKER_SIZE)
            sticker.getPixels(pixels, 0, STICKER_SIZE, 0, 0, STICKER_SIZE, STICKER_SIZE)
            val area = previous?.let { changedArea(it, pixels) } ?: STICKER_AREA
            previous = pixels
            encoder.add(sticker, area, duration)
        }
        return encoder.finish()
    }

    /**
     * Compressing takes the longest, so it is done in parallel. The images need too much memory to
     * do that with all of them at once.
     */
    private class AnimationEncoder(private val quality: Int) {

        private class Image(val bitmap: Bitmap, val area: Rect, var duration: Int)

        private val waiting = mutableListOf<Image>()
        private val frames = mutableListOf<WebPEncoder.Frame>()

        /** Takes over the [bitmap]. An empty [area] means that nothing has changed. */
        fun add(bitmap: Bitmap, area: Rect, duration: Int) {
            if (area.isEmpty) {
                bitmap.recycle()
                waiting.last().duration += duration
                return
            }
            // The last image stays, because it may be shown longer
            if (waiting.size == PARALLEL_IMAGES) encodeWaiting(keep = 1)
            waiting += Image(bitmap, area, duration)
        }

        fun finish(): ByteArray {
            // WhatsApp only accepts animations, so a single image needs a second frame
            waiting.singleOrNull()?.takeIf { frames.isEmpty() }?.let {
                it.duration = (it.duration - MIN_FRAME_DURATION).coerceAtLeast(MIN_FRAME_DURATION)
                val copy = it.bitmap.copy(Bitmap.Config.ARGB_8888, false)
                waiting += Image(copy, Rect(0, 0, BLOCK_SIZE, BLOCK_SIZE), MIN_FRAME_DURATION)
            }
            encodeWaiting(keep = 0)
            return WebPEncoder.assemble(STICKER_SIZE, STICKER_SIZE, frames)
        }

        private fun encodeWaiting(keep: Int) {
            val images = waiting.dropLast(keep)
            frames += images.parallelStream().map {
                val data = WebPEncoder.encode(it.bitmap, it.area, quality)
                it.bitmap.recycle()
                WebPEncoder.Frame(data, it.area.left, it.area.top, it.duration)
            }.collect(Collectors.toList())
            waiting.subList(0, images.size).clear()
        }
    }

    /**
     * Returns the area that contains all changes, or an empty one. It consists of whole blocks, as
     * WebP compresses them together. Changes at the edge would otherwise leave traces behind.
     */
    private fun changedArea(before: IntArray, after: IntArray): Rect {
        var left = STICKER_SIZE
        var right = -1
        var top = STICKER_SIZE
        var bottom = -1
        for (y in 0 until STICKER_SIZE) {
            val row = y * STICKER_SIZE
            var x = 0
            while (x < STICKER_SIZE && before[row + x] == after[row + x]) x++
            if (x == STICKER_SIZE) continue
            left = minOf(left, x)
            x = STICKER_SIZE - 1
            while (before[row + x] == after[row + x]) x--
            right = maxOf(right, x)
            top = minOf(top, y)
            bottom = y
        }
        if (bottom == -1) return Rect()
        // The margin of two pixels is for the colors, which are stored in half the resolution
        return Rect(
            (left - 2).coerceAtLeast(0) / BLOCK_SIZE * BLOCK_SIZE,
            (top - 2).coerceAtLeast(0) / BLOCK_SIZE * BLOCK_SIZE,
            ((right + 2) / BLOCK_SIZE + 1).coerceAtMost(STICKER_SIZE / BLOCK_SIZE) * BLOCK_SIZE,
            ((bottom + 2) / BLOCK_SIZE + 1).coerceAtMost(STICKER_SIZE / BLOCK_SIZE) * BLOCK_SIZE
        )
    }

    /**
     * WhatsApp requires all stickers of a pack to be animated if one of them is. The only way to
     * have both in a pack is to turn still images into an animation without changes.
     */
    private fun encodeStillImage(input: File, edit: StickerEdit): ByteArray {
        val image = decodeStillImage(input)
        val sticker = StickerRenderer.render(image, edit)
        image.recycle()
        return AnimationEncoder(STILL_IMAGE_QUALITY).run {
            add(sticker, STICKER_AREA, MAX_DURATION)
            finish()
        }
    }

    private fun decodeStillImage(input: File): Bitmap =
        BitmapFactory.decodeFile(input.absolutePath)
            ?: throw IOException("Image could not be decoded")

    private companion object {
        const val STICKER_SIZE = StickerRenderer.STICKER_SIZE
        val STICKER_AREA = Rect(0, 0, STICKER_SIZE, STICKER_SIZE)
        const val MAX_FILE_SIZE = 500 * 1024L
        const val STILL_IMAGE_QUALITY = 20
        const val MAX_REDUCED_FRAME_DURATION = 400
        const val PARALLEL_IMAGES = 8
        const val PREVIEW_FRAME_DURATION = 250
        const val MIN_PREVIEW_FRAMES = 40
        const val MAX_PREVIEW_FRAMES = 120
        const val MAX_PREVIEW_SIZE = 384
        const val MAX_PREVIEW_PIXELS = 80 * MAX_PREVIEW_SIZE * MAX_PREVIEW_SIZE
        const val BLOCK_SIZE = 16

        // Tried one after another until the sticker is small enough
        val COMPRESSIONS = listOf(
            Compression(quality = 10),
            Compression(quality = 5),
            Compression(quality = 10, frameStep = 2),
            Compression(quality = 5, frameStep = 2),
            Compression(quality = 5, frameStep = 3),
            Compression(quality = 1, frameStep = 3),
            Compression(quality = 1, frameStep = 4),
            Compression(quality = 1, frameStep = 5),
            Compression(quality = 1, frameStep = 6),
            Compression(quality = 1, frameStep = 8),
            Compression(quality = 1, frameStep = 10),
            Compression(quality = 1, frameStep = 12),
            Compression(quality = 1, frameStep = 15),
            Compression(quality = 1, frameStep = 18)
        )
    }
}
