package de.andreasnoebel.stickerlink.ui.create.subscreens

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.sound.SoundConverter
import de.andreasnoebel.stickerlink.sound.SoundDecoder
import de.andreasnoebel.stickerlink.sound.SoundPlayer
import de.andreasnoebel.stickerlink.sound.SoundRange
import de.andreasnoebel.stickerlink.sound.SoundSource
import de.andreasnoebel.stickerlink.sound.StickerAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentLinkedQueue
import javax.inject.Inject
import kotlin.math.abs

/** Chooses the sound of one sticker. The result is only used once the user is done. */
@HiltViewModel
class SoundViewModel @Inject constructor(
    private val localStorageWrapper: LocalStorageWrapper
) : ViewModel() {

    enum class Status { EMPTY, LOADING, READY, FAILED }

    /**
     * All times are in milliseconds.
     *
     * @property window the part of a long sound that is shown
     * @property peaks how loud the sound is within the window, from 0 to 1
     * @property isConverting while the user has to wait for the finished sound
     * @property position of the playback within the original, null if nothing is played
     */
    data class SoundUiState(
        val status: Status = Status.EMPTY,
        val duration: Long = 0,
        val window: LongRange = 0L..0L,
        val peaks: List<Float> = emptyList(),
        val range: SoundRange = SoundRange(0, 0),
        val isConverting: Boolean = false,
        val position: Long? = null
    ) {
        val hasWindow get() = duration > WINDOW_MS
        val lastWindowStart get() = (duration - WINDOW_MS).coerceAtLeast(0)
    }

    private val _uiState = MutableStateFlow(SoundUiState())
    val uiState = _uiState.asStateFlow()

    private val player = SoundPlayer()
    private val temporaryFiles = ConcurrentLinkedQueue<File>()
    private var original: File? = null

    /** The last finished sound, so that it is not converted again after listening to it. */
    private var finished: Pair<SoundRange, StickerAudio>? = null
    private var loading: Job? = null
    private var loadingPeaks: Job? = null
    private var playing: Job? = null

    /** Starts with the current sound of a sticker. */
    fun open(sound: StickerAudio) = load {
        val source = sound.source
        val file = source?.original ?: sound.file
        val duration = SoundDecoder.duration(file)
        val range = source?.range ?: SoundRange.startOf(duration)
        Loaded(file, duration, range, range to sound)
    }

    /** Starts with a file that the user has chosen. */
    fun open(input: () -> InputStream?) = load {
        val stream = input() ?: throw IOException("File can't be opened")
        val file = localStorageWrapper.saveToTempFile(stream, MAX_FILE_SIZE)
        temporaryFiles += file
        val duration = SoundDecoder.duration(file)
        Loaded(file, duration, SoundRange.startOf(duration))
    }

    private class Loaded(
        val file: File, val duration: Long, val range: SoundRange,
        val finished: Pair<SoundRange, StickerAudio>? = null
    )

    private fun load(read: () -> Loaded) {
        stop()
        loading?.cancel()
        loadingPeaks?.cancel()
        _uiState.value = SoundUiState(Status.LOADING)
        loading = viewModelScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) { read() }
                val middle = (loaded.range.start + loaded.range.end) / 2
                val window = windowAt(middle - WINDOW_MS / 2, loaded.duration)
                val peaks = readPeaks(loaded.file, window)
                original = loaded.file
                finished = loaded.finished
                _uiState.value =
                    SoundUiState(Status.READY, loaded.duration, window, peaks, loaded.range)
            } catch (e: IOException) {
                fail(e)
            } catch (e: SecurityException) {
                fail(e) // The other app has withdrawn its permission
            }
        }
    }

    private fun fail(e: Exception) {
        Log.w(TAG, "Sound could not be read", e)
        original = null
        _uiState.value = SoundUiState(Status.FAILED)
    }

    private fun windowAt(start: Long, duration: Long): LongRange {
        val first = start.coerceIn(0, (duration - WINDOW_MS).coerceAtLeast(0))
        return first..(first + WINDOW_MS).coerceAtMost(duration)
    }

    private suspend fun readPeaks(file: File, window: LongRange) = withContext(Dispatchers.IO) {
        val sound = SoundDecoder.decode(file, window.first, window.last)
        val expected = (window.last - window.first) * sound.sampleRate / 1000
        // Files can end earlier than they claim
        val samples = maxOf(expected.toInt(), sound.samples.size, 1)
        val peaks = FloatArray(BARS)
        sound.samples.forEachIndexed { index, sample ->
            val bar = (index.toLong() * BARS / samples).toInt()
            peaks[bar] = maxOf(peaks[bar], abs(sample))
        }
        // Quiet sounds are made louder later, so they should not look empty
        val loudest = peaks.max().coerceAtLeast(0.01f)
        peaks.map { it / loudest }
    }

    /** Moves the ends of the used part. */
    fun setRange(start: Long, end: Long) {
        stop()
        _uiState.update { it.copy(range = it.range.withEnds(start, end, it.window)) }
    }

    /** Shows another part of a long sound. The used part moves with it. */
    fun moveWindow(start: Long) {
        stop()
        loadingPeaks?.cancel()
        _uiState.update {
            val window = windowAt(start, it.duration)
            val distance = window.first - it.window.first
            it.copy(
                window = window, peaks = emptyList(),
                range = SoundRange(it.range.start + distance, it.range.end + distance)
            )
        }
        val file = original ?: return
        loadingPeaks = viewModelScope.launch {
            // The slider reports many positions on its way
            delay(150)
            val window = _uiState.value.window
            try {
                val peaks = readPeaks(file, window)
                _uiState.update { it.copy(peaks = peaks) }
            } catch (e: IOException) {
                Log.w(TAG, "Part of the sound could not be read", e)
            }
        }
    }

    /** Plays the sound exactly like it will be in WhatsApp. */
    fun play() {
        stop()
        playing = viewModelScope.launch {
            val sound = finish() ?: return@launch
            val start = _uiState.value.range.start
            var isPlaying = true
            player.play(sound.file, onFinished = { isPlaying = false })
            while (isPlaying) {
                _uiState.update { it.copy(position = start + player.position) }
                delay(30)
            }
            _uiState.update { it.copy(position = null) }
        }
    }

    fun stop() {
        playing?.cancel()
        playing = null
        player.stop()
        _uiState.update { it.copy(position = null, isConverting = false) }
    }

    fun onDone(onFinished: (StickerAudio) -> Unit) {
        stop()
        playing = viewModelScope.launch { finish()?.let(onFinished) }
    }

    /** Returns null if it did not work. */
    private suspend fun finish(): StickerAudio? {
        val file = original ?: return null
        val range = _uiState.value.range
        finished?.takeIf { it.first == range }?.let { return it.second }
        _uiState.update { it.copy(isConverting = true) }
        return try {
            val sound = withContext(Dispatchers.IO) {
                val content = SoundConverter.convert(file, range.start, range.end)
                ensureActive()
                val output = localStorageWrapper.createEmptyTempFile()
                temporaryFiles += output
                output.writeBytes(content)
                StickerAudio(output, SoundSource(file, range))
            }
            finished = range to sound
            _uiState.update { it.copy(isConverting = false) }
            sound
        } catch (e: IOException) {
            fail(e)
            null
        }
    }

    override fun onCleared() {
        player.stop()
        // Sounds of saved packs have been copied
        temporaryFiles.forEach { it.delete() }
    }

    companion object {
        /** Longer sounds would be too small on the screen to choose a part of them. */
        const val WINDOW_MS = 20_000L
        const val BARS = 80
        private const val MAX_FILE_SIZE = 200 * 1024 * 1024L
        private const val TAG = "SoundViewModel"
    }
}
