package de.andreasnoebel.stickerlink

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ImageLoaderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "image_loader_test.png")

    @After
    fun deleteFile() {
        file.delete()
    }

    private fun write(color: Int, lastModified: Long) {
        val bitmap = createBitmap(8, 8).apply { eraseColor(color) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file.setLastModified(lastModified)
    }

    private fun loadedColor(): Int = runBlocking {
        val request = ImageRequest.Builder(context).data(file).allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request) as SuccessResult
        result.image.toBitmap().getPixel(4, 4)
    }

    /** This happens when the tray icon of a pack is changed. */
    @Test
    fun replacedFileIsLoadedAgain() {
        write(Color.RED, lastModified = 1_000_000)
        assertEquals(Color.RED, loadedColor())
        write(Color.BLUE, lastModified = 2_000_000)
        assertEquals(Color.BLUE, loadedColor())
    }
}
