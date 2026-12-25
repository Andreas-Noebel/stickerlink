package de.andreasnoebel.stickerlink.persistence

import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.StickerSource
import de.andreasnoebel.stickerlink.libwebp.StickerText
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import de.andreasnoebel.stickerlink.whatsapp.Sticker
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class PackArchiveTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val dao = database.stickerPackDao()
    private val storage = LocalStorageWrapper(context)
    private val archive = PackArchive(storage, dao)
    private val edit = StickerEdit(
        zoom = 1.5f, padding = 16, borderWidth = 8, borderColor = Color.RED,
        text = StickerText("Hello", 90, 0.4f, 0.6f, Color.BLUE)
    )
    private val pack = StickerPack(
        identifier = PACK_ID,
        name = "Pack / 1",
        publisher = "Author",
        publisherWebsite = "https://example.com",
        imageDataVersion = "42",
        animatedStickerPack = true,
        stickers = List(3) { Sticker("image$it.webp", listOf("⭐", "🐸").take(it), 1) },
        totalSize = 3
    )

    @Before
    fun setUp() {
        addPack(pack)
        val original = storage.saveToTempFile(image(20, Bitmap.CompressFormat.PNG).inputStream())
        storage.saveSource(PACK_ID, "image1.webp", StickerSource(original, edit))
        original.delete()
    }

    @After
    fun tearDown() {
        runBlocking { dao.getIdentifiers() }.plus(PACK_ID).forEach(storage::deleteStickerPack)
        database.close()
    }

    @Test
    fun deletedPackIsRestoredCompletely() {
        val stickers = List(3) { stickerFile(PACK_ID, it).readBytes() }
        val trayIcon = storage.getTrayIconFile(pack)!!.readBytes()
        val original = storage.getSource(PACK_ID, "image1.webp")!!.original.readBytes()
        val file = export()
        deletePack()

        assertEquals(PackArchive.ImportResult(listOf(PACK_ID), 0, 0), import(file))

        assertEquals(pack, find(PACK_ID))
        repeat(3) { assertArrayEquals(stickers[it], stickerFile(PACK_ID, it).readBytes()) }
        assertArrayEquals(trayIcon, storage.getTrayIconFile(pack)!!.readBytes())
        val source = storage.getSource(PACK_ID, "image1.webp")!!
        assertEquals(edit, source.edit)
        assertArrayEquals(original, source.original.readBytes())
        assertNull(storage.getSource(PACK_ID, "image0.webp"))
    }

    @Test
    fun unchangedPackIsSkippedAndChangedPackIsKept() {
        val file = export()
        assertEquals(PackArchive.ImportResult(emptyList(), 1, 0), import(file))

        val changed = pack.copy(name = "Changed", imageDataVersion = "43")
        runBlocking { dao.update(changed) }
        val copy = import(file).imported.single()

        assertNotEquals(PACK_ID, copy)
        assertEquals(changed, find(PACK_ID))
        assertEquals("Pack / 1", find(copy)!!.name)
        assertTrue(stickerFile(copy, 2).exists())
    }

    @Test
    fun allPacksOrOnlySomeAreExported() {
        addPack(pack.copy(identifier = "${PACK_ID}_2", name = "Second"))
        val one = export()
        val all = export(null)
        deletePack()
        deletePack("${PACK_ID}_2")

        assertEquals(1, import(one).imported.size)
        assertEquals(
            PackArchive.ImportResult(listOf("${PACK_ID}_2"), 1, 0), import(all)
        )
    }

    @Test
    fun nothingToExportIsAnError() {
        deletePack()
        assertThrows(PackArchive.NoPacksException::class.java) { export(null) }
    }

    @Test
    fun otherFilesAreRejected() {
        assertThrows(PackArchive.InvalidArchiveException::class.java) {
            import("no zip file".encodeToByteArray())
        }
        assertThrows(PackArchive.InvalidArchiveException::class.java) {
            import(zip(mapOf("photo.jpg" to ByteArray(10))))
        }
        assertThrows(PackArchive.InvalidArchiveException::class.java) {
            import(zip(mapOf(MANIFEST to "{\"version\": 1}".encodeToByteArray())))
        }
        assertThrows(PackArchive.NewerArchiveException::class.java) {
            import(zip(mapOf(MANIFEST to "{\"version\": 2, \"other\": 1}".encodeToByteArray())))
        }
    }

    @Test
    fun damagedPackLeavesNothingBehind() {
        val files = unzip(export())
        deletePack()
        val broken = listOf(
            files - "pack1/sticker3.webp",
            files + ("pack1/sticker3.webp" to "text".encodeToByteArray()),
            files + ("pack1/sticker3.webp" to image(100)),
            files + ("pack1/sticker3.webp" to image(512) + ByteArray(600 * 1024))
        )
        broken.forEach {
            assertEquals(PackArchive.ImportResult(emptyList(), 0, 1), import(zip(it)))
            assertNull(find(PACK_ID))
            assertFalse(stickerFile(PACK_ID, 0).parentFile!!.exists())
        }
    }

    @Test
    fun damagedOriginalAndTrayIconAreReplaceable() {
        val files = unzip(export())
        deletePack()
        val damaged = files + mapOf(
            "pack1/original2" to ByteArray(5), "pack1/tray_icon.png" to ByteArray(5)
        )
        assertEquals(1, import(zip(damaged)).imported.size)
        assertNull(storage.getSource(PACK_ID, "image1.webp"))
        assertTrue(storage.getTrayIconFile(pack)!!.length() > 5)
    }

    @Test
    fun soundsAreRestoredAndWrongOnesLeftOut() {
        val sounds = mapOf(0 to oggOpus(48_312), 1 to oggOpus(600_000), 2 to ByteArray(100))
        val withSounds = pack.copy(
            stickers = pack.stickers.mapIndexed { index, sticker ->
                sticker.copy(soundFileName = "sound$index.opus")
            }
        )
        runBlocking { dao.update(withSounds) }
        sounds.forEach { (index, content) -> add(content, PACK_ID, "sound$index.opus") }
        val file = export()
        deletePack()
        import(file)

        assertEquals(listOf("sound0.opus", null, null), find(PACK_ID)!!.stickers.map { it.soundFileName })
        assertArrayEquals(sounds[0], storage.getStickerFile(PACK_ID, "sound0.opus").readBytes())
        assertFalse(storage.getStickerFile(PACK_ID, "sound1.opus").exists())
    }

    @Test
    fun identifierCannotLeaveTheDirectory() {
        val files = unzip(export())
        deletePack()
        val manifest = files.getValue(MANIFEST).decodeToString()
            .replace("\"$PACK_ID\"", "\"../../escaped\"")
        val identifier = import(zip(files + (MANIFEST to manifest.encodeToByteArray())))
            .imported.single()

        assertTrue(identifier.startsWith("stickerlink_"))
        assertFalse(File(context.filesDir, "stickers_asset/../../escaped").exists())
    }

    @Test
    fun invalidEmojisAndEditsAreIgnored() {
        val files = unzip(export())
        deletePack()
        val manifest = files.getValue(MANIFEST).decodeToString()
            .replace("\"🐸\"", "\"a,b\", \"#️⃣\", \"\"").replace("\"zoom\": 1.5", "\"zoom\": 1e9")
        import(zip(files + (MANIFEST to manifest.encodeToByteArray())))

        assertEquals(listOf(emptyList(), listOf("⭐"), listOf("⭐")), find(PACK_ID)!!.stickers.map { it.emoji })
        assertNull(storage.getSource(PACK_ID, "image1.webp"))
    }

    private fun addPack(pack: StickerPack) {
        runBlocking { dao.insert(pack) }
        repeat(3) { add(image(512, seed = it), pack.identifier, "image$it.webp") }
        add(image(96, Bitmap.CompressFormat.PNG), pack.identifier, "tray_icon.png")
    }

    private fun add(content: ByteArray, identifier: String, name: String) {
        storage.moveToStickerPack(storage.saveToTempFile(content.inputStream()), identifier, name)
    }

    private fun deletePack(identifier: String = PACK_ID) {
        runBlocking { dao.delete(find(identifier)!!) }
        storage.deleteStickerPack(identifier)
    }

    private fun find(identifier: String) = runBlocking { dao.findStickerPack(identifier) }

    private fun stickerFile(identifier: String, index: Int) =
        storage.getStickerFile(identifier, "image$index.webp")

    private fun export(identifiers: List<String>? = listOf(PACK_ID)): ByteArray =
        ByteArrayOutputStream().also { runBlocking { archive.export(identifiers, it) } }.toByteArray()

    private fun import(file: ByteArray) = runBlocking { archive.import(file.inputStream()) }

    private fun zip(files: Map<String, ByteArray>) = ByteArrayOutputStream().also { output ->
        ZipOutputStream(output).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
            }
        }
    }.toByteArray()

    private fun unzip(file: ByteArray): Map<String, ByteArray> =
        ZipInputStream(file.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes() }
        }

    /** Only the parts that are checked. */
    private fun oggOpus(samples: Long) = ByteArray(74).also { file ->
        listOf(0 to "OggS", 28 to "OpusHead", 47 to "OggS").forEach { (offset, text) ->
            text.encodeToByteArray().copyInto(file, offset)
        }
        repeat(8) { file[53 + it] = (samples shr (8 * it)).toByte() }
    }

    @Suppress("DEPRECATION")
    private fun image(
        size: Int, format: Bitmap.CompressFormat = Bitmap.CompressFormat.WEBP, seed: Int = 0
    ) = ByteArrayOutputStream().also {
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            .apply { eraseColor(Color.rgb(50 * seed, 100, 150)) }
            .compress(format, 100, it)
    }.toByteArray()

    private companion object {
        const val PACK_ID = "archive_test"
        const val MANIFEST = "stickerlink.json"
    }
}
