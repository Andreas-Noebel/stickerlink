package de.andreasnoebel.stickerlink.sound

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Changes sounds with one channel. The samples go from -1 to 1. */
object SoundProcessing {

    /** The same as the sounds in the example of WhatsApp. */
    private const val TARGET_LOUDNESS = -16.0

    /** Compressing can make the loudest parts a bit louder, so there has to be some space left. */
    private val MAX_PEAK = decibelsToFactor(-1.5)

    /** Otherwise the noise of very quiet recordings would become loud. */
    private val MAX_GAIN = decibelsToFactor(30.0)

    private const val SILENCE = -70.0

    /** Changes the sample rate without adding tones that were not there before. */
    fun resample(samples: FloatArray, from: Int, to: Int): FloatArray {
        if (from == to || samples.isEmpty()) return samples
        val ratio = to.toDouble() / from
        // Tones that the lower sample rate can't contain are removed
        val cutoff = min(1.0, ratio) * 0.95
        val radius = ceil(16 / cutoff).toInt()
        // The new samples are only at a few different places between the old ones
        val divisor = greatestCommonDivisor(from, to)
        val step = from / divisor
        val places = to / divisor
        val weights = arrayOfNulls<FloatArray>(places)
        return FloatArray((samples.size.toLong() * to / from).toInt().coerceAtLeast(1)) { index ->
            val position = index.toLong() * step
            val place = (position % places).toInt()
            val start = (position / places).toInt() - radius + 1
            val factors = weights[place] ?: resampleWeights(place.toDouble() / places, cutoff, radius)
                .also { weights[place] = it }
            var sum = 0f
            for (i in max(0, -start) until min(factors.size, samples.size - start)) {
                sum += samples[start + i] * factors[i]
            }
            sum
        }
    }

    /** @param offset position after the sample in the middle, less than 1 */
    private fun resampleWeights(offset: Double, cutoff: Double, radius: Int): FloatArray {
        val weights = DoubleArray(2 * radius) {
            val distance = it - radius + 1 - offset
            sinc(distance * cutoff) * (0.5 + 0.5 * cos(PI * distance / radius))
        }
        val sum = weights.sum()
        return FloatArray(weights.size) { (weights[it] / sum).toFloat() }
    }

    private tailrec fun greatestCommonDivisor(a: Int, b: Int): Int =
        if (b == 0) a else greatestCommonDivisor(b, a % b)

    private fun sinc(x: Double) = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)

    /** Gives all sounds a similar volume. [samples] have the sample rate of [OpusEncoder]. */
    fun normalize(samples: FloatArray): FloatArray {
        val loudness = loudness(samples)
        val peak = samples.maxOfOrNull { abs(it) } ?: 0f
        if (loudness <= SILENCE || peak == 0f) return samples
        val gain = minOf(decibelsToFactor(TARGET_LOUDNESS - loudness), MAX_PEAK / peak, MAX_GAIN)
        return FloatArray(samples.size) { (samples[it] * gain).toFloat() }
    }

    /**
     * How loud the sound seems to people, in LUFS (ITU-R BS.1770). Sounds that are shorter than the
     * blocks of the standard are measured as a whole.
     */
    fun loudness(samples: FloatArray): Double {
        if (samples.isEmpty()) return SILENCE
        val filtered = highPass(highShelf(samples))
        val block = min(BLOCK_SIZE, filtered.size)
        val powers = (0..filtered.size - block step BLOCK_SIZE / 4).map { start ->
            var sum = 0.0
            for (i in start until start + block) sum += filtered[i] * filtered[i]
            sum / block
        }
        // Pauses are left out
        val audible = powers.filter { powerToLoudness(it) > SILENCE }
        if (audible.isEmpty()) return SILENCE
        val limit = powerToLoudness(audible.average()) - 10
        return powerToLoudness(audible.filter { powerToLoudness(it) > limit }.average())
    }

    /** Removes clicks at places where the sound was cut. */
    fun fadeEdges(samples: FloatArray): FloatArray {
        val length = min(FADE_SIZE, samples.size / 2)
        return FloatArray(samples.size) {
            val distance = min(it, samples.lastIndex - it)
            if (distance < length) samples[it] * distance / length else samples[it]
        }
    }

    private const val BLOCK_SIZE = OpusEncoder.SAMPLE_RATE * 4 / 10
    private const val FADE_SIZE = OpusEncoder.SAMPLE_RATE / 200

    private fun powerToLoudness(power: Double) = -0.691 + 10 * log10(max(power, 1e-12))

    private fun decibelsToFactor(decibels: Double) = 10.0.pow(decibels / 20)

    // The numbers are given by the standard for 48,000 samples per second
    private fun highShelf(samples: FloatArray) = filter(
        DoubleArray(samples.size) { samples[it].toDouble() },
        1.53512485958697, -2.69169618940638, 1.19839281085285,
        -1.69065929318241, 0.73248077421585
    )

    private fun highPass(samples: DoubleArray) =
        filter(samples, 1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621)

    private fun filter(
        input: DoubleArray, b0: Double, b1: Double, b2: Double, a1: Double, a2: Double
    ): DoubleArray {
        val output = DoubleArray(input.size)
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        for (i in input.indices) {
            val y = b0 * input[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = input[i]
            y2 = y1
            y1 = y
            output[i] = y
        }
        return output
    }
}
