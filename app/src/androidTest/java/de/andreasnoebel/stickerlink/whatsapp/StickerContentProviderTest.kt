package de.andreasnoebel.stickerlink.whatsapp

import android.content.ContentValues
import android.net.Uri
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.BuildConfig
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StickerContentProviderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database =
        Room.databaseBuilder(context, AppDatabase::class.java, "database-name").build()
    private val packs = listOf("provider_test_a", "provider_test_b").map {
        StickerPack(
            identifier = it,
            stickers = listOf(Sticker("image0.webp", listOf("⭐"), 1)),
            totalSize = 1
        )
    }
    private val secret = File(context.filesDir, "provider_test_secret")

    @Before
    fun setUp() = runBlocking {
        packs.forEach {
            database.stickerPackDao().insert(it)
            packDir(it).mkdirs()
            File(packDir(it), "image0.webp").writeText("sticker of ${it.identifier}")
            File(packDir(it), "tray_icon.png").writeText("tray of ${it.identifier}")
        }
        secret.writeText("secret")
    }

    @After
    fun tearDown() = runBlocking {
        packs.forEach {
            database.stickerPackDao().delete(it)
            packDir(it).deleteRecursively()
        }
        secret.delete()
        database.close()
    }

    @Test
    fun servesStickerAndTrayIconOfPack() {
        assertEquals("sticker of provider_test_a", read("provider_test_a", "image0.webp"))
        assertEquals("tray of provider_test_a", read("provider_test_a", "tray_icon.png"))
    }

    @Test
    fun openFileKeepsItsContentWhenAnotherPackIsRead() {
        open("provider_test_a", "image0.webp").use { first ->
            assertEquals("sticker of provider_test_b", read("provider_test_b", "image0.webp"))
            assertEquals("sticker of provider_test_a", first.readBytes().decodeToString())
        }
    }

    @Test
    fun doesNotServeFilesOutsideOfPack() {
        assertThrows(FileNotFoundException::class.java) {
            read("provider_test_a", "../../provider_test_secret")
        }
        assertThrows(FileNotFoundException::class.java) { read("..", "provider_test_secret") }
    }

    @Test
    fun doesNotServeUnknownFiles() {
        assertThrows(FileNotFoundException::class.java) { read("provider_test_a", "other.webp") }
        assertThrows(FileNotFoundException::class.java) { read("unknown_pack", "image0.webp") }
    }

    @Test
    fun servesSoundsAndLeavesOutMissingOnes() {
        val pack = packs.first().copy(
            stickers = listOf(
                Sticker("image0.webp", listOf("⭐"), 1, "sound0.opus"),
                Sticker("image1.webp", listOf("⭐"), 1),
                Sticker("image2.webp", listOf("⭐"), 1, "missing.opus")
            )
        )
        runBlocking { database.stickerPackDao().update(pack) }
        File(packDir(pack), "sound0.opus").writeText("sound")

        val authority = "content://${BuildConfig.APPLICATION_ID}.${BuildConfig.CONTENT_PROVIDER}"
        val uri = "$authority/stickers/${pack.identifier}".toUri()
        val sounds = context.contentResolver.query(uri, null, null, null, null)!!.use { cursor ->
            val column = cursor.getColumnIndexOrThrow("sticker_sound_file_name")
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .map { it.getString(column).orEmpty() }.toList()
        }
        assertEquals(listOf("sound0.opus", "", ""), sounds)
        assertEquals("sound", read(pack.identifier, "sound0.opus"))
        assertEquals(
            "audio/ogg",
            context.contentResolver
                .getType("$authority/stickers_asset/${pack.identifier}/sound0.opus".toUri())
        )
    }

    @Test
    fun changesByOtherAppsAreIgnored() {
        val uri = "content://${BuildConfig.APPLICATION_ID}.${BuildConfig.CONTENT_PROVIDER}/metadata".toUri()
        assertNull(context.contentResolver.insert(uri, ContentValues()))
        assertEquals(0, context.contentResolver.update(uri, ContentValues(), null, null))
        assertEquals(0, context.contentResolver.delete(uri, null, null))
    }

    @Test
    fun whatsAppOnlyGetsMetadataItAccepts() {
        val pack = packs.first().copy(
            publisher = " ",
            publisherEmail = "wrong",
            publisherWebsite = "example.com",
            privacyPolicyWebsite = "wrong",
            iosAppStoreLink = "https://apps.apple.com/app/id1",
            androidPlayStoreLink = "https://example.com"
        )
        runBlocking { database.stickerPackDao().update(pack) }
        val uri = "content://${BuildConfig.APPLICATION_ID}.${BuildConfig.CONTENT_PROVIDER}/metadata/${pack.identifier}".toUri()
        val values = context.contentResolver.query(uri, null, null, null, null)!!.use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.columnNames.associateWith { cursor.getString(cursor.getColumnIndexOrThrow(it)) }
        }
        assertEquals("StickerLink", values["sticker_pack_publisher"])
        assertEquals("", values["sticker_pack_publisher_email"])
        assertEquals("https://example.com", values["sticker_pack_publisher_website"])
        assertEquals("", values["sticker_pack_privacy_policy_website"])
        assertEquals("https://itunes.apple.com/app/id1", values["ios_app_download_link"])
        assertEquals("", values["android_play_store_link"])
    }

    private fun packDir(pack: StickerPack) =
        File(context.filesDir, "stickers_asset/${pack.identifier}")

    private fun read(identifier: String, fileName: String) =
        open(identifier, fileName).use { it.readBytes().decodeToString() }

    private fun open(identifier: String, fileName: String) = context.contentResolver.openInputStream(
        Uri.Builder().scheme("content")
            .authority("${BuildConfig.APPLICATION_ID}.${BuildConfig.CONTENT_PROVIDER}")
            .appendPath("stickers_asset").appendPath(identifier).appendPath(fileName).build()
    )!!
}
