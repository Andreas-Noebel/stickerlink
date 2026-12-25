package de.andreasnoebel.stickerlink.sound

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reads the sound of all audio and video files that Android can play. */
object SoundDecoder {

    /** @property samples with one channel, from -1 to 1 */
    class Sound(val samples: FloatArray, val sampleRate: Int)

    private const val TIMEOUT_US = 10_000L

    /** Decoders leave out a part of the sound after the position was changed. */
    private const val RUN_UP_US = 200_000L

    // The constants of MediaFormat only exist since Android 11
    private const val KEY_DELAY = "encoder-delay"
    private const val KEY_PADDING = "encoder-padding"

    /** Encoders add far fewer samples than this. */
    private const val MAX_ADDED_SAMPLES = 10_000

    /** The usual number for AAC. */
    private const val AAC_DELAY = 1024

    /** Protects against codecs that never finish. */
    private const val MAX_IDLE_ROUNDS = 500

    /**
     * The duration of the sound in milliseconds.
     *
     * @throws IOException if there is no sound, or the file can't be read
     */
    fun duration(file: File): Long {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val format = extractor.getTrackFormat(extractor.findSound())
            if (!format.containsKey(MediaFormat.KEY_DURATION)) throw IOException("Unknown duration")
            val duration = format.getLong(MediaFormat.KEY_DURATION) / 1000
            return if (duration > 0) duration else throw IOException("Sound is empty")
        } finally {
            extractor.release()
        }
    }

    private fun MediaExtractor.findSound(): Int = (0 until trackCount)
        .firstOrNull { getTrackFormat(it).mimeType.startsWith("audio/") }
        ?: throw IOException("File has no sound")

    /**
     * Only reads the part between [startMs] and [endMs]. The result is shorter if the file ends
     * before.
     *
     * @throws IOException if there is no sound in this part, or it can't be read
     */
    fun decode(file: File, startMs: Long, endMs: Long): Sound {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val track = extractor.findSound()
            extractor.selectTrack(track)
            val seekUs = (startMs * 1000 - RUN_UP_US).coerceAtLeast(0)
            extractor.seekTo(seekUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val format = extractor.getTrackFormat(track)
            correctAddedSamples(format)
            val codec = MediaCodec.createDecoderByType(format.mimeType)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                return decode(extractor, codec, startMs * 1000, endMs * 1000)
            } finally {
                codec.release()
            }
        } catch (e: IllegalStateException) {
            // Also thrown by MediaCodec for damaged files
            throw IOException("Sound can't be decoded", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("Sound has an unknown format", e)
        } finally {
            extractor.release()
        }
    }

    /**
     * Decoders remove the samples that were added by the encoder. Android 9 reads a wrong number from
     * many MP4 files, so that about one second would be missing.
     */
    private fun correctAddedSamples(format: MediaFormat) {
        fun isWrong(key: String) =
            format.containsKey(key) && format.getInteger(key) !in 0..MAX_ADDED_SAMPLES
        if (isWrong(KEY_DELAY)) format.setInteger(KEY_DELAY, AAC_DELAY)
        if (isWrong(KEY_PADDING)) format.setInteger(KEY_PADDING, 0)
    }

    private fun decode(
        extractor: MediaExtractor, codec: MediaCodec, startUs: Long, endUs: Long
    ): Sound {
        val parts = mutableListOf<FloatArray>()
        val info = MediaCodec.BufferInfo()
        var format = codec.outputFormat
        var sampleRate = 0
        var inputEnded = false
        var idleRounds = 0
        while (idleRounds < MAX_IDLE_ROUNDS) {
            idleRounds++
            if (!inputEnded) {
                val index = codec.dequeueInputBuffer(TIMEOUT_US)
                if (index >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                    inputEnded = size < 0 || extractor.sampleTime > endUs
                    if (inputEnded) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    } else {
                        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                    idleRounds = 0
                }
            }
            val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = codec.outputFormat
            if (index < 0) continue
            idleRounds = 0
            if (info.size > 0) {
                // Can differ from the format of the file, for example for HE-AAC
                val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                if (sampleRate != 0 && rate != sampleRate) throw IOException("Sample rate changes")
                sampleRate = rate
                val samples = readMono(codec.getOutputBuffer(index)!!, info, format)
                val first = samplesUntil(startUs - info.presentationTimeUs, rate, samples.size)
                val last = samplesUntil(endUs - info.presentationTimeUs, rate, samples.size)
                if (first < last) parts += samples.copyOfRange(first, last)
            }
            codec.releaseOutputBuffer(index, false)
            val ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            if (ended || info.presentationTimeUs >= endUs) {
                if (parts.isEmpty()) throw IOException("There is no sound in this part")
                return Sound(join(parts), sampleRate)
            }
        }
        throw IOException("Decoder does not finish")
    }

    private fun samplesUntil(timeUs: Long, sampleRate: Int, max: Int): Int =
        (timeUs * sampleRate / 1_000_000).coerceIn(0, max.toLong()).toInt()

    private fun readMono(
        buffer: ByteBuffer, info: MediaCodec.BufferInfo, format: MediaFormat
    ): FloatArray {
        buffer.position(info.offset).limit(info.offset + info.size)
        buffer.order(ByteOrder.nativeOrder())
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
            format.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
        val (size, read) = when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> 2 to { buffer.short / 32768f }
            AudioFormat.ENCODING_PCM_FLOAT -> 4 to { buffer.float }
            AudioFormat.ENCODING_PCM_8BIT -> 1 to { ((buffer.get().toInt() and 0xFF) - 128) / 128f }
            else -> throw IOException("Unknown format of samples: $encoding")
        }
        return FloatArray(info.size / size / channels) {
            var sum = 0f
            repeat(channels) { sum += read() }
            sum / channels
        }
    }

    private fun join(parts: List<FloatArray>): FloatArray {
        val result = FloatArray(parts.sumOf { it.size })
        var position = 0
        for (part in parts) {
            part.copyInto(result, position)
            position += part.size
        }
        return result
    }

    private val MediaFormat.mimeType get() = getString(MediaFormat.KEY_MIME).orEmpty()
}
