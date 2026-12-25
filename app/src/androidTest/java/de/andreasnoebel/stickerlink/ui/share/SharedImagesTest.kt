package de.andreasnoebel.stickerlink.ui.share

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedImagesTest {

    private val first = Uri.parse("content://images/1")
    private val second = Uri.parse("content://images/2")

    private fun send(type: String) = Intent(Intent.ACTION_SEND).setType(type)

    @Test
    fun normalStartSharesNothing() = assertNull(SharedImages.from(Intent(Intent.ACTION_MAIN)))

    @Test
    fun imageIsPreferredToItsText() = assertEquals(
        SharedImages(listOf(first)),
        SharedImages.from(
            send("image/png").putExtra(Intent.EXTRA_STREAM, first)
                .putExtra(Intent.EXTRA_TEXT, "https://example.com/app")
        )
    )

    @Test
    fun severalImagesKeepTheirOrder() = assertEquals(
        SharedImages(listOf(second, first)),
        SharedImages.from(
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(second, first, second))
        )
    )

    @Test
    fun linkIsTakenFromTheText() = assertEquals(
        SharedImages(link = "https://example.com/a.gif"),
        SharedImages.from(
            send("text/plain").putExtra(Intent.EXTRA_TEXT, "Cat https://example.com/a.gif")
        )
    )

    @Test
    fun privateFilesAreIgnored() = assertTrue(
        SharedImages.from(
            send("image/png")
                .putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///data/data/app/files/x.png"))
        )!!.isEmpty
    )

    @Test
    fun incompleteIntentsAreAccepted() {
        assertTrue(SharedImages.from(send("text/plain"))!!.isEmpty)
        assertTrue(SharedImages.from(send("image/*").putExtra(Intent.EXTRA_STREAM, "text"))!!.isEmpty)
        assertTrue(SharedImages.from(Intent(Intent.ACTION_SEND_MULTIPLE))!!.isEmpty)
    }

    @Test
    fun appIsOfferedForImagesAndTextOnly() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun isOffered(intent: Intent) =
            context.packageManager.queryIntentActivities(intent.setPackage(context.packageName), 0).size
        assertEquals(1, isOffered(send("image/gif")))
        assertEquals(1, isOffered(send("text/plain")))
        assertEquals(1, isOffered(Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/webp")))
        assertEquals(0, isOffered(send("video/mp4")))
    }
}
