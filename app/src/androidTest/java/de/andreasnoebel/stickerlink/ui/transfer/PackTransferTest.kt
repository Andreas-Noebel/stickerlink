package de.andreasnoebel.stickerlink.ui.transfer

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.PackArchive
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import de.andreasnoebel.stickerlink.ui.transfer.PackTransferViewModel.Error
import de.andreasnoebel.stickerlink.ui.transfer.PackTransferViewModel.State
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PackTransferTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val viewModel = PackTransferViewModel(
        context.applicationContext as Application,
        PackArchive(LocalStorageWrapper(context), database.stickerPackDao())
    )

    @After
    fun tearDown() = database.close()

    @Test
    fun wrongFileIsExplained() {
        val file = File.createTempFile("transfer", null, context.cacheDir)
        try {
            compose.setContent { rememberPackTransfer(viewModel) }
            viewModel.import(file.toUri())
            compose.waitUntil(5_000) { viewModel.state.value is State.Failed }
            compose.onNodeWithText("contains no sticker packs", substring = true).assertIsDisplayed()
            compose.onNodeWithText("OK").performClick()
            compose.waitForIdle()
            assertEquals(State.Idle, viewModel.state.value)
        } finally {
            file.delete()
        }
    }

    @Test
    fun existingFileIsKeptIfNothingCanBeSaved() {
        val file = File.createTempFile("transfer", null, context.cacheDir)
        try {
            file.writeText("before")
            viewModel.save(null, file.toUri())
            compose.waitUntil(5_000) { viewModel.state.value is State.Failed }
            assertEquals(State.Failed(Error.NO_PACKS), viewModel.state.value)
            assertEquals("before", file.readText())
        } finally {
            file.delete()
        }
    }

    @Test
    fun fileNamesAreUsable() {
        assertEquals("Cats _ Dogs.zip", PackTransferViewModel.fileName("Cats / Dogs"))
        assertEquals("StickerLink.zip", PackTransferViewModel.fileName(".."))
        assertEquals("🐸.zip", PackTransferViewModel.fileName("🐸"))
    }

    @Test
    fun onlyZipFilesOfOtherAppsAreOpened() {
        val file = "content://other/file".toUri()
        fun open(uri: Uri, type: String) =
            packFileFrom(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type))

        assertEquals(file, open(file, "application/zip"))
        assertNull(open(file, "image/png"))
        assertNull(open(File(context.filesDir, "private").toUri(), "application/zip"))
        val shared = Intent(Intent.ACTION_SEND).setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, file)
        assertEquals(file, packFileFrom(shared))
    }
}
