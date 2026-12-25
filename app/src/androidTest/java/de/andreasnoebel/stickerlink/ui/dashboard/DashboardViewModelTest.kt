package de.andreasnoebel.stickerlink.ui.dashboard

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.persistence.LocalStorageWrapper
import de.andreasnoebel.stickerlink.persistence.PackOrder
import de.andreasnoebel.stickerlink.persistence.UserPreferencesRepository
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import de.andreasnoebel.stickerlink.ui.dashboard.DashboardViewModel.PackOverview
import de.andreasnoebel.stickerlink.whatsapp.Sticker
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import de.andreasnoebel.stickerlink.whatsapp.WhatsAppStatus
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DashboardViewModelTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()

    private val preferences = UserPreferencesRepository(context)
    private val savedOrder = runBlocking { preferences.getPackOrder.first() }

    @After
    fun tearDown() {
        runBlocking {
            preferences.savePackOrder(savedOrder)
            preferences.getPinnedPacks.first().filter { it.startsWith("dashboard_test") }
                .forEach { preferences.savePinned(it, false) }
        }
        database.close()
    }

    @Before
    fun setUp() = runBlocking { preferences.savePackOrder(PackOrder.OLDEST_FIRST) }

    private fun viewModel(status: WhatsAppStatus) =
        DashboardViewModel(
            database.stickerPackDao(), LocalStorageWrapper(context), status, preferences
        )

    private suspend fun insert(id: String, amount: Int, name: String = id) = database.stickerPackDao().insert(
        StickerPack(
            identifier = id,
            name = name,
            stickers = List(amount) { Sticker("image$it.webp", listOf("⭐"), 1) },
            totalSize = 1
        )
    )

    private suspend fun DashboardViewModel.await(condition: (List<PackOverview>) -> Boolean) =
        withTimeout(5_000) {
            uiState.first { state -> state.stickerPacks?.let(condition) == true }.stickerPacks!!
        }

    @Test
    fun emptyIsOnlyReportedAfterLoading() = runBlocking {
        val viewModel = viewModel { null }
        assertNull(viewModel.uiState.value.stickerPacks)
        viewModel.fetchStickerPacks()
        assertEquals(emptyList<PackOverview>(), viewModel.await { true })
    }

    @Test
    fun showsAmountAndStatusOfEachPack() = runBlocking {
        insert("dashboard_test_a", 3)
        insert("dashboard_test_b", 5)
        val viewModel = viewModel { it.endsWith("a") }
        viewModel.fetchStickerPacks()
        val packs = viewModel.await { packs -> packs.all { it.addedToWhatsApp != null } }
        assertEquals(listOf(3, 5), packs.map { it.stickerAmount })
        assertEquals(listOf(true, false), packs.map { it.addedToWhatsApp })
    }

    @Test
    fun packsDoNotWaitForWhatsApp() = runBlocking {
        insert("dashboard_test_a", 3)
        val answer = CountDownLatch(1)
        val viewModel = viewModel { answer.await(5, TimeUnit.SECONDS) }
        viewModel.fetchStickerPacks()
        assertNull(viewModel.await { true }.single().addedToWhatsApp)
        answer.countDown()
        viewModel.await { it.single().addedToWhatsApp == true }
        Unit
    }

    @Test
    fun statusIsRefreshed() = runBlocking {
        insert("dashboard_test_a", 3)
        var added = true
        val viewModel = viewModel { added }
        viewModel.fetchStickerPacks()
        viewModel.await { it.single().addedToWhatsApp == true }
        added = false
        viewModel.fetchStickerPacks()
        viewModel.await { it.single().addedToWhatsApp == false }
        Unit
    }

    @Test
    fun onlyTheChosenPackIsDeleted() = runBlocking {
        insert("dashboard_test_a", 3)
        insert("dashboard_test_b", 3)
        val viewModel = viewModel { null }
        viewModel.deleteStickerPack("dashboard_test_a")
        assertEquals("dashboard_test_b", viewModel.await { it.size == 1 }.single().identifier)
    }

    private suspend fun DashboardViewModel.awaitNames(vararg names: String) {
        await { packs -> packs.map { it.name } == names.toList() }
    }

    @Test
    fun packsAreSorted() = runBlocking {
        insert("dashboard_test_1", 3, "Pack 10")
        insert("dashboard_test_3", 3, "Äpfel")
        insert("dashboard_test_2", 3, "pack 2")
        val viewModel = viewModel { null }
        viewModel.fetchStickerPacks()
        viewModel.awaitNames("Pack 10", "Äpfel", "pack 2")
        viewModel.setOrder(PackOrder.NEWEST_FIRST)
        viewModel.awaitNames("pack 2", "Äpfel", "Pack 10")
        viewModel.setOrder(PackOrder.NAME)
        viewModel.awaitNames("Äpfel", "pack 2", "Pack 10")
        assertEquals(PackOrder.NAME, viewModel.uiState.value.order)
    }

    @Test
    fun pinnedPacksComeFirst() = runBlocking {
        listOf("c", "a", "d", "b").forEach { insert("dashboard_test_$it", 3, it) }
        val viewModel = viewModel { null }
        viewModel.fetchStickerPacks()
        viewModel.setPinned("dashboard_test_d", true)
        viewModel.awaitNames("d", "c", "a", "b")
        viewModel.setPinned("dashboard_test_b", true)
        viewModel.awaitNames("d", "b", "c", "a")
        viewModel.setOrder(PackOrder.NAME)
        viewModel.awaitNames("b", "d", "a", "c")
        // Also applies the next time
        val other = viewModel { null }
        other.fetchStickerPacks()
        other.awaitNames("b", "d", "a", "c")
        other.setPinned("dashboard_test_d", false)
        viewModel.awaitNames("b", "a", "c", "d")
    }

    @Test
    fun deletedPacksAreNotPinnedAnymore() = runBlocking {
        insert("dashboard_test_a", 3)
        val viewModel = viewModel { null }
        viewModel.setPinned("dashboard_test_a", true)
        viewModel.fetchStickerPacks()
        viewModel.await { it.single().isPinned }
        viewModel.deleteStickerPack("dashboard_test_a")
        viewModel.await { it.isEmpty() }
        assertEquals(false, "dashboard_test_a" in preferences.getPinnedPacks.first())
    }
}
