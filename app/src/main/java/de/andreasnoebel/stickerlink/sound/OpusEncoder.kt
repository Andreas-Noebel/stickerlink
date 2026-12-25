package de.andreasnoebel.stickerlink.sound

import java.io.IOException

/**
 * Compresses sounds with Opus. Android can only do this since version 10.
 *
 * All functions throw an [IOException] if they fail.
 */
object OpusEncoder {
    const val SAMPLE_RATE = 48_000
    private const val BITRATE = 48_000

    /** Returns the content of an `.opus` file with one channel. The [samples] go from -1 to 1. */
    fun encode(samples: FloatArray): ByteArray {
        if (samples.isEmpty()) throw IOException("Sound is empty")
        return OggOpusWriter.write(nativeEncode(samples, BITRATE), samples.size, nativeGetDelay())
    }

    /** Number of samples that the decoder has to skip at the start. */
    private external fun nativeGetDelay(): Int

    /** Returns packets with 20 ms each. */
    private external fun nativeEncode(samples: FloatArray, bitrate: Int): Array<ByteArray>

    init {
        System.loadLibrary("native_opus")
    }
}
