package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.sound.SoundRange
import de.andreasnoebel.stickerlink.sound.SoundSource
import de.andreasnoebel.stickerlink.sound.StickerAudio
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundViewModel.SoundUiState
import de.andreasnoebel.stickerlink.ui.create.subscreens.SoundViewModel.Status
import de.andreasnoebel.stickerlink.whatsapp.StickerSound
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SoundViewModelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val viewModel = SoundViewModel(LocalStorageWrapper(instrumentation.targetContext))

    @Test
    fun chosenPartBecomesTheSound() {
        open { asset("stereo.mp3") }
        val state = await { it.status == Status.READY }
        assertEquals(2_000f, state.duration.toFloat(), 80f)
        assertEquals(SoundRange(0, state.duration), state.range)
        assertEquals(1f, state.peaks.max(), 0f)

        onMain { viewModel.setRange(500, state.duration) }
        onMain { viewModel.setRange(500, 1_500) }
        val sound = done()
        assertEquals(SoundRange(500, 1_500), sound.source!!.range)
        assertEquals(1_000f, StickerSound.durationMs(sound.file.readBytes())!!.toFloat(), 2f)
    }

    @Test
    fun unchangedSoundIsNotConvertedAgain() {
        val file = File(instrumentation.targetContext.cacheDir, "sound_test.mp3")
        file.writeBytes(asset("stereo.mp3").readBytes())
        val sound = StickerAudio(File("/finished"), SoundSource(file, SoundRange(300, 900)))
        onMain { viewModel.open(sound) }
        assertEquals(SoundRange(300, 900), await { it.status == Status.READY }.range)
        assertSame(sound, done())

        onMain { viewModel.setRange(400, 900) }
        assertTrue(done() != sound)
        file.delete()
    }

    @Test
    fun soundCanBePlayedAndStopped() {
        open { asset("mono.m4a") }
        await { it.status == Status.READY }
        onMain { viewModel.play() }
        await { (it.position ?: 0) > 100 }
        onMain { viewModel.stop() }
        assertNull(viewModel.uiState.value.position)

        onMain { viewModel.setRange(1_600, viewModel.uiState.value.range.end) }
        onMain { viewModel.play() }
        assertNotNull(await { it.position != null }.position)
        await { it.position == null }
    }

    @Test
    fun partMovesWithTheWindowOfLongSounds() {
        open { silence(seconds = 60) }
        val state = await { it.status == Status.READY }
        assertTrue(state.hasWindow)
        assertEquals(0L..20_000L, state.window)
        onMain { viewModel.setRange(1_000, 9_900) }
        onMain { viewModel.setRange(1_000, 5_000) }
        onMain { viewModel.moveWindow(30_000) }
        assertEquals(SoundRange(31_000, 35_000), viewModel.uiState.value.range)
        assertEquals(SoundViewModel.BARS, await { it.peaks.isNotEmpty() }.peaks.size)
        onMain { viewModel.moveWindow(100_000) }
        assertEquals(40_000L..60_000L, viewModel.uiState.value.window)
        assertEquals(SoundRange(41_000, 45_000), done().source!!.range)
    }

    @Test
    fun unusableFilesAreReportedAndCanBeReplaced() {
        for (input in listOf<() -> InputStream?>(
            { null }, { "text".byteInputStream() }, { asset("silent_video.mp4") },
            { throw SecurityException() }
        )) {
            open(input)
            await { it.status == Status.FAILED }
        }
        open { asset("mono.opus") }
        await { it.status == Status.READY }
    }

    private fun open(input: () -> InputStream?) = onMain { viewModel.open(input) }

    private fun onMain(action: () -> Unit) = instrumentation.runOnMainSync(action)

    private fun await(condition: (SoundUiState) -> Boolean) =
        runBlocking { withTimeout(10_000) { viewModel.uiState.first(condition) } }

    private fun done(): StickerAudio {
        val result = LinkedBlockingQueue<StickerAudio>()
        onMain { viewModel.onDone(result::add) }
        return result.poll(10, TimeUnit.SECONDS)!!
    }

    private fun asset(name: String) = instrumentation.context.assets.open("sounds/$name")

    private fun silence(seconds: Int): InputStream {
        val rate = 8_000
        val size = seconds * rate * 2
        val output = ByteArrayOutputStream()
        DataOutputStream(output).apply {
            fun number(value: Int) = writeInt(Integer.reverseBytes(value))
            writeBytes("RIFF"); number(36 + size); writeBytes("WAVEfmt "); number(16)
            number(1 or (1 shl 16)); number(rate); number(rate * 2); number(2 or (16 shl 16))
            writeBytes("data"); number(size); write(ByteArray(size))
        }
        return output.toByteArray().inputStream()
    }
}
