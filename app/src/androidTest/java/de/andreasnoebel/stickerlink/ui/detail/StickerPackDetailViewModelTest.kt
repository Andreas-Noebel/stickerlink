package de.andreasnoebel.stickerlink.ui.detail

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import de.andreasnoebel.stickerlink.whatsapp.Sticker
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StickerPackDetailViewModelTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val dao = database.stickerPackDao()
    private var added: Boolean? = null
    private val viewModel = StickerPackDetailViewModel(dao, LocalStorageWrapper(context)) { added }

    @After
    fun tearDown() = database.close()

    @Test
    fun packWithMissingFilesCanBeOpenedAndDeleted() = runBlocking {
        dao.insert(
            StickerPack(
                identifier = "missing_files_test",
                stickers = listOf(Sticker("image0.webp", listOf("⭐"), 1)),
                totalSize = 1
            )
        )

        viewModel.fetchPackFiles("missing_files_test")
        withTimeout(5_000) { viewModel.stickerPack.first { it != null } }

        val deleted = CompletableDeferred<Unit>()
        viewModel.deleteStickerPack(onSuccess = { deleted.complete(Unit) }, onError = {})
        withTimeout(5_000) { deleted.await() }
        assertEquals(0, dao.getAllStickerPacks().size)
    }

    @Test
    fun whatsAppStatusIsRefreshed() = runBlocking {
        for (status in listOf(true, false, null)) {
            added = status
            viewModel.checkWhatsAppStatus("id")
            withTimeout(5_000) { viewModel.addedToWhatsApp.first { it == status } }
        }
    }
}
