package de.andreasnoebel.stickerlink.api.seventv

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.IOException

class SevenTVEmoteSearchPagingSourceTest {

    private class FakeClient(val amount: Int, val error: Exception? = null) : SevenTVClient {
        override suspend fun searchEmotes(
            searchTerm: String, offset: Int, limit: Int, retry: Int
        ): SevenTVSearchEmoteResult {
            error?.let { throw it }
            return SevenTVSearchEmoteResult(
                listOf(SevenTVEmote("name", "$offset", "link", "preview")), amount
            )
        }
    }

    private fun load(client: SevenTVClient, page: Int?) = runBlocking {
        SevenTVEmoteSearchPagingSource("pepe", client)
            .load(LoadParams.Refresh(page, 48, false))
    }

    private fun loadPage(amount: Int, page: Int?) =
        load(FakeClient(amount), page) as LoadResult.Page

    @Test
    fun startsWithTheFirstPage() {
        val page = loadPage(amount = 100, page = null)
        assertEquals("1", page.data.single().id)
        assertNull(page.prevKey)
        assertEquals(2, page.nextKey)
    }

    @Test
    fun endsWithTheLastResult() {
        assertEquals(3, loadPage(amount = 97, page = 2).nextKey)
        assertNull(loadPage(amount = 96, page = 2).nextKey)
        assertNull(loadPage(amount = 0, page = null).nextKey)
    }

    @Test
    fun neverRequestsMorePagesThanTheApiAllows() {
        assertEquals(100, loadPage(amount = 1_000_000, page = 99).nextKey)
        assertNull(loadPage(amount = 1_000_000, page = 100).nextKey)
    }

    @Test
    fun reportsErrors() {
        val error = IOException()
        assertSame(error, (load(FakeClient(0, error), null) as LoadResult.Error).throwable)
    }
}
