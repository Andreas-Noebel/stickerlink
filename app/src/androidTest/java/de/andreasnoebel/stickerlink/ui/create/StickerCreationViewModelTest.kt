package de.andreasnoebel.stickerlink.ui.create

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.libwebp.GifDecoder
import de.andreasnoebel.stickerlink.libwebp.ImageFrame
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.TestGif
import de.andreasnoebel.stickerlink.libwebp.WebPConverter
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.StickerPackManager
import de.andreasnoebel.stickerlink.persistence.UserPreferencesRepository
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import de.andreasnoebel.stickerlink.sound.SoundRange
import de.andreasnoebel.stickerlink.sound.SoundSource
import de.andreasnoebel.stickerlink.sound.StickerAudio
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.ImportError
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel.ImportSource
import de.andreasnoebel.stickerlink.whatsapp.Sticker
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StickerCreationViewModelTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val storage = LocalStorageWrapper(context)
    private val converter = FakeConverter()
    private val packDir = File(context.filesDir, "stickers_asset/$PACK_ID")
    private val originalsDir = File(context.noBackupFilesDir, "sticker_originals/$PACK_ID")
    private val preferences = UserPreferencesRepository(context)
    private val previousLook = runBlocking { preferences.getDefaultLook.first() }
    private val viewModel = newViewModel()

    private fun newViewModel() = StickerCreationViewModel(
        storage,
        preferences,
        converter,
        StickerPackManager(storage, database, context)
    )

    @Before
    fun setUp() {
        saveDefaultLook(StickerEdit())
        runBlocking {
            database.stickerPackDao().insert(
                StickerPack(
                    identifier = PACK_ID,
                    name = "Pack",
                    publisher = "Pack author",
                    stickers = List(3) { Sticker("image$it.webp", listOf("⭐"), 1) },
                    totalSize = 3
                )
            )
        }
        packDir.mkdirs()
        repeat(3) { File(packDir, "image$it.webp").writeBytes(image().readBytes()) }
        File(packDir, "tray_icon.png").writeBytes(image().readBytes())
    }

    @After
    fun tearDown() {
        saveDefaultLook(previousLook)
        packDir.deleteRecursively()
        originalsDir.deleteRecursively()
        database.close()
    }

    @Test
    fun repeatedStartEditModeKeepsUnsavedChanges() = runBlocking {
        viewModel.startEditMode(PACK_ID)
        val loaded = withTimeout(5_000) { viewModel.uiState.first { it.inEditMode } }
        assertEquals(3, loaded.stickers.size)

        viewModel.removeSticker(loaded.stickers.first())
        viewModel.onStickerPackNameChanged("Renamed")
        viewModel.startEditMode(PACK_ID)
        Thread.sleep(500)

        val state = viewModel.uiState.value
        assertEquals(2, state.stickers.size)
        assertEquals("Renamed", state.stickerPackName)
        assertTrue(state.editModeDirtyFlag)
        assertEquals("Pack author", state.metadata.publisher)
    }

    @Test
    fun invalidUrlIsReported() {
        assertEquals(setOf(ImportError.FAILED), importErrors({ URL("abc").openStream() }))
    }

    @Test
    fun unreadableSourceIsReported() {
        assertEquals(setOf(ImportError.FAILED), importErrors({ null }))
        assertEquals(setOf(ImportError.FAILED), importErrors({ "no image".byteInputStream() }))
    }

    @Test
    fun incompleteImageIsReported() {
        val incomplete = image().readBytes().copyOf(60)
        assertEquals(setOf(ImportError.FAILED), importErrors({ incomplete.inputStream() }))
        assertTrue(viewModel.uiState.value.stickers.isEmpty())
    }

    @Test
    fun rotationOfPhotoIsApplied() {
        val photo = File(context.cacheDir, "rotated_test.jpg")
        photo.outputStream().use {
            Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
                .compress(Bitmap.CompressFormat.JPEG, 100, it)
        }
        ExifInterface(photo.path).apply {
            setAttribute(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString()
            )
            saveAttributes()
        }
        viewModel.importSticker(listOf(source { photo.inputStream() }))
        val sticker = awaitState { it.stickers.size == 1 }.stickers.first()
        photo.delete()

        // The fake converter keeps the size, so the sides are swapped if the photo was rotated
        val image = BitmapFactory.decodeFile(sticker.path)
        assertEquals(20 to 40, image.width to image.height)
    }

    private fun saveDefaultLook(look: StickerEdit) =
        runBlocking { preferences.saveDefaultLook(look) }

    @Test
    fun newStickersGetTheDefaultLook() {
        val look = StickerEdit(padding = 20, borderWidth = 8, borderColor = 0xFF43A047.toInt())
        saveDefaultLook(look)
        val stickers = importStickers(2)
        assertEquals(listOf(look, look), stickers.map { viewModel.getEdit(it) })
        assertEquals(listOf(look, look), converter.conversions.map { it.second })
    }

    @Test
    fun colorWithoutBorderIsNotAnEdit() {
        saveDefaultLook(StickerEdit(borderColor = 0xFF000000.toInt()))
        assertEquals(StickerEdit(), viewModel.getEdit(importStickers(1).single()))
    }

    @Test
    fun stickerIsAddedWithoutTheDefaultLookIfItWouldBeTooLarge() {
        converter.tooLargeWithBorder = true
        saveDefaultLook(StickerEdit(borderWidth = 8))
        assertEquals(StickerEdit(), viewModel.getEdit(importStickers(1).single()))
    }

    @Test
    fun tooLargeStickerIsReported() {
        converter.tooLarge = true
        assertEquals(setOf(ImportError.TOO_LARGE), importErrors({ image() }))
    }

    @Test
    fun failedImportDoesNotStopRemainingImports() {
        assertEquals(
            setOf(ImportError.FAILED),
            importErrors({ URL("abc").openStream() }, { image() })
        )
        assertEquals(1, viewModel.uiState.value.stickers.size)
    }

    @Test
    fun createReportsIdentifierOfSavedPack() = runBlocking {
        viewModel.importSticker(List(3) { source { image() } })
        val stickers = withTimeout(5_000) { viewModel.uiState.first { it.stickers.size == 3 } }.stickers
        viewModel.setTrayIcon(stickers.first())
        viewModel.onStickerPackNameChanged("New pack")
        withTimeout(5_000) { viewModel.uiState.first { it.stickerTrayIcon != null } }

        val created = CompletableDeferred<String>()
        viewModel.onCreateStickerPack { created.complete(it) }

        val pack = database.stickerPackDao().getStickerPack(withTimeout(5_000) { created.await() })
        assertEquals("New pack", pack.name)
        assertEquals(3, pack.stickers.size)
        storage.deleteStickerPack(pack)
    }

    @Test
    fun trayIconFollowsFirstStickerUntilOneIsChosen() {
        val (first, second, third) = importStickers(3)
        val defaultIcon = awaitState { it.stickerTrayIcon != null }.stickerTrayIcon

        viewModel.removeSticker(first)
        val nextIcon = awaitState { it.stickerTrayIcon != defaultIcon }.stickerTrayIcon
        assertNotNull(nextIcon)

        viewModel.setTrayIcon(third)
        val chosenIcon = awaitState { it.trayIconChosen }.stickerTrayIcon
        viewModel.removeSticker(second)
        Thread.sleep(300)
        assertEquals(chosenIcon, viewModel.uiState.value.stickerTrayIcon)
    }

    @Test
    fun removedStickerCanBeRestoredAtItsPosition() {
        val stickers = importStickers(3)

        viewModel.removeSticker(stickers[1])
        assertEquals(listOf(stickers[0], stickers[2]), viewModel.uiState.value.stickers)

        viewModel.restoreSticker(stickers[1], 1)
        assertEquals(stickers, viewModel.uiState.value.stickers)
        assertTrue(stickers[1].exists())
    }

    @Test
    fun importStopsAtMaximum() {
        val sources = Array(32) { { image() } }
        assertEquals(setOf(ImportError.TOO_MANY), importErrors(*sources))
        assertEquals(2, viewModel.uiState.value.importResult?.rejected?.size)
        assertEquals(30, viewModel.uiState.value.stickers.size)
    }

    @Test
    fun newPackNeedsThreeStickersAndHasASuggestedName() {
        awaitState { it.suggestedName == "My stickers" }
        importStickers(2)
        assertFalse(awaitState { it.stickerTrayIcon != null }.canSave)
        importStickers(1)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun suggestedNameIsSavedAndNotSuggestedAgain() = runBlocking {
        awaitState { it.suggestedName.isNotEmpty() }
        importStickers(3)
        awaitState { it.canSave }
        val created = CompletableDeferred<String>()
        viewModel.onCreateStickerPack { created.complete(it) }
        val pack = database.stickerPackDao().getStickerPack(withTimeout(5_000) { created.await() })
        storage.deleteStickerPack(pack)

        assertEquals("My stickers", pack.name)
        assertEquals("My stickers 2", StickerPackManager(storage, database, context).suggestName())
    }

    @Test
    fun editedPackNeedsAName() {
        viewModel.startEditMode(PACK_ID)
        awaitState { it.inEditMode }
        viewModel.onStickerPackNameChanged("New")
        assertTrue(viewModel.uiState.value.canSave)
        viewModel.onStickerPackNameChanged(" ")
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun imagesAreImportedInTheBackground() {
        val download = CountDownLatch(1)
        viewModel.importSticker(
            listOf(
                source { image() },
                source { download.await(5, TimeUnit.SECONDS); image() },
                source { image() }
            )
        )
        // The first sticker can already be used, but the pack can't be saved yet
        val state = awaitState { it.stickers.size == 1 }
        assertEquals(2, state.pendingImports.size)
        assertEquals(27, state.freeSlots)
        importMore()
        assertFalse(viewModel.uiState.value.canSave)

        download.countDown()
        assertEquals(4, awaitState { it.pendingImports.isEmpty() }.stickers.size)
        awaitState { it.canSave }
    }

    private fun importMore() = viewModel.importSticker(listOf(source { image() }))

    @Test
    fun pendingImportsCanBeCancelled() {
        val download = CountDownLatch(1)
        var opened = false
        viewModel.importSticker(
            listOf(
                source { download.await(5, TimeUnit.SECONDS); image() },
                source { opened = true; image() },
                source { image() }
            )
        )
        val pending = viewModel.uiState.value.pendingImports
        viewModel.cancelImport(pending[0])
        viewModel.cancelImport(pending[1])
        download.countDown()

        val state = awaitState { it.importResult != null }
        assertEquals(1, state.stickers.size)
        assertEquals(1, state.importResult?.added)
        assertFalse(state.importResult!!.isNoteworthy)
        assertFalse(opened)
    }

    @Test
    fun resultsOfSeveralImportsAreCombined() {
        viewModel.importSticker(listOf(ImportSource("a") { null }))
        viewModel.importSticker(listOf(ImportSource("b") { null }))
        val result = awaitState { it.importResult?.rejected?.size == 2 }.importResult!!
        assertEquals(setOf("a", "b"), result.rejected.map { it.preview }.toSet())
    }

    @Test
    fun newOrderIsSaved() = runBlocking {
        viewModel.startEditMode(PACK_ID)
        val (first, second, third) = awaitState { it.inEditMode }.stickers
        viewModel.moveSticker(third, first)
        assertEquals(listOf(third, first, second), viewModel.uiState.value.stickers)
        viewModel.moveSticker(third, second)
        assertEquals(listOf(first, second, third), viewModel.uiState.value.stickers)
        viewModel.moveSticker(first, second)

        val added = importStickers(1).last()
        viewModel.moveSticker(added, second)
        val saved = CompletableDeferred<Unit>()
        viewModel.onUpdateStickerPack { saved.complete(Unit) }
        withTimeout(5_000) { saved.await() }

        val names = database.stickerPackDao().getStickerPack(PACK_ID).stickers
            .map { it.imageFileName }
        assertEquals(4, names.size)
        assertEquals(listOf("image1.webp", "image0.webp", "image2.webp"), names.drop(1))
        assertTrue(names.all { File(packDir, it).length() > 0 })
    }

    @Test
    fun editedPackIsNotSavedWithTooFewStickers() {
        viewModel.startEditMode(PACK_ID)
        val loaded = awaitState { it.inEditMode }
        assertFalse(loaded.canSave)

        viewModel.removeSticker(loaded.stickers.first())
        viewModel.onUpdateStickerPack { fail("Pack with 2 stickers was saved") }
        Thread.sleep(300)
        assertEquals(3, runBlocking { database.stickerPackDao().getStickerPack(PACK_ID) }.stickers.size)
    }

    @Test
    fun packWithMissingFilesCanBeRepaired() = runBlocking {
        File(packDir, "image0.webp").delete()
        File(packDir, "tray_icon.png").delete()
        viewModel.startEditMode(PACK_ID)
        assertEquals(2, awaitState { it.stickerTrayIcon != null }.stickers.size)

        viewModel.importSticker(listOf(source { image() }))
        awaitState { it.stickers.size == 3 }
        val saved = CompletableDeferred<Unit>()
        viewModel.onUpdateStickerPack { saved.complete(Unit) }
        withTimeout(5_000) { saved.await() }

        val pack = database.stickerPackDao().getStickerPack(PACK_ID)
        assertEquals(3, storage.getStickerImageFiles(pack)?.size)
        assertNotNull(storage.getTrayIconFile(pack))
    }

    @Test
    fun editedStickerReplacesTheOldOneAndIsMadeFromTheOriginal() {
        val stickers = importStickers(3)
        val originalSize = converter.conversions.first().first
        val edit = StickerEdit(padding = 16)
        converter.whileWaiting {
            viewModel.editSticker(stickers[1], edit)
            assertFalse(viewModel.uiState.value.canSave)
        }
        val edited = awaitState { it.processedStickers.isEmpty() }.stickers
        assertEquals(listOf(stickers[0], stickers[2]), listOf(edited[0], edited[2]))
        assertNotEquals(stickers[1], edited[1])
        assertEquals(edit, viewModel.getEdit(edited[1]))

        // Neither the first nor the second change uses the finished sticker
        viewModel.editSticker(edited[1], StickerEdit(zoom = 2f))
        awaitState { it.processedStickers.isEmpty() }
        assertEquals(
            listOf(originalSize to edit, originalSize to StickerEdit(zoom = 2f)),
            converter.conversions.drop(3)
        )
    }

    @Test
    fun paddingAndBorderCanBeUsedForAllStickers() {
        val stickers = importStickers(3)
        viewModel.editSticker(stickers[0], StickerEdit(zoom = 2f))
        val first = awaitState { it.processedStickers.isEmpty() }.stickers[0]
        converter.whileWaiting {
            viewModel.editSticker(
                stickers[1], StickerEdit(zoom = 3f, borderWidth = 8), frameForAll = true
            )
            assertEquals(3, viewModel.uiState.value.processedStickers.size)
        }
        val edits = awaitState { it.processedStickers.isEmpty() }.stickers.map(viewModel::getEdit)
        assertEquals(
            listOf(
                StickerEdit(zoom = 2f, borderWidth = 8),
                StickerEdit(zoom = 3f, borderWidth = 8),
                StickerEdit(borderWidth = 8)
            ), edits
        )
        assertFalse(first in viewModel.uiState.value.stickers)
    }

    @Test
    fun stickerIsKeptIfItCanNotBeEdited() {
        val stickers = importStickers(1)
        converter.tooLarge = true
        viewModel.editSticker(stickers[0], StickerEdit(borderWidth = 8))
        val state = awaitState { it.failedEdits == 1 }
        assertEquals(stickers, state.stickers)
        assertEquals(StickerEdit(), viewModel.getEdit(stickers[0]))
        viewModel.onFailedEditsShown()
        assertEquals(0, viewModel.uiState.value.failedEdits)
    }

    @Test
    fun savedStickersCanBeEditedAgain() = runBlocking {
        // The pack comes from an older version, which did not keep the originals
        viewModel.startEditMode(PACK_ID)
        val oldStickers = awaitState { it.inEditMode }.stickers
        val oldSize = oldStickers[0].readBytes().size
        importStickers(1)
        val edit = StickerEdit(padding = 16, borderWidth = 4)
        viewModel.editSticker(oldStickers[0], edit)
        awaitState { it.processedStickers.isEmpty() }
        val saved = CompletableDeferred<Unit>()
        viewModel.onUpdateStickerPack { saved.complete(Unit) }
        withTimeout(5_000) { saved.await() }
        assertFalse(oldStickers[0].exists())
        // Image and settings of the edited and the added sticker
        assertEquals(4, originalsDir.list()?.size)

        val reopened = newViewModel()
        reopened.startEditMode(PACK_ID)
        val loaded = withTimeout(5_000) { reopened.uiState.first { it.inEditMode } }.stickers
        assertEquals(4, loaded.size)
        assertEquals(edit, reopened.getEdit(loaded[0]))
        converter.conversions.clear()
        reopened.editSticker(loaded[0], StickerEdit())
        withTimeout(5_000) { reopened.uiState.first { it.processedStickers.isEmpty() } }
        assertEquals(listOf(oldSize to StickerEdit()), converter.conversions)

        // Originals disappear together with their stickers
        reopened.removeSticker(loaded[3])
        val savedAgain = CompletableDeferred<Unit>()
        reopened.onUpdateStickerPack { savedAgain.complete(Unit) }
        withTimeout(5_000) { savedAgain.await() }
        assertEquals(2, originalsDir.list()?.size)
        storage.deleteStickerPack(database.stickerPackDao().getStickerPack(PACK_ID))
        assertFalse(originalsDir.exists())
    }

    @Test
    fun sharedImagesAreAddedOnceAndAfterTheStickersOfThePack() {
        viewModel.startEditMode(PACK_ID)
        val shared = listOf(source { image() })
        viewModel.importShared(shared)
        viewModel.importShared(shared)
        val state = awaitState { it.stickers.size >= 4 && it.pendingImports.isEmpty() }
        assertEquals(4, state.stickers.size)
        assertEquals(listOf("image0.webp", "image1.webp", "image2.webp"), state.stickers.take(3).map { it.name })
        assertTrue(state.canSave)
    }

    @Test
    fun sharedImagesCanStartANewPack() {
        viewModel.importShared(listOf(source { image() }, source { image() }))
        assertEquals(2, awaitState { it.stickers.size == 2 }.stickers.size)
    }

    @Test
    fun changesFromASecondWindowAreKept() = runBlocking {
        viewModel.startEditMode(PACK_ID)
        val stickers = awaitState { it.inEditMode }.stickers
        // Another image is shared while this editor has unsaved changes
        val second = newViewModel()
        second.startEditMode(PACK_ID)
        second.importShared(listOf(source { image() }))
        withTimeout(5_000) { second.uiState.first { it.stickers.size == 4 && it.canSave } }
        val savedSecond = CompletableDeferred<String>()
        second.onUpdateStickerPack { savedSecond.complete(it) }
        assertEquals(PACK_ID, withTimeout(5_000) { savedSecond.await() })
        val added = database.stickerPackDao().getStickerPack(PACK_ID).stickers.last().imageFileName

        viewModel.moveSticker(stickers[0], stickers[2])
        val saved = CompletableDeferred<String>()
        viewModel.onUpdateStickerPack { saved.complete(it) }
        withTimeout(5_000) { saved.await() }
        val names = database.stickerPackDao().getStickerPack(PACK_ID).stickers.map { it.imageFileName }
        assertEquals(listOf("image1.webp", "image2.webp", "image0.webp", added), names)
        assertTrue(File(packDir, added).exists())
    }

    private fun savedEmojis(): List<List<String>> = runBlocking {
        val saved = CompletableDeferred<String>()
        viewModel.onUpdateStickerPack { saved.complete(it) }
        withTimeout(5_000) { saved.await() }
        database.stickerPackDao().getStickerPack(PACK_ID).stickers.map { it.emoji }
    }

    @Test
    fun emojisStayWithTheirSticker() {
        viewModel.startEditMode(PACK_ID)
        val stickers = awaitState { it.inEditMode }.stickers
        assertEquals(listOf("⭐"), viewModel.uiState.value.emojis[stickers[0]])
        val added = importStickers(2).takeLast(2)
        viewModel.setEmojis(stickers[0], listOf("😀", "🐱"))
        viewModel.setEmojis(added[0], listOf("🐶"))
        // The files of edited stickers are replaced
        viewModel.editSticker(stickers[0], StickerEdit(padding = 16))
        viewModel.editSticker(added[0], StickerEdit(padding = 16))
        val edited = awaitState { it.processedStickers.isEmpty() }.stickers
        viewModel.moveSticker(edited[0], edited[2])
        assertEquals(
            listOf(listOf("⭐"), listOf("⭐"), listOf("😀", "🐱"), listOf("🐶"), emptyList()),
            savedEmojis()
        )
    }

    @Test
    fun emojisCanBeUsedForAllStickers() {
        viewModel.startEditMode(PACK_ID)
        val stickers = awaitState { it.inEditMode }.stickers
        assertFalse(viewModel.uiState.value.canSave)
        viewModel.setEmojis(stickers[1], listOf("🐱"), forAll = true)
        assertEquals(List(3) { listOf("🐱") }, savedEmojis())
    }

    @Test
    fun emojisOfANewPackAreSaved() = runBlocking {
        val stickers = importStickers(3)
        viewModel.setEmojis(stickers[1], listOf("🐱"))
        awaitState { it.canSave }
        val created = CompletableDeferred<String>()
        viewModel.onCreateStickerPack { created.complete(it) }
        val id = withTimeout(5_000) { created.await() }
        val pack = database.stickerPackDao().getStickerPack(id)
        storage.deleteStickerPack(pack)
        assertEquals(listOf(emptyList(), listOf("🐱"), emptyList()), pack.stickers.map { it.emoji })
    }

    private fun sound(content: String, original: String? = null): StickerAudio {
        fun file(text: String) = storage.saveToTempFile(text.byteInputStream())
        return StickerAudio(
            file(content), original?.let { SoundSource(file(it), SoundRange(100, 900)) }
        )
    }

    private fun save(viewModel: StickerCreationViewModel): List<Sticker> = runBlocking {
        val saved = CompletableDeferred<String>()
        viewModel.onUpdateStickerPack { saved.complete(it) }
        withTimeout(5_000) { saved.await() }
        database.stickerPackDao().getStickerPack(PACK_ID).stickers
    }

    private fun savedSounds() = packDir.listFiles()!!.filter { it.extension == "opus" }

    @Test
    fun soundsStayWithTheirStickerAndCanBeChangedLater() {
        viewModel.startEditMode(PACK_ID)
        val stickers = awaitState { it.inEditMode }.stickers
        val added = importStickers(1).last()
        viewModel.setSound(stickers[0], sound("first", original = "original"))
        viewModel.setSound(added, sound("second"))
        viewModel.editSticker(stickers[0], StickerEdit(padding = 16))
        val edited = awaitState { it.processedStickers.isEmpty() }.stickers
        viewModel.moveSticker(edited[0], edited[2])
        val names = save(viewModel).map { it.soundFileName }
        assertEquals(listOf(false, false, true, true), names.map { it != null })
        assertEquals("first", File(packDir, names[2]!!).readText())
        assertEquals("second", File(packDir, names[3]!!).readText())

        // Only the image of the third sticker is changed, and the sound of the last one is removed
        val second = newViewModel()
        second.startEditMode(PACK_ID)
        val state = runBlocking { withTimeout(5_000) { second.uiState.first { it.inEditMode } } }
        val source = state.sounds.getValue(state.stickers[2]).source!!
        assertEquals("original", source.original.readText())
        assertEquals(SoundRange(100, 900), source.range)
        assertNull(state.sounds.getValue(state.stickers[3]).source)
        second.editSticker(state.stickers[2], StickerEdit(padding = 8))
        second.setSound(state.stickers[3], null)
        runBlocking { withTimeout(5_000) { second.uiState.first { it.canSave } } }
        assertEquals(listOf(null, null, names[2], null), save(second).map { it.soundFileName })
        assertEquals(listOf(names[2]), savedSounds().map { it.name })
        assertNotNull(storage.getSoundSource(PACK_ID, names[2]!!))
    }

    @Test
    fun replacedSoundsAndSoundsOfRemovedStickersAreDeleted() {
        viewModel.startEditMode(PACK_ID)
        val stickers = awaitState { it.inEditMode }.stickers
        importStickers(1)
        viewModel.setSound(stickers[0], sound("old", original = "original"))
        viewModel.setSound(stickers[1], sound("removed"))
        save(viewModel)

        val second = newViewModel()
        second.startEditMode(PACK_ID)
        val state = runBlocking { withTimeout(5_000) { second.uiState.first { it.inEditMode } } }
        second.setSound(state.stickers[0], sound("new"))
        second.removeSticker(state.stickers[1])
        runBlocking { withTimeout(5_000) { second.uiState.first { it.canSave } } }
        save(second)
        assertEquals(listOf("new"), savedSounds().map { it.readText() })
        assertTrue(originalsDir.listFiles().orEmpty().none { "opus" in it.name })
    }

    @Test
    fun soundsOfANewPackAreSaved() = runBlocking {
        val stickers = importStickers(3)
        viewModel.setSound(stickers[1], sound("sound"))
        awaitState { it.canSave }
        val created = CompletableDeferred<String>()
        viewModel.onCreateStickerPack { created.complete(it) }
        val id = withTimeout(5_000) { created.await() }
        val pack = database.stickerPackDao().getStickerPack(id)
        val name = pack.stickers[1].soundFileName!!
        val content = storage.getStickerFile(id, name).readText()
        storage.deleteStickerPack(pack)
        assertEquals("sound", content)
        assertEquals(listOf(null, name, null), pack.stickers.map { it.soundFileName })
    }

    private fun awaitState(condition: (StickerCreationViewModel.CreationUiState) -> Boolean) =
        runBlocking { withTimeout(5_000) { viewModel.uiState.first(condition) } }

    private fun importStickers(amount: Int): List<File> {
        val expected = viewModel.uiState.value.stickers.size + amount
        viewModel.importSticker(List(amount) { source { image() } })
        return awaitState { it.stickers.size == expected && it.pendingImports.isEmpty() }.stickers
    }

    @Test
    fun summaryNamesRejectedImages() {
        viewModel.importSticker(
            listOf(
                ImportSource("good") { image() },
                ImportSource("broken") { "no image".byteInputStream() },
                ImportSource("missing") { null }
            )
        )
        val result = awaitState { it.importResult != null }.importResult!!
        assertEquals(1, result.added)
        assertEquals(listOf("broken", "missing"), result.rejected.map { it.preview })

        viewModel.onImportResultShown()
        assertNull(viewModel.uiState.value.importResult)
    }

    @Test
    fun summaryNamesShortenedAnimations() {
        importStickers(1)
        assertFalse(awaitState { it.importResult != null }.importResult!!.isNoteworthy)

        converter.shortened = true
        viewModel.importSticker(listOf(ImportSource("long") { image() }))
        val result = awaitState { it.importResult != null }.importResult!!
        assertEquals(1, result.added)
        assertEquals(listOf("long"), result.shortened)
        assertTrue(result.isNoteworthy)
    }

    @Test
    fun onlyAnimatedGifsReachTheConverterAsGif() {
        val gif = TestGif(4, 4).frame(TestGif.RED)
        viewModel.importSticker(listOf(source { gif.toByteArray().inputStream() }))
        awaitState { it.stickers.size == 1 }
        assertFalse(converter.animated)

        val animation = TestGif(4, 4).frame(TestGif.RED).frame(TestGif.BLUE)
        viewModel.importSticker(listOf(source { animation.toByteArray().inputStream() }))
        awaitState { it.stickers.size == 2 }
        assertTrue(converter.animated)
    }

    private fun source(open: () -> InputStream?) = ImportSource("preview", open)

    private fun importErrors(vararg sources: () -> InputStream?): Set<ImportError> {
        viewModel.onImportResultShown()
        viewModel.importSticker(sources.map { source(it) })
        return awaitState { it.importResult != null }.importResult!!.rejected.map { it.error }.toSet()
    }

    private fun image(): InputStream = ByteArrayOutputStream().also {
        Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            .compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray().inputStream()

    private class FakeConverter : WebPConverter {
        var tooLarge = false
        var tooLargeWithBorder = false
        var shortened = false
        var animated = false
        val conversions = CopyOnWriteArrayList<Pair<Int, StickerEdit>>()

        @Volatile
        private var gate = CountDownLatch(0)

        /** No conversion finishes during [block]. */
        fun whileWaiting(block: () -> Unit) {
            gate = CountDownLatch(1)
            try {
                block()
            } finally {
                gate.countDown()
            }
        }

        override fun convert(
            input: File,
            output: File,
            edit: StickerEdit,
            onSuccess: (shortened: Boolean) -> Unit,
            onError: (String) -> Unit
        ) {
            gate.await(5, TimeUnit.SECONDS)
            animated = GifDecoder.isGif(input)
            conversions += input.readBytes().size to edit
            if (tooLarge || tooLargeWithBorder && edit.borderWidth > 0) return onError("too large")
            // Different from the original, so that they can be told apart
            output.writeBytes(input.readBytes() + ByteArray(1))
            onSuccess(shortened)
        }

        override fun loadFrames(input: File) = emptyList<ImageFrame>()
    }

    private companion object {
        const val PACK_ID = "view_model_test"
    }
}
